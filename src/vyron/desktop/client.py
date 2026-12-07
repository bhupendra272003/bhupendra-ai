from __future__ import annotations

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

    def _request(self, method: str, path: str, **kwargs: Any) -> dict[str, Any]:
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
            raise APIError(str(detail))
        if not isinstance(data, dict):
            raise APIError("The VYRON API returned an unexpected response format.")
        return data
