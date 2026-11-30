# Runbook

## Local
| Task | Command |
|---|---|
| Start DB | `docker compose -f infra/docker-compose.yml up -d` |
| Start DB + backend in Docker | `docker compose -f infra/docker-compose.yml --profile full up -d --build` |
| Backend health | `curl localhost:8080/api/health` |
| Reset local DB | `docker compose -f infra/docker-compose.yml down -v` (deletes local data) |

## Frontend deploy (Cloudflare Pages)
`.github/workflows/deploy-frontend.yml` builds `frontend/` and deploys `dist/` with Wrangler on every push to `main` that touches `frontend/`.

One-time setup:
1. Cloudflare dashboard → Workers & Pages → Create → Pages → **Direct Upload**, project name `fresherpilot`.
2. Create an API token with **Account → Cloudflare Pages → Edit**.
3. GitHub repo → Settings → Secrets and variables → Actions:
   - Secrets: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`
   - Variables: `CLOUDFLARE_PAGES_ENABLED=true` (the deploy job is skipped until this is set), and `VITE_API_BASE_URL` (optional until Phase 7)
4. The site is served at `https://fresherpilot.pages.dev` (free subdomain).

SPA routing: `frontend/public/_redirects`. Headers/CSP: `frontend/public/_headers`.

## Backend deploy
Phase 7 (Oracle Always Free VM, Docker + Caddy, staging + prod, UptimeRobot, Grafana Cloud, Sentry).
