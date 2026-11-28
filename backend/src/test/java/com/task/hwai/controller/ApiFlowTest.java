package com.task.hwai.controller;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.task.hwai.model.ExtractionResult;
import com.task.hwai.service.OcrTool;
import com.theokanning.openai.OpenAiService;
import com.theokanning.openai.completion.chat.ChatCompletionChoice;
import com.theokanning.openai.completion.chat.ChatCompletionResult;
import com.theokanning.openai.completion.chat.ChatMessage;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

/**
 * End-to-end API flow (upload -> run -> export) against the real Spring context
 * and H2 database, with OCR and the OpenAI client mocked.
 */
@SpringBootTest
@AutoConfigureMockMvc
class ApiFlowTest {

    @Autowired MockMvc mvc;
    @Autowired ObjectMapper om;
    @MockBean OcrTool ocr;
    @MockBean OpenAiService llm;

    @Test
    void uploadRunAndExportCsv() throws Exception {
        when(ocr.extract(any())).thenReturn(List.of(
                new OcrTool.PageResult(1, List.of(new OcrTool.Token("Name: Ravi", 0.92)), List.of())));
        ChatCompletionChoice choice = new ChatCompletionChoice();
        choice.setMessage(new ChatMessage("assistant", """
                {"document_type":"intake_form","pages":[{"page":1,
                 "fields":[{"name":"name","value":"Ravi","confidence":0.95}],"tables":[]}],
                 "warnings":[],"processing_time_ms":0}"""));
        ChatCompletionResult response = new ChatCompletionResult();
        response.setChoices(List.of(choice));
        when(llm.createChatCompletion(any())).thenReturn(response);

        // 1. upload
        var file = new MockMultipartFile("file", "form.png", "image/png", new byte[]{1, 2, 3});
        String uploadJson = mvc.perform(multipart("/v1/uploads").file(file))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.runId").exists())
                .andReturn().getResponse().getContentAsString();
        String runId = om.readTree(uploadJson).get("runId").asText();

        // 2. process the run
        String runJson = mvc.perform(get("/v1/runs/" + runId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"))
                .andReturn().getResponse().getContentAsString();
        JsonNode result = om.readTree(runJson).get("result");
        ExtractionResult parsed = om.treeToValue(result, ExtractionResult.class);
        assertThat(parsed.documentType()).isEqualTo("intake_form");
        assertThat(parsed.runId()).isEqualTo(runId);

        // 3. export as CSV
        String csv = mvc.perform(post("/v1/exports")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"runId\":\"" + runId + "\",\"format\":\"csv\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Disposition", "attachment; filename=extraction.csv"))
                .andReturn().getResponse().getContentAsString();
        assertThat(csv).contains("1,\"name\",\"Ravi\",0.95");
    }

    @Test
    void unknownRunReturns404() throws Exception {
        mvc.perform(get("/v1/runs/00000000-0000-0000-0000-000000000000"))
                .andExpect(status().isNotFound());
    }
}
