from pathlib import Path

import httpx
import pytest

from vyron.desktop.onboarding import (
    inspect_ollama,
    parse_ollama_models,
    save_local_model_settings,
    validate_local_ollama_url,
)


def test_local_ollama_url_accepts_loopback_only() -> None:
    assert validate_local_ollama_url("http://127.0.0.1:11434/") == "http://127.0.0.1:11434"
    assert validate_local_ollama_url("http://localhost:11434") == "http://localhost:11434"


@pytest.mark.parametrize(
    "url",
    [
        "https://127.0.0.1:11434",
        "http://192.168.1.10:11434",
        "http://example.com",
        "http://user:pass@127.0.0.1:11434",
        "http://127.0.0.1:11434/api",
    ],
)
def test_local_ollama_url_rejects_non_loopback_or_ambiguous_urls(url: str) -> None:
    with pytest.raises(ValueError):
        validate_local_ollama_url(url)


def test_parse_ollama_models_filters_invalid_and_duplicate_names() -> None:
    assert parse_ollama_models(
        {"models": [{"name": "llama3.2:3b"}, {"name": "llama3.2:3b"}, {"name": "../bad"}]}
    ) == ["llama3.2:3b"]


def test_parse_ollama_models_rejects_invalid_payload() -> None:
    with pytest.raises(ValueError, match="unexpected model-list"):
        parse_ollama_models({"items": []})


def test_inspect_ollama_reports_local_version_and_models(monkeypatch) -> None:
    class FakeClient:
        def __init__(self, timeout):
            self.timeout = timeout

        def __enter__(self):
            return self

        def __exit__(self, *args):
            return False

        def get(self, url):
            if url.endswith("/api/version"):
                return httpx.Response(200, json={"version": "0.5.1"}, request=httpx.Request("GET", url))
            return httpx.Response(
                200, json={"models": [{"name": "llama3.2:3b"}]},
                request=httpx.Request("GET", url),
            )

    monkeypatch.setattr("vyron.desktop.onboarding.httpx.Client", FakeClient)
    result = inspect_ollama("http://127.0.0.1:11434")
    assert result["ok"] is True
    assert result["version"] == "0.5.1"
    assert result["models"] == ["llama3.2:3b"]


def test_inspect_ollama_handles_unavailable_service(monkeypatch) -> None:
    def fail_client(*args, **kwargs):
        raise httpx.ConnectError("connection refused")

    monkeypatch.setattr("vyron.desktop.onboarding.httpx.Client", fail_client)
    result = inspect_ollama("http://127.0.0.1:11434")
    assert result["ok"] is False
    assert "connection refused" in str(result["error"])


def test_save_local_model_settings_preserves_existing_secrets_and_comments(tmp_path: Path) -> None:
    env_path = tmp_path / ".env"
    env_path.write_text(
        "# keep this comment\nVYRON_OPENAI_API_KEY=do-not-touch\n"
        "VYRON_OLLAMA_MODEL=old-model\nVYRON_OLLAMA_BASE_URL=http://localhost:11434\n",
        encoding="utf-8",
    )
    save_local_model_settings(env_path, "http://127.0.0.1:11434", "llama3.2:3b")
    content = env_path.read_text(encoding="utf-8")
    assert "# keep this comment" in content
    assert "VYRON_OPENAI_API_KEY=do-not-touch" in content
    assert "VYRON_OLLAMA_MODEL=llama3.2:3b" in content
    assert "VYRON_OLLAMA_BASE_URL=http://127.0.0.1:11434" in content
    assert content.count("VYRON_OLLAMA_MODEL=") == 1


def test_save_local_model_settings_rejects_invalid_model_without_writing(tmp_path: Path) -> None:
    env_path = tmp_path / ".env"
    with pytest.raises(ValueError):
        save_local_model_settings(env_path, "http://127.0.0.1:11434", "../model")
    assert not env_path.exists()
