package com.task.hwai.controller;

import java.nio.file.Path;
import java.util.UUID;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.task.hwai.model.ExtractionResult;
import com.task.hwai.model.RunResponse;
import com.task.hwai.model.RunStatus;
import com.task.hwai.repo.ExtractionRepo;
import com.task.hwai.repo.FileRepo;
import com.task.hwai.repo.RunRepo;
import com.task.hwai.service.AgentService;

/**
 * Run lifecycle and exports:
 * <ul>
 *   <li>{@code GET|POST /v1/runs/{runId}} - processes a QUEUED run (synchronously, MVP) or returns its status/result.</li>
 *   <li>{@code POST /v1/exports} - downloads a finished extraction as JSON or CSV.</li>
 * </ul>
 */
@RestController
@RequestMapping("/v1")
public class RunController {
    private final RunRepo runRepo;
    private final ExtractionRepo extractionRepo;
    private final FileRepo fileRepo;
    private final AgentService agent;

    public RunController(RunRepo runRepo, ExtractionRepo extractionRepo, FileRepo fileRepo, AgentService agent) {
        this.runRepo = runRepo; this.extractionRepo = extractionRepo; this.fileRepo = fileRepo; this.agent = agent;
    }

    @GetMapping("/runs/{runId}")
    public ResponseEntity<RunResponse> getRun(@PathVariable UUID runId) throws Exception {
        var run = runRepo.findById(runId).orElse(null);
        if (run == null) return ResponseEntity.notFound().build();

        // MVP: if still queued → trigger processing synchronously
        if (run.getStatus() == RunStatus.QUEUED) {
            var file = fileRepo.findById(run.getFileId()).orElseThrow();
            var result = agent.run(file.getFileId(), runId, Path.of(file.getStorageUri()));
            return ResponseEntity.ok(new RunResponse(RunStatus.COMPLETED, result, null));
        }

        if (run.getStatus() == RunStatus.COMPLETED) {
            var ex = extractionRepo.findByRunId(runId).orElse(null);
            ExtractionResult result = ex != null ? JsonUtil.read(ex.getResultJson(), ExtractionResult.class) : null;
            return ResponseEntity.ok(new RunResponse(RunStatus.COMPLETED, result, null));
        }

        if (run.getStatus() == RunStatus.FAILED) {
            return ResponseEntity.ok(new RunResponse(RunStatus.FAILED, null, run.getError()));
        }

        return ResponseEntity.ok(new RunResponse(run.getStatus(), null, null));
    }

    @PostMapping("/runs/{runId}")
    public ResponseEntity<RunResponse> postRun(@PathVariable UUID runId) throws Exception {
        // Allow clients to POST to the same resource to trigger processing (returns same shape as GET)
        var run = runRepo.findById(runId).orElse(null);
        if (run == null) return ResponseEntity.notFound().build();

        if (run.getStatus() == RunStatus.QUEUED) {
            var file = fileRepo.findById(run.getFileId()).orElseThrow();
            var result = agent.run(file.getFileId(), runId, Path.of(file.getStorageUri()));
            return ResponseEntity.ok(new RunResponse(RunStatus.COMPLETED, result, null));
        }

        if (run.getStatus() == RunStatus.COMPLETED) {
            var ex = extractionRepo.findByRunId(runId).orElse(null);
            ExtractionResult result = ex != null ? JsonUtil.read(ex.getResultJson(), ExtractionResult.class) : null;
            return ResponseEntity.ok(new RunResponse(RunStatus.COMPLETED, result, null));
        }

        if (run.getStatus() == RunStatus.FAILED) {
            return ResponseEntity.ok(new RunResponse(RunStatus.FAILED, null, run.getError()));
        }

        return ResponseEntity.ok(new RunResponse(run.getStatus(), null, null));
    }

    @PostMapping("/exports")
    public ResponseEntity<?> export(@RequestBody ExportReq req) {
        var ex = extractionRepo.findByRunId(req.runId()).orElse(null);
        if (ex == null) return ResponseEntity.notFound().build();
        if ("csv".equalsIgnoreCase(req.format())) {
            var csv = CsvUtil.fromExtractionJson(ex.getResultJson());
            return ResponseEntity.ok()
                    .header("Content-Disposition", "attachment; filename=extraction.csv")
                    .body(csv);
        }
        return ResponseEntity.ok()
                .header("Content-Disposition", "attachment; filename=extraction.json")
                .body(ex.getResultJson());
    }

    public record ExportReq(UUID runId, String format) {}

    // tiny json/csv helpers (inline for brevity)
    // tiny json helper (snake_case tolerant + ignore unknowns)
static class JsonUtil {
  private static final com.fasterxml.jackson.databind.ObjectMapper M =
      new com.fasterxml.jackson.databind.ObjectMapper()
          .setPropertyNamingStrategy(
              com.fasterxml.jackson.databind.PropertyNamingStrategies.SNAKE_CASE)
          .configure(
              com.fasterxml.jackson.databind.DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES,
              false);

  static <T> T read(String s, Class<T> t) {
    try {
      return M.readValue(s, t);
    } catch (Exception e) {
      throw new RuntimeException(e);
    }
  }
}


    static class CsvUtil {
        static String fromExtractionJson(String json) {
            var M = new com.fasterxml.jackson.databind.ObjectMapper();
            try {
                var node = M.readTree(json);
                var pages = node.get("pages");
                var sb = new StringBuilder("page,field,value,confidence\n");
                if (pages != null && pages.isArray()) {
                    for (var p : pages) {
                        int page = p.path("page").asInt(1);
                        var fields = p.get("fields");
                        if (fields != null && fields.isArray()) {
                            for (var f : fields) {
                                sb.append(page).append(",")
                                        .append(escapeNode(f.get("name"))).append(",")
                                        .append(escapeNode(f.get("value"))).append(",")
                                        .append(safeText(f.get("confidence")))
                                        .append("\n");
                            }
                        }
                    }
                }
                return sb.toString();
            } catch (Exception e) { throw new RuntimeException(e); }
        }
        static String safeText(com.fasterxml.jackson.databind.JsonNode n) {
            if (n == null || n.isNull()) return "";
            return n.isValueNode() ? n.asText("") : n.toString();
        }
        static String escape(String s){ if (s==null) s=""; return "\"" + s.replace("\"","\"\"") + "\""; }
        static String escapeNode(com.fasterxml.jackson.databind.JsonNode n) { return escape(safeText(n)); }
    }
}
