import httpx
import pytest

from vyron.desktop.client import APIError, VYRONClient


def make_client(handler) -> VYRONClient:
    client = VYRONClient()
    client._client.close()
    client._client = httpx.Client(
        base_url=client.base_url,
        transport=httpx.MockTransport(handler),
    )
    return client


def test_client_returns_json_from_local_api() -> None:
    client = make_client(lambda request: httpx.Response(200, json={"status": "ok"}))
    try:
        assert client.get("/health") == {"status": "ok"}
    finally:
        client.close()


def test_client_surfaces_api_detail_without_hiding_policy_error() -> None:
    client = make_client(
        lambda request: httpx.Response(403, json={"detail": "Cloud consent is required."})
    )
    try:
        with pytest.raises(APIError, match="Cloud consent is required"):
            client.post("/api/v1/chat", {"message": "hello"})
    finally:
        client.close()


def test_client_rejects_non_object_api_response() -> None:
    client = make_client(lambda request: httpx.Response(200, json=["unexpected"]))
    try:
        with pytest.raises(APIError, match="unexpected response format"):
            client.get("/health")
    finally:
        client.close()


def test_bridge_client_list_sends_admin_token_without_persisting_it() -> None:
    seen = {}

    def handler(request: httpx.Request) -> httpx.Response:
        seen["authorization"] = request.headers.get("Authorization")
        return httpx.Response(200, json={"clients": []})

    client = make_client(handler)
    try:
        assert client.bridge_clients("secret-admin-token") == {"clients": []}
        assert seen["authorization"] == "Bearer secret-admin-token"
    finally:
        client.close()


def test_bridge_registration_returns_one_time_secret_to_caller() -> None:
    def handler(request: httpx.Request) -> httpx.Response:
        assert request.method == "POST"
        assert request.headers["Authorization"] == "Bearer admin-token"
        assert request.read() == b'{"name":"VYRON Laptop"}'
        return httpx.Response(201, json={"client_token": "one-time-client-secret"})

    client = make_client(handler)
    try:
        result = client.register_bridge_client("admin-token", "VYRON Laptop")
        assert result["client_token"] == "one-time-client-secret"
    finally:
        client.close()


def test_bridge_revoke_uses_delete_and_admin_authorization() -> None:
    def handler(request: httpx.Request) -> httpx.Response:
        assert request.method == "DELETE"
        assert request.url.path.endswith("/clients/client-123")
        assert request.headers["Authorization"] == "Bearer admin-token"
        return httpx.Response(200, json={"client_id": "client-123", "status": "revoked"})

    client = make_client(handler)
    try:
        assert client.revoke_bridge_client("admin-token", "client-123")["status"] == "revoked"
    finally:
        client.close()


def test_bridge_admin_token_is_redacted_from_api_errors() -> None:
    client = make_client(
        lambda request: httpx.Response(
            401, json={"detail": "Rejected credential: secret-admin-token"}
        )
    )
    try:
        with pytest.raises(APIError, match=r"Rejected credential: \[redacted\]") as error:
            client.bridge_clients("secret-admin-token")
        assert "secret-admin-token" not in str(error.value)
    finally:
        client.close()


def test_bridge_operations_require_an_admin_token() -> None:
    client = make_client(lambda request: httpx.Response(200, json={"clients": []}))
    try:
        with pytest.raises(APIError, match="administrator token"):
            client.bridge_clients(" ")
    finally:
        client.close()

def test_workflow_client_methods_use_validated_ids_and_expected_routes() -> None:
    workflow_id = "12345678-1234-5678-1234-567812345678"
    seen = []

    def handler(request: httpx.Request) -> httpx.Response:
        seen.append(request)
        if request.method == "GET" and request.url.path.endswith("/events"):
            return httpx.Response(200, json={"events": []})
        return httpx.Response(200, json={"status": "ok"})

    client = make_client(handler)
    try:
        assert client.get_workflow(workflow_id)["status"] == "ok"
        assert client.get_workflow_events(workflow_id, limit=7)["events"] == []
        assert client.approve_workflow(workflow_id)["status"] == "ok"
        assert client.run_workflow_step(workflow_id, "draft", "Keep it concise.")["status"] == "ok"
        assert client.cancel_workflow(workflow_id)["status"] == "ok"
    finally:
        client.close()

    assert [request.method for request in seen] == ["GET", "GET", "POST", "POST", "POST"]
    assert seen[0].url.path == f"/api/v1/agents/workflows/{workflow_id}"
    assert seen[1].url.path == f"/api/v1/agents/workflows/{workflow_id}/events"
    assert seen[1].url.params["limit"] == "7"
    assert seen[2].read() == b'{"approved":true}'
    assert seen[3].url.path.endswith("/steps/draft/run")
    assert seen[3].read() == b'{"additional_context":"Keep it concise."}'
    assert seen[4].url.path.endswith(f"/{workflow_id}/cancel")
    assert seen[4].read() == b"{}"


def test_workflow_client_rejects_invalid_ids_and_event_limits_before_request() -> None:
    requested = []
    client = make_client(
        lambda request: requested.append(request) or httpx.Response(200, json={})
    )
    try:
        with pytest.raises(APIError, match="workflow ID"):
            client.get_workflow("../health")
        with pytest.raises(APIError, match="step ID"):
            client.run_workflow_step(
                "12345678-1234-5678-1234-567812345678", "../cancel"
            )
        with pytest.raises(APIError, match="event limit"):
            client.get_workflow_events(
                "12345678-1234-5678-1234-567812345678", limit=501
            )
        with pytest.raises(APIError, match="4000 characters"):
            client.run_workflow_step(
                "12345678-1234-5678-1234-567812345678", "draft", "x" * 4001
            )
    finally:
        client.close()
    assert requested == []

