import sqlite3
from pathlib import Path

from fastapi.testclient import TestClient

from vyron.api import app as app_module
from vyron.api.app import app, init_database, save_message, search_messages


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["version"] == "0.3.0"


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


def test_cloud_request_without_consent_is_rejected_before_sending(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")

    class NeverCalledProvider:
        def __init__(self, **kwargs) -> None:
            raise AssertionError("Cloud provider must not be initialized without consent")

    monkeypatch.setattr(app_module, "OpenAIResponsesProvider", NeverCalledProvider)
    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "private prompt", "provider": "openai"})
    assert response.status_code == 403
    assert "No data was sent" in response.json()["detail"]
    with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
        assert connection.execute("SELECT COUNT(*) FROM messages").fetchone()[0] == 0


def test_cloud_request_requires_cloud_configuration(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", False)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")
    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "x", "provider": "openai", "cloud_consent": True})
    assert response.status_code == 403
    assert "disabled" in response.json()["detail"]


def test_cloud_request_requires_api_key(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", None)
    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "x", "provider": "openai", "cloud_consent": True})
    assert response.status_code == 503
    assert "No cloud request was made" in response.json()["detail"]


def test_ollama_provider_is_selected_by_default(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    captured = {}

    class FakeOllamaProvider:
        def __init__(self, base_url: str, model: str) -> None:
            pass
        async def chat(self, message: str) -> str:
            captured["prompt"] = message
            return "local response"

    monkeypatch.setattr(app_module, "OllamaProvider", FakeOllamaProvider)
    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "hello"})
    assert response.status_code == 200
    assert response.json()["provider"] == "ollama"
    assert response.json()["reply"] == "local response"
    assert captured["prompt"] == "hello"


def test_memory_search_is_persistent_and_conversation_scoped(tmp_path: Path) -> None:
    db = tmp_path / "vyron.db"
    init_database(db)
    save_message(db, "alpha", "user", "The delivery dashboard uses Power BI.")
    save_message(db, "beta", "user", "The banking dashboard uses MySQL.")
    assert len(search_messages(db, "dashboard", None, 10)) == 2
    results = search_messages(db, "dashboard", "alpha", 10)
    assert len(results) == 1
    assert results[0]["conversation_id"] == "alpha"
    assert "Power BI" in results[0]["content"]


def test_memory_search_endpoint_and_history(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        save_message(tmp_path / "data" / "vyron.db", "thread-1", "user", "Remember my logistics project.")
        search = client.get("/api/v1/memory/search", params={"q": "logistics"})
        history = client.get("/api/v1/conversations/thread-1/messages")
    assert search.status_code == 200
    assert search.json()["count"] == 1
    assert history.status_code == 200
    assert history.json()["messages"][0]["role"] == "user"


def test_local_history_is_used_but_cloud_prompt_stays_current_message_only(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    captured = {}

    class FakeOllama:
        def __init__(self, base_url: str, model: str) -> None:
            pass
        async def chat(self, message: str) -> str:
            captured["local"] = message
            return "local answer"

    monkeypatch.setattr(app_module, "OllamaProvider", FakeOllama)
    with TestClient(app) as client:
        save_message(tmp_path / "data" / "vyron.db", "thread", "user", "My project is logistics analytics.")
        local = client.post("/api/v1/chat", json={"message": "Which project?", "conversation_id": "thread"})
    assert local.status_code == 200
    assert "logistics analytics" in captured["local"]

    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")

    class FakeCloud:
        def __init__(self, **kwargs) -> None:
            pass
        async def chat(self, message: str) -> str:
            captured["cloud"] = message
            return "cloud answer"

    monkeypatch.setattr(app_module, "OpenAIResponsesProvider", FakeCloud)
    with TestClient(app) as client:
        cloud = client.post("/api/v1/chat", json={
            "message": "Which project?", "conversation_id": "thread",
            "provider": "openai", "cloud_consent": True,
        })
    assert cloud.status_code == 200
    assert captured["cloud"] == "Which project?"
