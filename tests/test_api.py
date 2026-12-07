from pathlib import Path

from fastapi.testclient import TestClient

from vyron.api import app as app_module
from vyron.api.app import app


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["version"] == "0.2.0"


def test_provider_status_reports_cloud_off_by_default() -> None:
    original = app_module.settings.cloud_enabled
    app_module.settings.cloud_enabled = False
    try:
        with TestClient(app) as client:
            response = client.get("/api/v1/providers")
        assert response.status_code == 200
        assert response.json()["local"]["available"] is True
        assert response.json()["cloud"]["enabled"] is False
        assert response.json()["cloud"]["requires_per_request_consent"] is True
    finally:
        app_module.settings.cloud_enabled = original


def test_cloud_request_without_consent_is_rejected_before_sending(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")

    class NeverCalledProvider:
        def __init__(self, **kwargs) -> None:
            raise AssertionError("Cloud provider must not be initialized without consent")

    monkeypatch.setattr(app_module, "OpenAIResponsesProvider", NeverCalledProvider)
    with TestClient(app) as client:
        response = client.post(
            "/api/v1/chat",
            json={"message": "private prompt", "provider": "openai"},
        )

    assert response.status_code == 403
    assert "No data was sent" in response.json()["detail"]

    import sqlite3

    with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
        count = connection.execute("SELECT COUNT(*) FROM messages").fetchone()[0]
    assert count == 0


def test_cloud_request_requires_cloud_configuration(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", False)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/chat",
            json={
                "message": "send only with consent",
                "provider": "openai",
                "cloud_consent": True,
            },
        )

    assert response.status_code == 403
    assert "disabled" in response.json()["detail"]


def test_cloud_request_requires_api_key(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", None)

    with TestClient(app) as client:
        response = client.post(
            "/api/v1/chat",
            json={
                "message": "send only with consent",
                "provider": "openai",
                "cloud_consent": True,
            },
        )

    assert response.status_code == 503
    assert "No cloud request was made" in response.json()["detail"]


def test_ollama_provider_is_selected_by_default(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")

    class FakeOllamaProvider:
        def __init__(self, base_url: str, model: str) -> None:
            self.base_url = base_url
            self.model = model

        async def chat(self, message: str) -> str:
            return "local response"

    monkeypatch.setattr(app_module, "OllamaProvider", FakeOllamaProvider)
    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "hello"})

    assert response.status_code == 200
    assert response.json()["provider"] == "ollama"
    assert response.json()["reply"] == "local response"
