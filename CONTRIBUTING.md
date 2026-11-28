# Contributing

Thanks for your interest! Issues and pull requests are welcome.

1. Fork the repo and create a branch: `git checkout -b feature/short-description`
2. Follow the setup in the [README](README.md#getting-started).
3. Keep changes focused and add or update tests:
   - Backend: `cd backend && ./mvnw verify`
   - Frontend: `cd frontend && npm test -- --watchAll=false`
4. Never commit secrets. Use the `.env.example` files as templates and keep real values in git-ignored `.env` files.
5. Open a pull request describing what changed and why. CI must pass before merge.

Please do not attach real forms containing personal data to issues; use synthetic samples.
