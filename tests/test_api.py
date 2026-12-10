import sqlite3
from pathlib import Path

from fastapi.testclient import TestClient

from vyron.api import app as app_module
from vyron.api.app import app, init_database, save_message, search_messages
from vyron.tools import execute_tool, get_tool_policy
from vyron.tools.registry import ToolExecutionError


def test_health_endpoint() -> None:
    with TestClient(app) as client:
        response = client.get("/health")
    assert response.status_code == 200
    assert response.json()["status"] == "ok"
    assert response.json()["version"] == "0.10.0"



def test_diagnostics_reports_local_models_and_storage_without_secrets(tmp_path: Path, monkeypatch) -> None:
    data_dir = tmp_path / "private-data"
    monkeypatch.setattr(app_module.settings, "data_dir", data_dir)
    monkeypatch.setattr(app_module.settings, "ollama_model", "llama3.2:3b")
    monkeypatch.setattr(app_module.settings, "ollama_vision_model", "llava:7b")
    monkeypatch.setattr(app_module.settings, "openai_api_key", "must-not-leak")
    app_module.init_database(data_dir / "vyron.db")
    (data_dir / "workspace").mkdir()
    monkeypatch.setattr(
        app_module, "inspect_ollama",
        lambda url, timeout=3.0: {
            "ok": True, "version": "0.5.0",
            "models": ["llama3.2:3b", "llava:7b"], "error": "",
        },
    )
    with TestClient(app) as client:
        response = client.get("/api/v1/diagnostics")
    assert response.status_code == 200
    payload = response.json()
    assert payload["overall"] == "ready"
    assert payload["ollama"]["chat_model_status"] == "available"
    assert payload["ollama"]["installed_models"] == ["llama3.2:3b", "llava:7b"]
    assert payload["vision"]["status"] == "available"
    assert payload["storage"]["database"]["integrity"] == "ok"
    assert payload["storage"]["workspace"]["writable"] is True
    assert "must-not-leak" not in response.text
    assert str(data_dir) not in response.text


def test_diagnostics_reports_missing_local_model_and_storage(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "missing-data")
    monkeypatch.setattr(app_module.settings, "ollama_model", "missing-model")
    monkeypatch.setattr(
        app_module, "inspect_ollama",
        lambda url, timeout=3.0: {
            "ok": False, "version": "", "models": [], "error": "not reachable",
        },
    )
    with TestClient(app) as client:
        response = client.get("/api/v1/diagnostics")
    payload = response.json()
    assert response.status_code == 200
    assert payload["overall"] == "attention"
    assert payload["ollama"]["status"] == "unavailable"
    assert payload["ollama"]["chat_model_status"] == "unknown"
    assert payload["ollama"]["installed_model_count"] == 0
    assert payload["ollama"]["installed_models"] == []
    assert payload["vision"]["status"] == "unknown"
    # The API startup lifecycle initializes its local database and workspace.
    assert payload["storage"]["database"]["exists"] is True
    assert payload["storage"]["database"]["integrity"] == "ok"
    assert payload["storage"]["workspace"]["exists"] is True


def test_diagnostics_distinguishes_reachable_service_from_missing_models(tmp_path: Path, monkeypatch) -> None:
    data_dir = tmp_path / "private-data"
    monkeypatch.setattr(app_module.settings, "data_dir", data_dir)
    monkeypatch.setattr(app_module.settings, "ollama_model", "not-installed:latest")
    monkeypatch.setattr(app_module.settings, "ollama_vision_model", "also-not-installed:latest")
    app_module.init_database(data_dir / "vyron.db")
    (data_dir / "workspace").mkdir()
    monkeypatch.setattr(
        app_module, "inspect_ollama",
        lambda url, timeout=3.0: {
            "ok": True, "version": "0.5.0", "models": ["llama3.2:3b"], "error": "",
        },
    )
    with TestClient(app) as client:
        payload = client.get("/api/v1/diagnostics").json()
    assert payload["ollama"]["status"] == "ready"
    assert payload["ollama"]["chat_model_status"] == "missing"
    assert payload["vision"]["status"] == "missing"
    assert payload["ollama"]["installed_models"] == ["llama3.2:3b"]


