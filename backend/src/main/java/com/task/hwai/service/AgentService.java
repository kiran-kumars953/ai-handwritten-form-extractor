package com.task.hwai.service;

import com.task.hwai.entity.ExtractionEntity;
import com.task.hwai.model.*;
import com.task.hwai.model.ExtractionResult.*;
import com.fasterxml.jackson.databind.ObjectMapper;

import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.completion.chat.ChatCompletionRequest;
import com.theokanning.openai.completion.chat.ChatCompletionChoice;
import com.theokanning.openai.completion.chat.ChatMessage;
import com.theokanning.openai.OpenAiHttpException;

import io.opentelemetry.api.trace.Span;
import io.opentelemetry.api.trace.Tracer;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.file.Path;
import java.time.Instant;
import java.util.*;
import java.util.stream.Stream;

/**
 * Core extraction pipeline for one uploaded form:
 * <ol>
 *   <li>OCR the image with {@link OcrTool} (Tesseract).</li>
 *   <li>Send the OCR text to an OpenAI chat model with a strict JSON schema prompt.</li>
 *   <li>Clean and parse the JSON into {@link ExtractionResult}, then persist it.</li>
 * </ol>
 * If the LLM fails or returns invalid JSON, a fallback result with a warning is saved
 * instead of failing the run. Each step is traced with OpenTelemetry spans.
 */
@Service
public class AgentService {

    private static final Logger log = LoggerFactory.getLogger(AgentService.class);

    private final OpenAiService llm;
    private final OcrTool ocr;
    private final ObjectMapper om = new ObjectMapper();
    private final Tracer tracer;
    private final com.task.hwai.repo.RunRepo runRepo;
    private final com.task.hwai.repo.ExtractionRepo extractionRepo;
    private final String openaiModel;

    public AgentService(
            OpenAiService llm,
            OcrTool ocr,
            Tracer tracer,
            com.task.hwai.repo.RunRepo runRepo,
            com.task.hwai.repo.ExtractionRepo extractionRepo,
            @Value("${openai.model}") String openaiModel
    ) {
        this.llm = llm;
        this.ocr = ocr;
        this.tracer = tracer;
        this.runRepo = runRepo;
        this.extractionRepo = extractionRepo;
        this.openaiModel = openaiModel;
    }

    @Transactional
    public ExtractionResult run(UUID fileId, UUID runId, Path path) throws Exception {

        var run = runRepo.findById(runId).orElseThrow();
        run.setStatus(RunStatus.PROCESSING);
        run.setStartedAt(Instant.now());
        runRepo.save(run);

        long t0 = System.currentTimeMillis();

        Span root = tracer.spanBuilder("agent.run")
                .setAttribute("file.id", fileId.toString())
                .setAttribute("run.id", runId.toString())
                .startSpan();

        try {
            // ------------------ OCR ------------------
            var ocrSpan = tracer.spanBuilder("ocr.extract").startSpan();
            List<OcrTool.PageResult> pages;
            try {
                pages = ocr.extract(path);
            } finally {
                ocrSpan.end();
            }

            Map<String, Object> payload = Map.of("pages", pages);

            // ------------------ PROMPT ------------------
            String systemPrompt = """
                You are a strict information extraction engine.
                Convert OCR text into structured JSON ONLY.

                RULES:
                - Output ONLY VALID JSON.
                - No explanations.
                - Follow EXACT schema:

                {
                  "file_id": string,
                  "run_id": string,
                  "document_type": string,
                  "pages": [ {
                    "page": number,
                    "fields": [
                      {"name": string, "value": string, "confidence": number}
                    ],
                    "tables": []
                  } ],
                  "warnings": [string],
                  "processing_time_ms": number
                }
            """;

            String userPayload = om.writeValueAsString(payload);

            // ------------------ LLM CALL (with 429 retry) ------------------
            var llmSpan = tracer.spanBuilder("llm.structuring").startSpan();
            String rawOutput = null;

            try {
                List<ChatMessage> messages = List.of(
                        new ChatMessage("system", systemPrompt),
                        new ChatMessage("user", "OCR_DATA:\n" + userPayload)
                );
                ChatCompletionRequest request = ChatCompletionRequest.builder()
                        .model(openaiModel)
                        .messages(messages)
                        .maxTokens(3000)
                        .temperature(0.0)
                        .build();

                rawOutput = runWith429Retry(() -> {
                    var response = llm.createChatCompletion(request);
                    if (response.getChoices() != null && !response.getChoices().isEmpty()) {
                        ChatCompletionChoice choice = response.getChoices().get(0);
                        return choice.getMessage().getContent();
                    }
                    return null;
                });

                log.debug("LLM returned {} characters", rawOutput == null ? 0 : rawOutput.length());

            } catch (Exception ex) {
                log.error("LLM call failed: {}", ex.getMessage(), ex);
                rawOutput = null;
            } finally {
                llmSpan.end();
            }

            if (rawOutput == null || rawOutput.isBlank()) {
                return saveFallback(fileId, runId, t0, "LLM returned null or empty response");
            }

            // ------------------ CLEAN JSON ------------------
            String json = cleanJsonResponse(rawOutput);

            // ------------------ PARSE JSON ------------------
            ExtractionResult result;
            try {
                result = om.readValue(json, ExtractionResult.class);
            } catch (Exception e) {
                log.warn("LLM returned invalid JSON for run {}", runId, e);
                return saveFallback(fileId, runId, t0, "LLM returned invalid JSON");
            }

            // A reply with no JSON object at all is cleaned to "{}", which parses but holds no data
            if (result.pages() == null) {
                log.warn("LLM response for run {} contained no extraction data", runId);
                return saveFallback(fileId, runId, t0, "LLM response contained no extraction data");
            }

            // ------------------ ENFORCE IDs ------------------
            result = new ExtractionResult(
                    fileId.toString(),
                    runId.toString(),
                    result.documentType() == null ? "generic_form" : result.documentType(),
                    result.pages(),
                    result.warnings() == null ? List.of() : result.warnings(),
                    System.currentTimeMillis() - t0
            );

            // ------------------ SAVE SUCCESS ------------------
            ExtractionEntity ex = new ExtractionEntity();
            ex.setRunId(runId);
            ex.setDocumentType(result.documentType());
            ex.setResultJson(om.writeValueAsString(result));
            ex.setAvgConfidence(averageConfidence(result));

            extractionRepo.save(ex);

            run.setStatus(RunStatus.COMPLETED);
            run.setCompletedAt(Instant.now());
            runRepo.save(run);

            return result;

        } catch (Exception ex) {
            run.setStatus(RunStatus.FAILED);
            run.setCompletedAt(Instant.now());
            run.setError(ex.getMessage());
            runRepo.save(run);
            throw ex;
        } finally {
            root.end();
        }
    }

