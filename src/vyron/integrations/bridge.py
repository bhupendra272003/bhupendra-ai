import hmac

from fastapi import APIRouter, Header, HTTPException

from vyron.config.settings import get_settings

router = APIRouter(prefix="/api/v1/integrations/bridge", tags=["integrations"])
settings = get_settings()

_ALLOWED_BIND_HOSTS = {"127.0.0.1", "localhost", "::1"}
_READ_ONLY_CAPABILITIES = [
    {"id": "health", "method": "GET", "path": "/health", "description": "Check VYRON API health."},
    {"id": "provider_status", "method": "GET", "path": "/api/v1/providers", "description": "Read configured provider availability."},
]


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
        raise HTTPException(status_code=401, detail="A valid bridge bearer token is required.")
    return token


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


__all__ = ["router"]