def test_provider_status_reports_actual_local_and_cloud_availability(monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "cloud_enabled", False)
    monkeypatch.setattr(app_module, "inspect_ollama", lambda *args, **kwargs: {"ok": False})
    with TestClient(app) as client:
        unavailable = client.get("/api/v1/providers")
    assert unavailable.status_code == 200
    assert unavailable.json()["local"]["available"] is False
    assert unavailable.json()["cloud"]["enabled"] is False
    assert unavailable.json()["cloud"]["requires_per_request_consent"] is True

    monkeypatch.setattr(app_module, "inspect_ollama", lambda *args, **kwargs: {"ok": True})
    with TestClient(app) as client:
        available = client.get("/api/v1/providers")
    assert available.json()["local"]["available"] is True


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



def test_local_chat_failure_never_falls_back_to_cloud(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "cloud_enabled", True)
    monkeypatch.setattr(app_module.settings, "openai_api_key", "test-key")

    class BrokenOllama:
        def __init__(self, base_url: str, model: str) -> None:
            pass

        async def chat(self, message: str) -> str:
            raise RuntimeError("local model unavailable")

    class ForbiddenCloud:
        def __init__(self, **kwargs) -> None:
            raise AssertionError("A local failure must never trigger cloud fallback")

    monkeypatch.setattr(app_module, "OllamaProvider", BrokenOllama)
    monkeypatch.setattr(app_module, "OpenAIResponsesProvider", ForbiddenCloud)

    with TestClient(app) as client:
        response = client.post("/api/v1/chat", json={"message": "keep this local"})

    assert response.status_code == 502
    assert "AI provider error" in response.json()["detail"]
    with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
        rows = connection.execute("SELECT role, content FROM messages").fetchall()
    assert rows == [("user", "keep this local")]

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
            "provider": "openai", "cloud_consent": True})
    assert cloud.status_code == 200
    assert captured["cloud"] == "Which project?"


