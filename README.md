# ✍️ AI Handwritten Form Extractor

> Upload a photo or scan of a handwritten form and get clean, structured **JSON or CSV** back.
> Tesseract OCR reads the page, an LLM (GPT-4o-mini) turns the raw text into named fields with confidence scores.

[![CI](https://github.com/kiran-kumars953/ai-handwritten-form-extractor/actions/workflows/ci.yml/badge.svg)](https://github.com/kiran-kumars953/ai-handwritten-form-extractor/actions/workflows/ci.yml)
![License](https://img.shields.io/badge/license-MIT-green)

<table><tr><td align="center" width="72"><img src="https://go-skill-icons.vercel.app/api/icons?i=java&theme=dark" width="32" height="32" alt="Java"/><br/><sub>Java</sub></td><td align="center" width="72"><img src="https://go-skill-icons.vercel.app/api/icons?i=spring&theme=dark" width="32" height="32" alt="Spring Boot"/><br/><sub>Spring Boot</sub></td><td align="center" width="72"><img src="https://go-skill-icons.vercel.app/api/icons?i=react&theme=dark" width="32" height="32" alt="React"/><br/><sub>React</sub></td><td align="center" width="72"><img src="https://raw.githubusercontent.com/kiran-kumars953/kiran-kumars953/main/assets/ocr.svg" width="32" height="32" alt="Tesseract"/><br/><sub>Tesseract</sub></td><td align="center" width="72"><img src="https://go-skill-icons.vercel.app/api/icons?i=chatgpt&theme=dark" width="32" height="32" alt="OpenAI"/><br/><sub>OpenAI</sub></td><td align="center" width="72"><img src="https://go-skill-icons.vercel.app/api/icons?i=opentelemetry&theme=dark" width="32" height="32" alt="OpenTelemetry"/><br/><sub>OpenTelemetry</sub></td></tr></table>

---

## Why

Clinics, insurers and offices still receive handwritten intake forms. Re-typing them is slow and error-prone.
This project automates the first pass: it reads the form, extracts every field it can find, and returns a
machine-readable result that can be reviewed, exported, or fed into another system.

## Features

- **Image upload** of a form (PNG/JPG, up to 10 MB) with live preview
- **OCR** with Tesseract 5 (via Tess4J), configurable language and tessdata path
- **LLM structuring**: OCR text → strict JSON schema (`document_type`, `pages[].fields[]` with `name`, `value`, `confidence`)
- **Resilient pipeline**: retries OpenAI rate limits (HTTP 429) with exponential backoff; if the model returns invalid JSON, the run still completes with a warning instead of crashing
- **Run tracking**: every upload gets a `runId` with status `QUEUED → PROCESSING → COMPLETED / FAILED`
- **Export** any finished run as **JSON or CSV**
- **Observability**: OpenTelemetry spans for `agent.run`, `ocr.extract`, `llm.structuring` (optional export to Langfuse or any OTLP collector)
- **React UI** with step-by-step progress, JSON/table views and download buttons

## Architecture

```mermaid
flowchart LR
    U[User] -->|image| FE[React UI<br/>frontend/]
    FE -->|POST /v1/uploads| API[Spring Boot API<br/>backend/]
    API -->|save file| ST[(Local storage)]
    API -->|create run| DB[(H2 database<br/>files · runs · extractions)]
    FE -->|GET /v1/runs/:id| API
    API --> AG[AgentService]
    AG -->|1 · OCR| TS[Tesseract via Tess4J]
    AG -->|2 · structure| LLM[OpenAI GPT-4o-mini]
    AG -->|3 · save JSON| DB
    FE -->|POST /v1/exports| API
    API -->|JSON / CSV| FE
    AG -. spans .-> OT[OpenTelemetry → Langfuse]
```

More detail (pipeline steps, data model, design decisions): [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md)

## Tech stack

<table align="center">
<tr><td><b>Backend</b></td><td><table><tr><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=java&theme=dark" width="40" height="40" alt="Java"/><br/>Java</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=spring&theme=dark" width="40" height="40" alt="Spring Boot"/><br/>Spring Boot</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=hibernate&theme=dark" width="40" height="40" alt="Hibernate"/><br/>Hibernate</td><td align="center" width="80"><img src="https://raw.githubusercontent.com/kiran-kumars953/kiran-kumars953/main/assets/icon-h2.svg" width="40" height="40" alt="H2"/><br/>H2</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=maven&theme=dark" width="40" height="40" alt="Maven"/><br/>Maven</td></tr></table></td></tr>
<tr><td><b>AI / OCR</b></td><td><table><tr><td align="center" width="80"><img src="https://raw.githubusercontent.com/kiran-kumars953/kiran-kumars953/main/assets/ocr.svg" width="40" height="40" alt="Tesseract"/><br/>Tesseract</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=chatgpt&theme=dark" width="40" height="40" alt="OpenAI"/><br/>OpenAI</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=opentelemetry&theme=dark" width="40" height="40" alt="OpenTelemetry"/><br/>OpenTelemetry</td></tr></table></td></tr>
<tr><td><b>Frontend</b></td><td><table><tr><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=react&theme=dark" width="40" height="40" alt="React"/><br/>React</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=tailwind&theme=dark" width="40" height="40" alt="Tailwind"/><br/>Tailwind</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=axios&theme=dark" width="40" height="40" alt="Axios"/><br/>Axios</td></tr></table></td></tr>
<tr><td><b>Testing / CI</b></td><td><table><tr><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=junit&theme=dark" width="40" height="40" alt="JUnit 5"/><br/>JUnit 5</td><td align="center" width="80"><img src="https://raw.githubusercontent.com/kiran-kumars953/kiran-kumars953/main/assets/icon-mockito.svg" width="40" height="40" alt="Mockito"/><br/>Mockito</td><td align="center" width="80"><img src="https://go-skill-icons.vercel.app/api/icons?i=githubactions&theme=dark" width="40" height="40" alt="GitHub Actions"/><br/>GitHub Actions</td></tr></table></td></tr>
</table>

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 3.3 (Web, Data JPA), H2 |
| OCR | Tesseract 5 via Tess4J |
| LLM | OpenAI Chat Completions (`gpt-4o-mini`, temperature 0) |
| Observability | OpenTelemetry SDK + OTLP exporter |
| Frontend | React 19, Axios, Tailwind CSS |
| Testing / CI | JUnit 5, Mockito, MockMvc, React Testing Library, GitHub Actions |

## Project structure

```
.
├── backend/                         Spring Boot API
│   ├── src/main/java/com/task/hwai/
│   │   ├── controller/              REST endpoints (uploads, runs, exports)
│   │   ├── service/                 AgentService pipeline, Tesseract OCR, file storage
│   │   ├── config/                  OpenAI client, OpenTelemetry, CORS
│   │   ├── entity/  repo/           JPA entities and repositories
│   │   └── model/                   API DTOs (ExtractionResult, RunResponse, …)
│   ├── src/test/java/…              Unit + API flow tests
│   └── .env.example                 Backend environment variables
├── frontend/                        React app
│   ├── src/components/Home.jsx      Upload, progress, results, export
│   ├── src/App.test.js              UI tests (axios mocked)
│   └── .env.example                 Frontend environment variables
├── docs/                            Architecture and API reference
└── .github/workflows/ci.yml         CI for backend and frontend
```

## Getting started

### Prerequisites

- **Java 21** and Maven (or use the included `./mvnw`)
- **Node.js 18+**
- **Tesseract OCR 5** with English data
  - Windows: [UB Mannheim installer](https://github.com/UB-Mannheim/tesseract/wiki)
  - macOS: `brew install tesseract`
  - Ubuntu/Debian: `sudo apt install tesseract-ocr tesseract-ocr-eng`
- An **OpenAI API key**

### 1. Backend

```bash
cd backend
cp .env.example .env          # then fill in OPENAI_API_KEY and TESSDATA_PREFIX
set -a; source .env; set +a   # macOS/Linux (on Windows, set the variables in your IDE or shell)
./mvnw spring-boot:run        # API on http://localhost:8080
```

### 2. Frontend

```bash
cd frontend
cp .env.example .env          # REACT_APP_API_URL=http://localhost:8080
npm install
npm start                     # UI on http://localhost:3000
```

Open http://localhost:3000, choose a form image and click **Extract**.

### Configuration

| Variable | Default | Purpose |
|---|---|---|
| `OPENAI_API_KEY` | – (required) | Key for the LLM structuring step |
| `OPENAI_MODEL` | `gpt-4o-mini` | Chat model used |
| `TESSDATA_PREFIX` | `/usr/share/tesseract-ocr/5/tessdata` | Folder containing `eng.traineddata` |
| `OCR_LANGUAGE` | `eng` | Tesseract language |
| `STORAGE_DIR` | `./storage` | Where uploads are saved (git-ignored) |
| `CORS_ALLOWED_ORIGINS` | `http://localhost:3000` | Frontend origin(s) |
| `H2_CONSOLE_ENABLED` | `false` | Enable `/h2-console` for local debugging |
| `LANGFUSE_OTLP_ENDPOINT` | – | Turns on trace export when set |

## API

| Method | Endpoint | Description |
|---|---|---|
| `POST` | `/v1/uploads` | Multipart `file` → `{ fileId, runId }` (run is `QUEUED`) |
| `GET` / `POST` | `/v1/runs/{runId}` | Processes a queued run, or returns its status and result |
| `POST` | `/v1/exports` | `{ runId, format: "json" \| "csv" }` → file download |

Example result:

```json
{
  "file_id": "6c4f…",
  "run_id": "b1a2…",
  "document_type": "health_form",
  "pages": [
    {
      "page": 1,
      "fields": [
        { "name": "patient_name", "value": "Asha Rao", "confidence": 0.91 },
        { "name": "date_of_birth", "value": "12/04/1990", "confidence": 0.84 }
      ],
      "tables": []
    }
  ],
  "warnings": [],
  "processing_time_ms": 2310
}
```

Full reference with curl examples: [docs/API.md](docs/API.md)

## Testing

```bash
cd backend  && ./mvnw verify                      # JUnit: pipeline, storage, CSV export, full API flow, real OCR
cd frontend && npm test -- --watchAll=false       # React Testing Library
```

The OCR integration test renders text into an image and reads it back with the real Tesseract engine; it is
skipped automatically if Tesseract data is not installed. The OpenAI client is mocked in tests, so no key or
network access is needed. CI runs both suites on every push.

## Limitations and roadmap

- Processing is synchronous in the MVP: the first `GET /v1/runs/{id}` does the work. Next step: a queue + worker.
- H2 is in-memory, so results reset on restart. PostgreSQL is a config change (`MODE=PostgreSQL` is already used).
- OCR quality depends on handwriting and scan quality; Tesseract is weaker on cursive than on block letters.
  Planned: image preprocessing (deskew, thresholding) and a vision-model fallback for low-confidence pages.
- Confidence for the OCR step is page-level; field-level confidence comes from the LLM.
- Single-page images only; multi-page PDF support is planned.

## Security

API keys are read from environment variables only and are never committed. Uploaded forms may contain personal
data: they are stored locally under a git-ignored folder, and OCR/LLM text is only logged at debug level.
See [SECURITY.md](SECURITY.md).

## Author

**Kiran Kumar S** · Software / AI Engineer, Bangalore
[Portfolio](https://me.nmstudios.ai) · [LinkedIn](https://www.linkedin.com/in/kiran-kumar-s953/) · [GitHub](https://github.com/kiran-kumars953)

## License

[MIT](LICENSE)
