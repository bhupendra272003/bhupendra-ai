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
