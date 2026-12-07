import hashlib
import hmac
import re
import secrets
import sqlite3
import uuid

from fastapi import APIRouter, Header, HTTPException
from pydantic import BaseModel, Field

from vyron.config.settings import get_settings

router = APIRouter(prefix="/api/v1/integrations/bridge", tags=["integrations"])
settings = get_settings()

_ALLOWED_BIND_HOSTS = {"127.0.0.1", "localhost", "::1"}
_READ_ONLY_CAPABILITIES = [
    {"id": "health", "method": "GET", "path": "/health", "description": "Check VYRON API health."},
    {"id": "provider_status", "method": "GET", "path": "/api/v1/providers", "description": "Read configured provider availability."},
]


class ClientRegistration(BaseModel):
    name: str = Field(min_length=2, max_length=64, pattern=r"^[A-Za-z0-9][A-Za-z0-9 ._-]*$")


def _database() -> sqlite3.Connection:
    connection = sqlite3.connect(settings.data_dir / "vyron.db")
    connection.row_factory = sqlite3.Row
    return connection


def _bridge_ready() -> str:
    if not settings.bridge_enabled:
        raise HTTPException(status_code=404, detail="Integration bridge is disabled.")
    if settings.host.strip().lower() not in _ALLOWED_BIND_HOSTS:
        raise HTTPException(status_code=503, detail="Integration bridge requires a loopback-only API bind host.")
    token = settings.bridge_token or ""
    if len(token) < 32 or token.strip() != token:
        raise HTTPException(status_code=503, detail="Integration bridge token is not configured securely.")
    return token


def _require_bridge_token(authorization: str | None) -> str:
    token = _bridge_ready()
    expected = f"Bearer {token}"
    supplied = authorization or ""
    if not hmac.compare_digest(supplied, expected):
        raise HTTPException(status_code=401, detail="A valid bridge administrator token is required.")
    return token


def _require_client(client_id: str | None, authorization: str | None) -> sqlite3.Row:
    _bridge_ready()
    if not client_id or len(client_id) > 64:
        raise HTTPException(status_code=401, detail="A valid registered client identity is required.")
    supplied = authorization or ""
    if not supplied.startswith("Bearer "):
        raise HTTPException(status_code=401, detail="A client bearer token is required.")
    supplied_hash = hashlib.sha256(supplied[7:].encode("utf-8")).hexdigest()
    with _database() as connection:
        row = connection.execute(
            "SELECT client_id, name, token_hash, status FROM integration_clients WHERE client_id=?",
            (client_id,),
        ).fetchone()
    if row is None or row["status"] != "active" or not hmac.compare_digest(
        supplied_hash, row["token_hash"]
    ):
        raise HTTPException(status_code=401, detail="Client credentials are invalid or revoked.")
    return row


@router.get("/status")
async def bridge_status() -> dict[str, object]:
    enabled = settings.bridge_enabled
    bind_is_loopback = settings.host.strip().lower() in _ALLOWED_BIND_HOSTS
    token_configured = bool(settings.bridge_token and len(settings.bridge_token) >= 32
                            and settings.bridge_token.strip() == settings.bridge_token)
    return {
        "enabled": enabled,
        "ready": enabled and bind_is_loopback and token_configured,
        "loopback_only": True,
        "token_configured": token_configured,
        "remote_actions": False,
        "api_version": "1",
    }


@router.get("/handshake")
async def bridge_handshake(authorization: str | None = Header(default=None)) -> dict[str, object]:
    _require_bridge_token(authorization)
    return {
        "status": "authenticated",
        "service": "vyron-ai",
        "bridge_api_version": "1",
        "access": "read_only",
        "remote_actions": False,
    }


@router.get("/capabilities")
async def bridge_capabilities(authorization: str | None = Header(default=None)) -> dict[str, object]:
    _require_bridge_token(authorization)
    return {"access": "read_only", "capabilities": _READ_ONLY_CAPABILITIES}


@router.post("/clients", status_code=201)
async def register_client(
    request: ClientRegistration,
    authorization: str | None = Header(default=None),
) -> dict[str, object]:
    _require_bridge_token(authorization)
    client_id = str(uuid.uuid4())
    client_token = secrets.token_urlsafe(32)
    token_hash = hashlib.sha256(client_token.encode("utf-8")).hexdigest()
    with _database() as connection:
        connection.execute(
            "INSERT INTO integration_clients (client_id, name, token_hash, status) "
            "VALUES (?, ?, ?, 'active')",
            (client_id, request.name.strip(), token_hash),
        )
    return {
        "client_id": client_id,
        "name": request.name.strip(),
        "status": "active",
        "client_token": client_token,
        "token_delivery": "shown_once",
        "capabilities": [item["id"] for item in _READ_ONLY_CAPABILITIES],
    }


@router.get("/clients")
async def list_clients(
    authorization: str | None = Header(default=None),
) -> dict[str, object]:
    _require_bridge_token(authorization)
    with _database() as connection:
        rows = connection.execute(
            "SELECT client_id, name, status, created_at, last_seen_at "
            "FROM integration_clients ORDER BY created_at DESC"
        ).fetchall()
    return {"clients": [dict(row) for row in rows]}


@router.delete("/clients/{client_id}")
async def revoke_client(
    client_id: str,
    authorization: str | None = Header(default=None),
) -> dict[str, object]:
    _require_bridge_token(authorization)
    with _database() as connection:
        cursor = connection.execute(
            "UPDATE integration_clients SET status='revoked' "
            "WHERE client_id=? AND status='active'",
            (client_id,),
        )
    if cursor.rowcount == 0:
        raise HTTPException(status_code=404, detail="Active integration client not found.")
    return {"client_id": client_id, "status": "revoked"}


@router.get("/clients/{client_id}/heartbeat")
async def client_heartbeat(
    client_id: str,
    authorization: str | None = Header(default=None),
) -> dict[str, object]:
    client = _require_client(client_id, authorization)
    with _database() as connection:
        connection.execute(
            "UPDATE integration_clients SET last_seen_at=CURRENT_TIMESTAMP WHERE client_id=?",
            (client_id,),
        )
    return {
        "client_id": client["client_id"],
        "name": client["name"],
        "status": "connected",
        "access": "read_only",
    }


__all__ = ["router"]
