package com.task.hwai.config;

import com.theokanning.openai.OpenAiService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Creates the OpenAI client used by {@link com.task.hwai.service.AgentService}
 * to turn raw OCR text into structured JSON.
 *
 * <p>The API key is read from the {@code OPENAI_API_KEY} environment variable
 * (mapped to {@code openai.api.key} in application.properties). It is never
 * stored in source control.
 */
@Configuration
public class OpenAiConfig {

    private static final Logger log = LoggerFactory.getLogger(OpenAiConfig.class);

    @Bean
    public OpenAiService openAiService(
            @Value("${openai.api.key:}") String apiKey,
            @Value("${openai.timeout-seconds:60}") long timeoutSeconds) {
        if (apiKey == null || apiKey.isBlank()) {
            // Let the app (and tests) start without a key; extraction calls will
            // fail fast with an auth error and the run is saved with a warning.
            log.warn("OPENAI_API_KEY is not set - LLM structuring will fail until it is provided.");
        }
        return new OpenAiService(apiKey == null ? "" : apiKey, Duration.ofSeconds(timeoutSeconds));
    }
}
