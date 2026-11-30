# API

Base path `/api`. JSON only. Auth (from Phase 1): `Authorization: Bearer <JWT>`.

## Public
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` | `{status, version, time}` for the PWA status chip and uptime monitors |
| GET | `/actuator/health/liveness` | Container liveness probe |
| GET | `/actuator/health/readiness` | Readiness (includes DB) |

Endpoints for each later phase are added here as they ship.
