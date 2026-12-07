from __future__ import annotations

import re
from typing import Any

import httpx


class APIError(RuntimeError):
    """A readable error returned by the local VYRON API."""


class VYRONClient:
    def __init__(self, base_url: str = "http://127.0.0.1:8765") -> None:
        self.base_url = base_url.rstrip("/")
        self._client = httpx.Client(base_url=self.base_url, timeout=60.0)

    def close(self) -> None:
        self._client.close()

    def get(self, path: str, params: dict[str, Any] | None = None) -> dict[str, Any]:
        return self._request("GET", path, params=params)

    def post(self, path: str, payload: dict[str, Any]) -> dict[str, Any]:
        return self._request("POST", path, json=payload)

    def delete(self, path: str) -> dict[str, Any]:
        return self._request("DELETE", path)

    def bridge_status(self) -> dict[str, Any]:
        return self.get("/api/v1/integrations/bridge/status")

    def bridge_clients(self, admin_token: str) -> dict[str, Any]:
        return self._bridge_request("GET", "/api/v1/integrations/bridge/clients", admin_token)

    def register_bridge_client(self, admin_token: str, name: str) -> dict[str, Any]:
        return self._bridge_request(
            "POST", "/api/v1/integrations/bridge/clients", admin_token, json={"name": name}
        )

    def revoke_bridge_client(self, admin_token: str, client_id: str) -> dict[str, Any]:
        if not re.fullmatch(r"[A-Za-z0-9-]{1,64}", client_id):
            raise APIError("A valid integration client ID is required.")
        return self._bridge_request(
            "DELETE", f"/api/v1/integrations/bridge/clients/{client_id}", admin_token
        )

    def _bridge_request(
        self, method: str, path: str, admin_token: str, **kwargs: Any
    ) -> dict[str, Any]:
        token = admin_token.strip()
        if not token:
            raise APIError("Enter the bridge administrator token.")
        return self._request(
            method, path, headers={"Authorization": f"Bearer {token}"}, _secret=token, **kwargs
        )

    def _request(self, method: str, path: str, **kwargs: Any) -> dict[str, Any]:
        secret = kwargs.pop("_secret", "")
        try:
            response = self._client.request(method, path, **kwargs)
        except httpx.HTTPError as exc:
            raise APIError(f"Could not reach VYRON at {self.base_url}: {exc}") from exc
        try:
            data = response.json()
        except ValueError:
            data = {"detail": response.text or "The API returned an invalid response."}
        if response.is_error:
            detail = data.get("detail", f"HTTP {response.status_code}")
            message = str(detail)
            if secret:
                message = message.replace(secret, "[redacted]")
            raise APIError(message)
        if not isinstance(data, dict):
            raise APIError("The VYRON API returned an unexpected response format.")
        return data
