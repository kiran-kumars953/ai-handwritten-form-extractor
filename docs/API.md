# API reference

Base URL: `http://localhost:8080`

## Upload a form

`POST /v1/uploads` (multipart/form-data, field `file`, max 10 MB)

```bash
curl -F "file=@form.jpg" http://localhost:8080/v1/uploads
```

```json
{ "fileId": "6c4f2c1e-…", "runId": "b1a2d9f0-…" }
```

## Process / check a run

`GET /v1/runs/{runId}` (or `POST`, same behaviour)

- If the run is `QUEUED`, it is processed now (OCR + LLM) and the result is returned.
- If it is `COMPLETED`, the stored result is returned.
- If it is `FAILED`, `error` explains why.
- Unknown `runId` → `404`.

```bash
curl http://localhost:8080/v1/runs/b1a2d9f0-…
```

```json
{
  "status": "COMPLETED",
  "result": {
    "file_id": "6c4f2c1e-…",
    "run_id": "b1a2d9f0-…",
    "document_type": "health_form",
    "pages": [
      {
        "page": 1,
        "fields": [{ "name": "patient_name", "value": "Asha Rao", "confidence": 0.91 }],
        "tables": []
      }
    ],
    "warnings": [],
    "processing_time_ms": 2310
  },
  "error": null
}
```

## Export a result

`POST /v1/exports` with JSON body `{ "runId": "…", "format": "json" | "csv" }`

```bash
curl -X POST http://localhost:8080/v1/exports \
  -H "Content-Type: application/json" \
  -d '{"runId":"b1a2d9f0-…","format":"csv"}' -o extraction.csv
```

CSV columns: `page,field,value,confidence` (values are quoted and escaped).

Unknown or unfinished `runId` → `404`.
