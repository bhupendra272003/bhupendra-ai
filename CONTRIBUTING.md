# Contributing

1. Create a feature branch from `develop`.
2. Keep platform-specific operations behind `vyron.platform` adapters.
3. Add tests for new behavior and security-sensitive paths.
4. Run `uv run pytest -q` and `uv run ruff check .` before opening a pull request.
5. Never commit secrets, local databases, logs, generated caches, or personal data.
6. Do not modify the separate VyronOS repository as part of VYRON AI development.
