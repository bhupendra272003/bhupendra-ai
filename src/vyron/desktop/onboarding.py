"""Safe first-run diagnostics and configuration for the local Ollama provider."""

from __future__ import annotations

import re
from pathlib import Path
from urllib.parse import urlsplit

import httpx

_MODEL_PATTERN = re.compile(r"^[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}$")
_ENV_KEYS = {
    "VYRON_OLLAMA_BASE_URL": "ollama_base_url",
    "VYRON_OLLAMA_MODEL": "model",
}


def validate_local_ollama_url(base_url: str) -> str:
    """Accept only plain-HTTP Ollama endpoints on the local machine."""
    value = base_url.strip().rstrip("/")
    parsed = urlsplit(value)
    if (
        parsed.scheme != "http"
        or parsed.hostname not in {"127.0.0.1", "localhost", "::1"}
        or parsed.username
        or parsed.password
        or parsed.query
        or parsed.fragment
        or parsed.path not in {"", "/"}
    ):
        raise ValueError("Use a local Ollama URL such as http://127.0.0.1:11434.")
    return value


def parse_ollama_models(payload: object) -> list[str]:
    """Extract validated model names from Ollama's /api/tags response."""
    if not isinstance(payload, dict) or not isinstance(payload.get("models"), list):
        raise TypeError("Ollama returned an unexpected model-list response.")
    names: list[str] = []
    for item in payload["models"]:
        if isinstance(item, dict):
            name = item.get("name")
            if isinstance(name, str) and _MODEL_PATTERN.fullmatch(name) and name not in names:
                names.append(name)
    return names


def inspect_ollama(base_url: str, timeout: float = 3.0) -> dict[str, object]:
    """Check the local Ollama version and installed model tags without downloading anything."""
    try:
        local_url = validate_local_ollama_url(base_url)
        with httpx.Client(timeout=timeout) as client:
            version_response = client.get(f"{local_url}/api/version")
            version_response.raise_for_status()
            version_data = version_response.json()
            if not isinstance(version_data, dict):
                raise TypeError("Ollama returned an unexpected version response.")
            tags_response = client.get(f"{local_url}/api/tags")
            tags_response.raise_for_status()
            models = parse_ollama_models(tags_response.json())
        return {"ok": True, "base_url": local_url, "version": str(version_data.get("version", "unknown")),
                "models": models, "error": ""}
    except (httpx.HTTPError, ValueError, TypeError) as exc:
        return {"ok": False, "base_url": base_url, "version": "", "models": [], "error": str(exc)}


def save_local_model_settings(env_path: Path, base_url: str, model: str) -> None:
    """Update only Ollama settings, preserving all other .env lines and secrets."""
    local_url = validate_local_ollama_url(base_url)
    model_name = model.strip()
    if not _MODEL_PATTERN.fullmatch(model_name):
        raise ValueError("Enter a valid Ollama model name, for example llama3.2:3b.")

    env_path.parent.mkdir(parents=True, exist_ok=True)
    original = env_path.read_text(encoding="utf-8") if env_path.exists() else ""
    replacements = {
        "VYRON_OLLAMA_BASE_URL": local_url,
        "VYRON_OLLAMA_MODEL": model_name,
    }
    seen: set[str] = set()
    output: list[str] = []
    for line in original.splitlines():
        match = re.match(r"^\s*(VYRON_OLLAMA_BASE_URL|VYRON_OLLAMA_MODEL)\s*=", line)
        if match:
            key = match.group(1)
            if key not in seen:
                output.append(f"{key}={replacements[key]}")
                seen.add(key)
        else:
            output.append(line)
    for key, value in replacements.items():
        if key not in seen:
            output.append(f"{key}={value}")
    env_path.write_text("\n".join(output).rstrip() + "\n", encoding="utf-8")
