from fastapi.testclient import TestClient

from vyron.api import app as app_module
from vyron.api.app import app


def test_bridge_is_disabled_by_default(monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "bridge_enabled", False)
    with TestClient(app) as client:
        status = client.get("/api/v1/integrations/bridge/status")
        handshake = client.get("/api/v1/integrations/bridge/handshake")
    assert status.status_code == 200
    assert status.json()["ready"] is False
    assert status.json()["remote_actions"] is False
    assert handshake.status_code == 404


def test_bridge_rejects_missing_or_weak_token(monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", "too-short")
    monkeypatch.setattr(app_module.settings, "host", "127.0.0.1")
    with TestClient(app) as client:
        response = client.get("/api/v1/integrations/bridge/handshake",
                              headers={"Authorization": "Bearer too-short"})
    assert response.status_code == 503


def test_bridge_requires_loopback_bind_host(monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", "x" * 40)
    monkeypatch.setattr(app_module.settings, "host", "0.0.0.0")
    with TestClient(app) as client:
        response = client.get("/api/v1/integrations/bridge/handshake",
                              headers={"Authorization": f"Bearer {'x' * 40}"})
    assert response.status_code == 503


def test_bridge_authenticates_and_exposes_only_read_only_capabilities(monkeypatch) -> None:
    token = "local-test-token-" + "a" * 40
    monkeypatch.setattr(app_module.settings, "bridge_enabled", True)
    monkeypatch.setattr(app_module.settings, "bridge_token", token)
    monkeypatch.setattr(app_module.settings, "host", "127.0.0.1")
    with TestClient(app) as client:
        denied = client.get("/api/v1/integrations/bridge/capabilities")
        handshake = client.get("/api/v1/integrations/bridge/handshake",
                               headers={"Authorization": f"Bearer {token}"})
        capabilities = client.get("/api/v1/integrations/bridge/capabilities",
                                  headers={"Authorization": f"Bearer {token}"})
    assert denied.status_code == 401
    assert handshake.status_code == 200
    assert handshake.json()["access"] == "read_only"
    assert handshake.json()["remote_actions"] is False
    assert capabilities.status_code == 200
    assert {item["id"] for item in capabilities.json()["capabilities"]} == {
        "health", "provider_status"
    }


def test_bridge_client_endpoints_are_hidden_when_disabled(monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "bridge_enabled", False)
    with TestClient(app) as client:
        response = client.get("/api/v1/integrations/bridge/clients")
    assert response.status_code == 404