    // Retries on HTTP 429 up to maxAttempts with exponential backoff
    private <T> T runWith429Retry(SupplierWithException<T> task) throws Exception {
        int maxAttempts = 5;
        long[] backoffsMs = {1200, 2000, 4000, 8000, 16000}; // customizable
        int attempt = 0;
        while (true) {
            try {
                return task.get();
            } catch (OpenAiHttpException ex) {
                if (ex.statusCode == 429) {
                    if (attempt >= maxAttempts - 1) {
                        log.error("OpenAI rate limit: max attempts reached, aborting.");
                        throw ex;
                    }
                    long wait = backoffsMs[Math.min(attempt, backoffsMs.length - 1)];
                    log.warn("OpenAI rate limit (HTTP 429). Retrying in {} ms ({}/{})", wait, attempt + 1, maxAttempts);
                    try { Thread.sleep(wait); } catch (InterruptedException ie) { Thread.currentThread().interrupt(); }
                    attempt++;
                } else {
                    throw ex;
                }
            }
        }
    }

    @FunctionalInterface
    private interface SupplierWithException<T> {
        T get() throws Exception;
    }

    /** Strips markdown code fences and any text around the outermost JSON object. */
    static String cleanJsonResponse(String json) {
        if (json == null) return "{}";
        json = json.trim();

        if (json.startsWith("```")) {
            json = json.replace("```json", "").replace("```", "").trim();
        }

        int start = json.indexOf("{");
        int end = json.lastIndexOf("}");

        if (start >= 0 && end > start) {
            return json.substring(start, end + 1);
        }
        return "{}";
    }

    private ExtractionResult saveFallback(UUID fileId, UUID runId, long t0, String warning) throws Exception {
        ExtractionResult fallback = new ExtractionResult(
                fileId.toString(),
                runId.toString(),
                "generic_form",
                List.of(),
                List.of(warning),
                System.currentTimeMillis() - t0
        );

        ExtractionEntity ex = new ExtractionEntity();
        ex.setRunId(runId);
        ex.setDocumentType("generic_form");
        ex.setResultJson(om.writeValueAsString(fallback));
        ex.setAvgConfidence(0.0);
        extractionRepo.save(ex);

        var run = runRepo.findById(runId).orElseThrow();
        run.setStatus(RunStatus.COMPLETED);
        run.setCompletedAt(Instant.now());
        runRepo.save(run);

        return fallback;
    }

    private Double averageConfidence(ExtractionResult r) {
        if (r == null || r.pages() == null) return null;

        return r.pages().stream()
                .filter(Objects::nonNull)
                .flatMap(p -> p.fields() == null ? Stream.empty() : p.fields().stream())
                .map(Field::confidence)
                .filter(Objects::nonNull)
                .mapToDouble(Double::doubleValue)
                .average()
                .orElse(0.0);
    }
}