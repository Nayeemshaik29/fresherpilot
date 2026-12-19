# QA progress (continue here)

Branch: `qa/bug-sweep` (local only, nothing pushed). Date: 2026-12-19.

## Done
- Steps 1-3 of the QA plan: understood the app, ran all existing checks, probed the live site and API, fuzzed the local API, wrote `BUGS.md`.
- Merged earlier this session: owner dashboard (#23), e2e heading fix (#24), no-refund policy (#25).

## Update 2026-12-19 (later)
Fixed B-02, B-03, B-04, B-06, B-08, B-10 on `qa/bug-sweep` (6 commits + the report). All suites green. Not pushed, no PR yet.

## Waiting on the owner
1. Push the branch and open a PR (and merge) when you say so.
2. Decisions needed: B-05 (security config), B-09 (dependency change), B-07 (bundle split, optional).
3. B-01: redeploy the API (Render Manual Deploy, or set `RENDER_DEPLOY_ENABLED` and `RENDER_DEPLOY_HOOK_URL`). After that, check `curl https://noscambro-api.onrender.com/api/health` shows `sha-68a9644...` or newer, set `UPI_ID` + `ADMIN_EMAILS` in Render, then pay 79 rupees from a second account and approve at /admin/payments.

## Next steps
- Fix in order: B-02, B-03, B-04, then Low items. Re-run: `cd backend && ./mvnw verify`, `cd frontend && npx tsc -b && npx oxlint && npx vitest run && CI=1 npx playwright test`.
- Local test recipe: Postgres is the `fresherpilot-postgres-1` container on port 5440; backend: `DB_URL=jdbc:postgresql://localhost:5440/fresherpilot PORT=8090 APP_AUTH_DEV_LOGIN=true ADMIN_EMAILS=<dev email> CORS_ALLOWED_ORIGINS=http://localhost:5174 ./mvnw spring-boot:run`; web: preview `fresherpilot-web` (port 5174).
- Scripts used: fuzz scripts and the live page scan are in the session scratchpad (`fuzz.py`, `fuzz2.py`, `live-scan.mjs`); not saved in the repo.
