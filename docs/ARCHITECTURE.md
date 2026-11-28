# Architecture

## Components

| Component | Location | Responsibility |
|---|---|---|
| React UI | `frontend/src/components/Home.jsx` | Upload an image, show progress messages, render the result as JSON or a table, download JSON/CSV |
| `UploadController` | `backend/.../controller/` | Stores the file and creates a `QUEUED` run |
| `RunController` | `backend/.../controller/` | Triggers processing, returns run status/result, exports JSON/CSV |
| `StorageService` | `backend/.../service/` | Saves uploads to local disk with a sanitised, ID-prefixed name |
| `SimpleOcrTool` | `backend/.../service/` | Runs Tesseract (Tess4J) and returns page text as tokens |
| `AgentService` | `backend/.../service/` | Orchestrates OCR → LLM → validation → persistence |
| `OpenAiConfig` | `backend/.../config/` | OpenAI client built from `OPENAI_API_KEY` |
| `OpenTelemetryConfig` | `backend/.../config/` | Opt-in OTLP tracing (no-op when not configured) |
| `WebConfig` | `backend/.../config/` | CORS for the frontend origin |

## Request flow

```mermaid
sequenceDiagram
    participant UI as React UI
    participant API as Spring Boot API
    participant AG as AgentService
    participant OCR as Tesseract
    participant LLM as OpenAI
    participant DB as H2

    UI->>API: POST /v1/uploads (multipart image)
    API->>DB: save FileEntity + RunEntity(QUEUED)
    API-->>UI: { fileId, runId }
    UI->>API: GET /v1/runs/{runId}
    API->>AG: run(fileId, runId, path)
    AG->>DB: status = PROCESSING
    AG->>OCR: doOCR(image)
    OCR-->>AG: raw text
    AG->>LLM: system prompt (strict JSON schema) + OCR text
    LLM-->>AG: JSON (retried on HTTP 429)
    AG->>AG: strip fences, parse, enforce file/run IDs
    AG->>DB: ExtractionEntity + avg confidence, status = COMPLETED
    API-->>UI: { status, result }
    UI->>API: POST /v1/exports { runId, format }
    API-->>UI: extraction.json / extraction.csv
```

## Pipeline details

1. **OCR**: Tesseract reads the whole page. The result is wrapped as a `PageResult` with a page-level confidence.
2. **Prompt**: the system prompt fixes the output schema and forbids any text outside JSON. Temperature is 0 for
   repeatable output.
3. **Rate limits**: OpenAI `429` responses are retried up to 5 times with backoff (1.2 s → 16 s).
4. **Validation**: markdown fences and surrounding text are stripped, then the JSON is parsed into the
   `ExtractionResult` record. The server always overwrites `file_id` and `run_id` with its own values.
5. **Fallback**: if the LLM call fails or the JSON is invalid, the run is saved as `COMPLETED` with an empty
   result and a warning, so the UI always gets an answer. An OCR failure marks the run `FAILED` with the error.
6. **Persistence**: the result JSON and the average field confidence are stored per run.

## Data model

```mermaid
erDiagram
    FILES ||--o{ RUNS : "processed by"
    RUNS ||--o| EXTRACTIONS : produces
    FILES {
        uuid file_id PK
        string name
        string mime_type
        long size
        string storage_uri
        instant created_at
    }
    RUNS {
        uuid run_id PK
        uuid file_id
        string status "QUEUED | PROCESSING | COMPLETED | FAILED"
        instant started_at
        instant completed_at
        string error
    }
    EXTRACTIONS {
        long id PK
        uuid run_id
        string document_type
        text result_json
        double avg_confidence
        instant created_at
    }
```

## Design decisions

- **OCR first, LLM second**: Tesseract is free and local; the LLM only sees text, which keeps cost low and makes
  the structuring step easy to test with a mocked client.
- **Strict schema + server-side ID enforcement**: the model decides field names and values, never identifiers.
- **Graceful degradation**: a bad LLM answer becomes a warning, not a 500 error.
- **Tracing is opt-in**: no collector is needed for local development or CI.
- **Synchronous MVP**: simple to run and reason about; the `RunStatus` lifecycle is already in place for moving
  processing to a background worker.
