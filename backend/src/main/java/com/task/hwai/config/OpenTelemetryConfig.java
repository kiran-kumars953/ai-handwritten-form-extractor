package com.task.hwai.config;

import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.api.common.AttributeKey;
import io.opentelemetry.api.trace.Tracer;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporter;
import io.opentelemetry.exporter.otlp.trace.OtlpGrpcSpanExporterBuilder;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.resources.Resource;
import io.opentelemetry.sdk.trace.SdkTracerProvider;
import io.opentelemetry.sdk.trace.export.BatchSpanProcessor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Tracing for the extraction pipeline (spans: agent.run, ocr.extract, llm.structuring).
 *
 * <p>Tracing is opt-in: set {@code LANGFUSE_OTLP_ENDPOINT} (any OTLP/gRPC collector
 * works, e.g. Langfuse or Jaeger) to export spans. Without it a no-op tracer is used,
 * so local runs and tests never try to reach a collector.
 */
@Configuration
public class OpenTelemetryConfig {

    private static final Logger log = LoggerFactory.getLogger(OpenTelemetryConfig.class);

    @Bean
    public OpenTelemetry openTelemetry() {
        String endpoint = System.getenv("LANGFUSE_OTLP_ENDPOINT");
        if (endpoint == null || endpoint.isBlank()) {
            log.info("LANGFUSE_OTLP_ENDPOINT not set - tracing disabled (no-op tracer).");
            return OpenTelemetry.noop();
        }
        try {
            OtlpGrpcSpanExporterBuilder exporter = OtlpGrpcSpanExporter.builder().setEndpoint(endpoint);
            addHeaderIfPresent(exporter, "x-langfuse-public-key", System.getenv("LANGFUSE_PUBLIC_KEY"));
            addHeaderIfPresent(exporter, "x-langfuse-secret-key", System.getenv("LANGFUSE_SECRET_KEY"));

            Resource resource = Resource.getDefault().toBuilder()
                    .put(AttributeKey.stringKey("service.name"), "handwrite-ai")
                    .build();

            SdkTracerProvider provider = SdkTracerProvider.builder()
                    .addSpanProcessor(BatchSpanProcessor.builder(exporter.build()).build())
                    .setResource(resource)
                    .build();

            return OpenTelemetrySdk.builder().setTracerProvider(provider).build();
        } catch (RuntimeException e) {
            log.warn("OpenTelemetry initialization failed, using no-op tracer: {}", e.getMessage());
            return OpenTelemetry.noop();
        }
    }

    @Bean
    public Tracer tracer(OpenTelemetry otel) {
        return otel.getTracer("com.task.hwai");
    }

    private static void addHeaderIfPresent(OtlpGrpcSpanExporterBuilder b, String name, String value) {
        if (value != null && !value.isBlank()) {
            b.addHeader(name, value);
        }
    }
}