def test_tool_catalog_and_explicit_approval(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        catalog = client.get("/api/v1/tools")
        denied = client.post("/api/v1/tools/list_workspace_files/execute", json={"approved": False})
        audit = client.get("/api/v1/tools/audit")
    assert catalog.status_code == 200
    assert catalog.json()["execution_policy"] == "explicit_approval_per_call"
    assert denied.status_code == 403
    assert audit.json()["events"][0]["status"] == "denied"



def test_tool_policy_contract_requires_approval_for_every_registered_tool() -> None:
    for name in app_module.TOOL_CATALOG:
        policy = get_tool_policy(name)
        assert policy.risk in {"low", "medium", "high"}
        assert policy.approval_required is True
    try:
        get_tool_policy("unregistered_tool")
        raise AssertionError("Unknown tools must not receive a policy.")
    except ToolExecutionError as exc:
        assert "Unknown" in str(exc)


def test_approved_tool_can_list_read_and_create_files(tmp_path: Path) -> None:
    workspace = tmp_path / "workspace"
    workspace.mkdir()
    (workspace / "notes.md").write_text("hello VYRON", encoding="utf-8")
    assert execute_tool("list_workspace_files", {}, workspace)["files"][0]["path"] == "notes.md"
    assert execute_tool("read_text_file", {"path": "notes.md"}, workspace)["content"] == "hello VYRON"
    result = execute_tool("create_text_file", {"path": "new.txt", "content": "safe note"}, workspace)
    assert result["created"] is True
    assert (workspace / "new.txt").read_text(encoding="utf-8") == "safe note"


def test_tool_rejects_path_traversal_and_overwrite(tmp_path: Path) -> None:
    workspace = tmp_path / "workspace"
    workspace.mkdir()
    (workspace / "existing.txt").write_text("original", encoding="utf-8")
    try:
        execute_tool("read_text_file", {"path": "../secret.txt"}, workspace)
        raise AssertionError("Traversal should be rejected")
    except ToolExecutionError as exc:
        assert "inside" in str(exc)
    try:
        execute_tool("create_text_file", {"path": "existing.txt", "content": "replace"}, workspace)
        raise AssertionError("Overwrite should be rejected")
    except ToolExecutionError as exc:
        assert "already exists" in str(exc)
    assert (workspace / "existing.txt").read_text(encoding="utf-8") == "original"


def test_tool_api_requires_approval_and_audits_success(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        result = client.post("/api/v1/tools/create_text_file/execute", json={
            "approved": True, "arguments": {"path": "approved.md", "content": "created"}})
        audit = client.get("/api/v1/tools/audit")
    assert result.status_code == 200
    assert result.json()["result"]["created"] is True
    assert audit.json()["events"][0]["status"] == "success"


def test_tool_rejects_disallowed_file_types_and_unknown_names(tmp_path: Path) -> None:
    workspace = tmp_path / "workspace"
    workspace.mkdir()
    try:
        execute_tool("create_text_file", {"path": "run.py", "content": "print(1)"}, workspace)
        raise AssertionError("Executable file type should be rejected")
    except ToolExecutionError as exc:
        assert "Only" in str(exc)
    try:
        execute_tool("run_shell", {"command": "whoami"}, workspace)
        raise AssertionError("Unknown tools must be rejected")
    except ToolExecutionError as exc:
        assert "Unknown" in str(exc)



def _sample_plan() -> dict:
    return {
        "title": "Prepare a project brief",
        "objective": "Create a concise and evidence-based project brief.",
        "steps": [
            {"id": "research", "title": "Collect evidence", "description": "Gather relevant facts.",
             "agent": "research", "depends_on": []},
            {"id": "draft", "title": "Write the brief", "description": "Draft the project brief.",
             "agent": "writing", "depends_on": ["research"]},
        ],
    }


def test_agent_plan_rejects_cycles_and_unknown_roles() -> None:
    with TestClient(app) as client:
        cycle = _sample_plan()
        cycle["steps"][0]["depends_on"] = ["draft"]
        assert client.post("/api/v1/agents/plan", json=cycle).status_code == 422
        unknown = _sample_plan()
        unknown["steps"][0]["agent"] = "shell"
        assert client.post("/api/v1/agents/plan", json=unknown).status_code == 422


def test_supervised_workflow_requires_approval_and_tracks_dependencies(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        plan = client.post("/api/v1/agents/plan", json=_sample_plan())
        assert plan.status_code == 200
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        assert created.status_code == 200
        workflow_id = created.json()["workflow_id"]
        denied = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/complete",
            json={"result": "Evidence collected."},
        )
        assert denied.status_code == 409
        not_approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": False}
        )
        assert not_approved.status_code == 403
        approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": True}
        )
        assert approved.status_code == 200
        blocked = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/draft/complete",
            json={"result": "Draft ready."},
        )
        assert blocked.status_code == 409
        first = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/complete",
            json={"result": "Evidence collected."},
        )
        assert first.status_code == 200
        second = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/draft/complete",
            json={"result": "Draft ready."},
        )
        assert second.status_code == 200
        assert second.json()["workflow_status"] == "completed"
        fetched = client.get(f"/api/v1/agents/workflows/{workflow_id}")
        assert fetched.status_code == 200
        assert fetched.json()["workflow"]["status"] == "completed"
        assert len(fetched.json()["steps"]) == 2


def test_local_agent_executes_approved_step_with_role_prompt_and_dependencies(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    captured = {}

    class FakeOllama:
        def __init__(self, base_url: str, model: str) -> None:
            captured["base_url"] = base_url
            captured["model"] = model

        async def chat(self, message: str) -> str:
            captured["prompt"] = message
            return "A concise brief based on the collected evidence."

    monkeypatch.setattr(app_module, "OllamaProvider", FakeOllama)
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        denied = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/run", json={}
        )
        assert denied.status_code == 409
        client.post(f"/api/v1/agents/workflows/{workflow_id}/approve",
                    json={"approved": True})
        first = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/complete",
            json={"result": "Survey results show strong demand."},
        )
        assert first.status_code == 200
        second = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/draft/run",
            json={"additional_context": "Keep the brief under 200 words."},
        )
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
    assert second.status_code == 200
    assert second.json()["agent"] == "writing"
    assert second.json()["result"].startswith("A concise brief")
    assert "ROLE: writing" in captured["prompt"]
    assert "Survey results show strong demand." in captured["prompt"]
    assert "under 200 words" in captured["prompt"]
    assert state.json()["workflow"]["status"] == "completed"
    assert state.json()["steps"][1]["status"] == "completed"


