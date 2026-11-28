package com.task.hwai.service;

import com.task.hwai.entity.ExtractionEntity;
import com.task.hwai.entity.RunEntity;
import com.task.hwai.model.ExtractionResult;
import com.task.hwai.model.RunStatus;
import com.task.hwai.repo.ExtractionRepo;
import com.task.hwai.repo.RunRepo;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.completion.chat.ChatCompletionChoice;
import com.theokanning.openai.completion.chat.ChatCompletionRequest;
import com.theokanning.openai.completion.chat.ChatCompletionResult;
import com.theokanning.openai.completion.chat.ChatMessage;
import io.opentelemetry.api.OpenTelemetry;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.nio.file.Path;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AgentServiceTest {

    private OpenAiService llm;
    private OcrTool ocr;
    private RunRepo runRepo;
    private ExtractionRepo extractionRepo;
    private AgentService agent;
    private RunEntity run;

    @BeforeEach
    void setUp() throws Exception {
        llm = mock(OpenAiService.class);
        ocr = mock(OcrTool.class);
        runRepo = mock(RunRepo.class);
        extractionRepo = mock(ExtractionRepo.class);
        agent = new AgentService(llm, ocr, OpenTelemetry.noop().getTracer("test"),
                runRepo, extractionRepo, "gpt-4o-mini");

        run = new RunEntity();
        when(runRepo.findById(run.getRunId())).thenReturn(Optional.of(run));
        when(ocr.extract(any())).thenReturn(List.of(
                new OcrTool.PageResult(1, List.of(new OcrTool.Token("Name: Asha Rao", 0.92)), List.of())));
    }

    @Test
    void cleanJsonResponse_stripsMarkdownFencesAndSurroundingText() {
        assertThat(AgentService.cleanJsonResponse("```json\n{\"a\":1}\n```")).isEqualTo("{\"a\":1}");
        assertThat(AgentService.cleanJsonResponse("Here you go: {\"a\":{\"b\":2}} thanks"))
                .isEqualTo("{\"a\":{\"b\":2}}");
    }

    @Test
    void cleanJsonResponse_returnsEmptyObjectWhenNoJson() {
        assertThat(AgentService.cleanJsonResponse(null)).isEqualTo("{}");
        assertThat(AgentService.cleanJsonResponse("no json here")).isEqualTo("{}");
    }

    @Test
    void run_parsesLlmJsonAndSavesCompletedExtraction() throws Exception {
        stubLlm("""
                ```json
                {"file_id":"x","run_id":"y","document_type":"health_form",
                 "pages":[{"page":1,"fields":[
                    {"name":"name","value":"Asha Rao","confidence":0.9},
                    {"name":"age","value":"34","confidence":0.7}],"tables":[]}],
                 "warnings":[],"processing_time_ms":0}
                ```""");
        UUID fileId = UUID.randomUUID();

        ExtractionResult result = agent.run(fileId, run.getRunId(), Path.of("form.png"));

        // IDs from the request always win over whatever the LLM returned
        assertThat(result.fileId()).isEqualTo(fileId.toString());
        assertThat(result.runId()).isEqualTo(run.getRunId().toString());
        assertThat(result.documentType()).isEqualTo("health_form");
        assertThat(result.pages().get(0).fields()).hasSize(2);
        assertThat(run.getStatus()).isEqualTo(RunStatus.COMPLETED);

        ArgumentCaptor<ExtractionEntity> saved = ArgumentCaptor.forClass(ExtractionEntity.class);
        verify(extractionRepo).save(saved.capture());
        assertThat(saved.getValue().getAvgConfidence()).isEqualTo(0.8, org.assertj.core.data.Offset.offset(1e-9));

        // The OCR text is what gets sent to the model
        ArgumentCaptor<ChatCompletionRequest> req = ArgumentCaptor.forClass(ChatCompletionRequest.class);
        verify(llm).createChatCompletion(req.capture());
        assertThat(req.getValue().getMessages().get(1).getContent()).contains("Asha Rao");
        assertThat(req.getValue().getTemperature()).isZero();
    }

    @Test
    void run_savesFallbackWithWarningWhenLlmReturnsInvalidJson() throws Exception {
        stubLlm("sorry, I cannot help with that");

        ExtractionResult result = agent.run(UUID.randomUUID(), run.getRunId(), Path.of("form.png"));

        assertThat(result.pages()).isEmpty();
        assertThat(result.documentType()).isEqualTo("generic_form");
        assertThat(result.warnings()).containsExactly("LLM response contained no extraction data");
        assertThat(run.getStatus()).isEqualTo(RunStatus.COMPLETED);
        verify(extractionRepo).save(any(ExtractionEntity.class));
    }

    @Test
    void run_savesFallbackWhenLlmReturnsMalformedJson() throws Exception {
        stubLlm("{\"document_type\": \"form\", \"pages\": [ }");

        ExtractionResult result = agent.run(UUID.randomUUID(), run.getRunId(), Path.of("form.png"));

        assertThat(result.pages()).isEmpty();
        assertThat(result.warnings()).containsExactly("LLM returned invalid JSON");
        assertThat(run.getStatus()).isEqualTo(RunStatus.COMPLETED);
    }

    @Test
    void run_marksRunFailedWhenOcrThrows() throws Exception {
        when(ocr.extract(any())).thenThrow(new IllegalStateException("Tesseract OCR failed"));

        org.assertj.core.api.Assertions.assertThatThrownBy(
                () -> agent.run(UUID.randomUUID(), run.getRunId(), Path.of("form.png")))
                .hasMessageContaining("Tesseract");

        assertThat(run.getStatus()).isEqualTo(RunStatus.FAILED);
        assertThat(run.getError()).contains("Tesseract");
        verify(llm, never()).createChatCompletion(any());
    }

    private void stubLlm(String content) {
        ChatCompletionChoice choice = new ChatCompletionChoice();
        choice.setMessage(new ChatMessage("assistant", content));
        ChatCompletionResult response = new ChatCompletionResult();
        response.setChoices(List.of(choice));
        when(llm.createChatCompletion(any())).thenReturn(response);
    }
}
