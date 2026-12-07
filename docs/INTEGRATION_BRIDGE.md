# VYRON AI Integration Bridge

Milestone 12 adds an optional, authenticated integration bridge foundation inside the VYRON AI repository. It is not an OS control channel.

## Enable locally

Keep the API bound to loopback:

```dotenv
VYRON_HOST=127.0.0.1
VYRON_BRIDGE_ENABLED=true
VYRON_BRIDGE_TOKEN=replace-with-a-random-secret-at-least-32-characters
```

Generate a suitable token locally (PowerShell):

```powershell
$bytes = New-Object byte[] 32
[System.Security.Cryptography.RandomNumberGenerator]::Fill($bytes)
$token = [Convert]::ToBase64String($bytes)
```

Copy the generated value into your local `.env`. Never commit it, paste it into issues, or include it in logs. Restart VYRON after changing configuration. The bridge is disabled by default and refuses requests when the configured API bind host is not `127.0.0.1`, `localhost`, or `::1`. Do not expose this service through a LAN, reverse proxy, tunnel, or public internet.

## Endpoints

- `GET /api/v1/integrations/bridge/status` — non-secret readiness summary.
- `GET /api/v1/integrations/bridge/handshake` — verifies the bearer token and returns bridge/API identity.
- `GET /api/v1/integrations/bridge/capabilities` — returns a fixed allowlist of read-only health/provider metadata.

Authenticated requests use:

```http
Authorization: Bearer <your-local-token>
```

The token is compared using a constant-time comparison. The status endpoint never returns the token. A missing/short token is treated as a configuration error.

## Security boundary

This foundation has no endpoint for remote actions. It does not expose filesystem access, shell/process execution, workflow execution, screen capture, mouse/keyboard control, or arbitrary tool invocation. Existing VYRON tools continue to require their own explicit approval through their separate API. The bridge does not enable cloud access or cloud fallback.

The configured host check is a guardrail, not a substitute for OS firewall rules or secure machine access. Keep the service local to a trusted user session. Future integrations must add narrow capabilities individually, with explicit authorization, auditability, and tests before implementation.

## Disable

Set `VYRON_BRIDGE_ENABLED=false` (or remove the setting) and restart the API. The bridge is disabled by default.

## Client registration and connection monitoring (Milestone 13)

The bridge administrator token can manage local clients:

- `POST /api/v1/integrations/bridge/clients` with JSON `{"name":"VYRON Desktop"}` registers a client.
- The response contains a generated client bearer token **once**. Copy it to the client securely; it is never retrievable later.
- `GET /api/v1/integrations/bridge/clients` lists client IDs, names, status, creation time, and last heartbeat (never credentials or hashes).
- `DELETE /api/v1/integrations/bridge/clients/{client_id}` revokes an active client immediately.
- `GET /api/v1/integrations/bridge/clients/{client_id}/heartbeat` validates the client's own bearer token and updates its last-seen timestamp.

Administrator operations require the bridge master bearer token. Client heartbeats require the client ID plus its individual bearer token. Client secrets are generated with a cryptographically secure random generator; only SHA-256 hashes are stored. Revoked clients cannot heartbeat. Registration accepts a short display name only; clients receive the same fixed read-only capability catalog. No client endpoint accepts commands or arbitrary capability grants.

The connection manager is an API foundation: it records last-seen timestamps when clients heartbeat. It does not run a background scheduler or automatically reconnect clients; each client controls its own polling/retry behavior.