def test_local_agent_provider_failure_releases_step_for_retry(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")

    class BrokenOllama:
        def __init__(self, base_url: str, model: str) -> None:
            pass

        async def chat(self, message: str) -> str:
            raise RuntimeError("local model unavailable")

    monkeypatch.setattr(app_module, "OllamaProvider", BrokenOllama)
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        client.post(f"/api/v1/agents/workflows/{workflow_id}/approve",
                    json={"approved": True})
        failed = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/run", json={}
        )
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
    assert failed.status_code == 502
    assert state.json()["steps"][0]["status"] == "pending"
    assert state.json()["workflow"]["status"] == "approved"


def test_bridge_client_registration_list_heartbeat_and_revoke(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", "admin-secret-" + "z" * 40)
    monkeypatch.setattr(app_module.settings, "host", "127.0.0.1")
    admin = {"Authorization": "Bearer " + app_module.settings.bridge_token}
    with TestClient(app) as client:
        denied = client.post("/api/v1/integrations/bridge/clients", json={"name": "Desktop"})
        assert denied.status_code == 401
        registered = client.post(
            "/api/v1/integrations/bridge/clients", json={"name": "VYRON Desktop"},
            headers=admin,
        )
        assert registered.status_code == 201
        credentials = registered.json()
        assert credentials["token_delivery"] == "shown_once"
        client_id = credentials["client_id"]
        client_auth = {
            "Authorization": "Bearer " + credentials["client_token"],
        }
        heartbeat = client.get(
            f"/api/v1/integrations/bridge/clients/{client_id}/heartbeat",
            headers=client_auth,
        )
        listing = client.get("/api/v1/integrations/bridge/clients", headers=admin)
        revoked = client.delete(
            f"/api/v1/integrations/bridge/clients/{client_id}", headers=admin,
        )
        after_revoke = client.get(
            f"/api/v1/integrations/bridge/clients/{client_id}/heartbeat",
            headers=client_auth,
        )
    assert heartbeat.status_code == 200
    assert heartbeat.json()["status"] == "connected"
    assert listing.status_code == 200
    assert listing.json()["clients"][0]["last_seen_at"] is not None
    assert "token_hash" not in listing.text
    assert revoked.status_code == 200
    assert after_revoke.status_code == 401


def test_bridge_client_secret_is_not_stored_in_plaintext(tmp_path: Path, monkeypatch) -> None:
    import hashlib
    import sqlite3

    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", "admin-secret-" + "q" * 40)
    monkeypatch.setattr(app_module.settings, "host", "127.0.0.1")
    with TestClient(app) as client:
        response = client.post(
            "/api/v1/integrations/bridge/clients", json={"name": "Local Agent"},
            headers={"Authorization": "Bearer " + app_module.settings.bridge_token},
        )
    secret = response.json()["client_token"]
    with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
        stored = connection.execute(
            "SELECT token_hash FROM integration_clients WHERE client_id=?",
            (response.json()["client_id"],),
        ).fetchone()[0]
    assert stored == hashlib.sha256(secret.encode("utf-8")).hexdigest()
    assert stored != secret


def test_bridge_client_registration_validates_name(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", "admin-secret-" + "r" * 40)
    monkeypatch.setattr(app_module.settings, "host", "127.0.0.1")
    with TestClient(app) as client:
        response = client.post(
            "/api/v1/integrations/bridge/clients", json={"name": "../admin"},
            headers={"Authorization": "Bearer " + app_module.settings.bridge_token},
        )
    assert response.status_code == 422


def test_workflow_event_api_records_supervised_lifecycle(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        initial = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")
        approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": True}
        )
        completed = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/complete",
            json={"result": "Evidence collected."},
        )
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")
        missing = client.get("/api/v1/agents/workflows/not-a-workflow/events")

    assert initial.status_code == 200
    assert [event["event_type"] for event in initial.json()["events"]] == ["created"]
    assert approved.status_code == 200
    assert completed.status_code == 200
    assert events.status_code == 200
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "approved", "step_completed"
    ]
    assert events.json()["events"][-1]["step_id"] == "research"
    assert missing.status_code == 404


def test_workflow_event_api_records_local_agent_failure_and_retry_state(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")

    class BrokenOllama:
        def __init__(self, base_url: str, model: str) -> None:
            pass

        async def chat(self, message: str) -> str:
            raise RuntimeError("local model unavailable")

    monkeypatch.setattr(app_module, "OllamaProvider", BrokenOllama)
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        client.post(f"/api/v1/agents/workflows/{workflow_id}/approve",
                    json={"approved": True})
        failed = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/run", json={}
        )
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")

    assert failed.status_code == 502
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "approved", "step_started", "step_failed"
    ]


