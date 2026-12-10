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

    @staticmethod
    def _validate_workflow_id(workflow_id: str) -> str:
        value = workflow_id.strip()
        if not re.fullmatch(
            r"[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-"
            r"[0-9a-fA-F]{4}-[0-9a-fA-F]{12}",
            value,
        ):
            raise APIError("A valid workflow ID is required.")
        return value

    @staticmethod
    def _validate_workflow_step_id(step_id: str) -> str:
        value = step_id.strip()
        if not re.fullmatch(r"[a-z][a-z0-9_-]{0,39}", value):
            raise APIError("A valid workflow step ID is required.")
        return value

    def get_workflow(self, workflow_id: str) -> dict[str, Any]:
        workflow_id = self._validate_workflow_id(workflow_id)
        return self.get(f"/api/v1/agents/workflows/{workflow_id}")

    def get_workflow_events(
        self, workflow_id: str, limit: int = 100
    ) -> dict[str, Any]:
        workflow_id = self._validate_workflow_id(workflow_id)
        if type(limit) is not int or not 1 <= limit <= 500:
            raise APIError("Workflow event limit must be an integer between 1 and 500.")
        return self.get(
            f"/api/v1/agents/workflows/{workflow_id}/events",
            params={"limit": limit},
        )

    def approve_workflow(self, workflow_id: str) -> dict[str, Any]:
        workflow_id = self._validate_workflow_id(workflow_id)
        return self.post(
            f"/api/v1/agents/workflows/{workflow_id}/approve",
            {"approved": True},
        )

    def run_workflow_step(
        self, workflow_id: str, step_id: str, additional_context: str = ""
    ) -> dict[str, Any]:
        workflow_id = self._validate_workflow_id(workflow_id)
        step_id = self._validate_workflow_step_id(step_id)
        if not isinstance(additional_context, str) or len(additional_context) > 4000:
            raise APIError("Workflow additional context must be text of at most 4000 characters.")
        return self.post(
            f"/api/v1/agents/workflows/{workflow_id}/steps/{step_id}/run",
            {"additional_context": additional_context},
        )

    def cancel_workflow(self, workflow_id: str) -> dict[str, Any]:
        workflow_id = self._validate_workflow_id(workflow_id)
        return self.post(f"/api/v1/agents/workflows/{workflow_id}/cancel", {})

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
