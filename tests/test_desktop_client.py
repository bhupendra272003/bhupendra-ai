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
