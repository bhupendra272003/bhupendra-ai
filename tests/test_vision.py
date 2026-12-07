import base64
import sqlite3
from pathlib import Path

from fastapi.testclient import TestClient

from vyron.api import app as app_module
from vyron.api.app import app


def _png_payload() -> str:
    return base64.b64encode(bytes([137, 80, 78, 71, 13, 10, 26, 10]) + b"sample").decode("ascii")


def test_vision_uses_local_ollama_and_does_not_persist_image(tmp_path: Path, monkeypatch) -> None:
    monkeypatch.setattr(app_module.settings, "data_dir", tmp_path / "data")
    monkeypatch.setattr(app_module.settings, "ollama_vision_model", "llava:7b")
    captured = {}

    class FakeVisionProvider:
        def __init__(self, base_url: str, model: str) -> None:
            captured["model"] = model

        async def analyze_image(self, prompt: str, image_base64: str) -> str:
            captured["prompt"] = prompt
            captured["image"] = image_base64
            return "A sample image."

    monkeypatch.setattr(app_module, "OllamaProvider", FakeVisionProvider)
    with TestClient(app) as client:
        response = client.post("/api/v1/vision/analyze", json={
            "prompt": "Describe this image", "image_base64": _png_payload(), "mime_type": "image/png"
        })
    assert response.status_code == 200
    assert response.json()["analysis"] == "A sample image."
    assert response.json()["stored"] == "false"
    assert captured["model"] == "llava:7b"
    assert captured["prompt"] == "Describe this image"
    assert captured["image"] == _png_payload()
    with sqlite3.connect(tmp_path / "data" / "vyron.db") as connection:
        assert connection.execute("SELECT COUNT(*) FROM messages").fetchone()[0] == 0


def test_vision_rejects_invalid_base64_and_mime_mismatch() -> None:
    with TestClient(app) as client:
        invalid = client.post("/api/v1/vision/analyze", json={
            "image_base64": "not-base64!", "mime_type": "image/png"
        })
        mismatch = client.post("/api/v1/vision/analyze", json={
            "image_base64": base64.b64encode(b"not an image").decode("ascii"),
            "mime_type": "image/png"
        })
    assert invalid.status_code == 400
    assert mismatch.status_code == 400


def test_vision_rejects_unsupported_mime_type() -> None:
    with TestClient(app) as client:
        response = client.post("/api/v1/vision/analyze", json={
            "image_base64": _png_payload(), "mime_type": "image/gif"
        })
    assert response.status_code == 422
