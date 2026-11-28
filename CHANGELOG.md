# Changelog

## [1.0.0] - 2026-11-28

### Added
- Tests: AgentService pipeline (success, invalid-JSON fallback, OCR failure), storage, CSV export,
  full upload → run → export API flow, real Tesseract OCR integration test, React UI tests.
- GitHub Actions CI for backend (Java 21 + Tesseract) and frontend (Node 22).
- README, architecture and API docs, `.env.example` files, license and community files.

### Changed
- Repository restructured into `backend/` and `frontend/`.
- OpenAI key, model, Tesseract path/language, storage dir and CORS origins are configurable via environment variables.
- OpenTelemetry tracing is opt-in (no-op unless `LANGFUSE_OTLP_ENDPOINT` is set).
- Logging uses SLF4J; extracted text is no longer printed to the console.
- Upload file names are sanitised; CORS restricted to the frontend origin instead of `*`.
- Removed unused dependencies (LangChain4j, AWS S3) and the create-react-app boilerplate.

## [0.1.0] - 2025-11

### Added
- Initial version: Spring Boot API with Tesseract OCR + OpenAI structuring, H2 persistence,
  JSON/CSV export, and a React upload/progress/results UI.