def test_workflow_recovers_from_malformed_local_provider_response(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")

    class MalformedOllama:
        def __init__(self, base_url: str, model: str) -> None:
            pass

        async def chat(self, message: str) -> str:
            raise ValueError("invalid JSON returned by local provider")

    monkeypatch.setattr(app_module, "OllamaProvider", MalformedOllama)
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve",
            json={"approved": True},
        )
        failed = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/run",
            json={},
        )
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")

    assert approved.status_code == 200
    assert failed.status_code == 502
    assert state.json()["workflow"]["status"] == "approved"
    assert state.json()["steps"][0]["status"] == "pending"
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "approved", "step_started", "step_failed"
    ]


def test_tool_policy_rejects_malformed_metadata(monkeypatch) -> None:
    from vyron.tools import ToolExecutionError, get_tool_policy
    from vyron.tools.registry import TOOL_CATALOG

    original = TOOL_CATALOG["list_workspace_files"]["risk"]
    monkeypatch.setitem(TOOL_CATALOG["list_workspace_files"], "risk", [])
    try:
        try:
            get_tool_policy("list_workspace_files")
            raise AssertionError("Malformed policy metadata must be rejected")
        except ToolExecutionError as exc:
            assert "metadata is invalid" in str(exc)
    finally:
        TOOL_CATALOG["list_workspace_files"]["risk"] = original

def test_workflow_can_be_cancelled_and_cannot_resume(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]

        cancelled = client.post(f"/api/v1/agents/workflows/{workflow_id}/cancel")
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")
        approve_after_cancel = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": True}
        )
        cancel_again = client.post(f"/api/v1/agents/workflows/{workflow_id}/cancel")
        run_after_cancel = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/run", json={}
        )

    assert cancelled.status_code == 200
    assert cancelled.json()["status"] == "cancelled"
    assert state.json()["workflow"]["status"] == "cancelled"
    assert [step["status"] for step in state.json()["steps"]] == ["cancelled", "cancelled"]
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "cancelled"
    ]
    assert approve_after_cancel.status_code == 409
    assert cancel_again.status_code == 409
    assert run_after_cancel.status_code == 409



def test_cancelling_between_steps_preserves_completed_work_and_closes_pending_steps(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": True}
        )
        completed = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/research/complete",
            json={"result": "Evidence collected."},
        )
        cancelled = client.post(f"/api/v1/agents/workflows/{workflow_id}/cancel")
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")
        blocked = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/draft/run", json={}
        )

    assert approved.status_code == 200
    assert completed.status_code == 200
    assert cancelled.status_code == 200
    assert state.json()["workflow"]["status"] == "cancelled"
    assert [(step["step_id"], step["status"]) for step in state.json()["steps"]] == [
        ("research", "completed"),
        ("draft", "cancelled"),
    ]
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "approved", "step_completed", "cancelled"
    ]
    assert blocked.status_code == 409


def test_workflow_cancellation_is_rejected_while_a_step_is_running(
    tmp_path: Path, monkeypatch
) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    with TestClient(app) as client:
        created = client.post("/api/v1/agents/workflows", json=_sample_plan())
        workflow_id = created.json()["workflow_id"]
        approved = client.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve", json={"approved": True}
        )
        assert approved.status_code == 200

        with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
            connection.execute(
                "UPDATE workflows SET status='running' WHERE id=?", (workflow_id,)
            )
            connection.execute(
                "UPDATE workflow_steps SET status='running' "
                "WHERE workflow_id=? AND step_id='research'",
                (workflow_id,),
            )

        cancelled = client.post(f"/api/v1/agents/workflows/{workflow_id}/cancel")
        state = client.get(f"/api/v1/agents/workflows/{workflow_id}")
        events = client.get(f"/api/v1/agents/workflows/{workflow_id}/events")

    assert cancelled.status_code == 409
    assert [event["event_type"] for event in events.json()["events"]] == [
        "created", "approved"
    ]
    assert "step is running" in cancelled.json()["detail"].lower()
    assert state.json()["workflow"]["status"] == "running"
    assert state.json()["steps"][0]["status"] == "running"

