# Security

## Reporting a vulnerability

Please do not open a public issue for security problems. Email **kirankumar953863@gmail.com** with
details and steps to reproduce. You can expect a reply within a few days.

## Handling of secrets and data

- The OpenAI key and optional Langfuse keys are read from environment variables only.
- Uploaded images are stored under `STORAGE_DIR` (default `backend/storage/`), which is git-ignored.
- OCR text and LLM output can contain personal data, so they are only logged at `DEBUG` level.
- Upload file names are sanitised to prevent path traversal; uploads are limited to 10 MB.
- CORS is restricted to the configured frontend origin(s), and the H2 console is disabled by default.
