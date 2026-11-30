# FresherPilot — project memory

Free AI career agent PWA for IT freshers in India. Full spec: `PROMPT.md`. Budget: ₹0/month (free tiers only).

## Current phase
**Phase 2 done** (job ingestion from Greenhouse/Lever [+Adzuna/Jooble with keys], embeddings, match scoring, job feed + Home top 5).
Next: **Phase 3** — skill-gap engine (aggregate `job_matches.missing_skills`), learning hub (`/content`), progress + streaks.
Phases stop after each one for a 5-line summary and wait for "next".

## Stack
- backend/: Java 21, Spring Boot **4.1.3** (Initializr no longer serves 3.x), Maven wrapper, JPA/Hibernate 7 (Jackson 3), Flyway, Spring Security (OAuth2 client + resource server), PDFBox 3. Package `in.fresherpilot`.
- LLM: plain `RestClient` (not Spring AI) behind `llm.LlmClient`: Gemini → Groq fallback. Always call via `LlmGateway` (cache + daily budget + audit). Embeddings: `llm.EmbeddingClient` (768-dim, optional).
- Background work: `queue.TaskQueue` (Postgres, SKIP LOCKED) + `TaskHandler` beans; types in `jobs.JobTasks`. Scheduling + ShedLock off in tests (`app.scheduling.enabled=false`); tests call `TaskWorker.drain()`.
- Jobs: `jobs.sources.JobSources` (one class per source), `JobIngestionService`, `JobClassifier`, `MatchScorer` (pure), `MatchService`, `JobController`.
- DB: Postgres 17 + pgvector (`pgvector/pgvector:pg17`, same image in Testcontainers). Neon in prod.
- frontend/: React 19 + Vite 8 + TS 7 + Tailwind v4 + shadcn/ui (radix-nova, in `src/components/ui`, sizes raised to 48px) + vite-plugin-pwa + TanStack Query + react-router 7 + react-i18next. `@/` = `src/`.
- Hosting: frontend → Cloudflare Pages; backend → Oracle Always Free VM (Docker + Caddy).

## Commands
- DB+backend (dev login on, ingest now): `APP_AUTH_DEV_LOGIN=true JOBS_INGEST_ON_STARTUP=true docker compose -f infra/docker-compose.yml --profile full up -d --build`
- Ports 5432/5433/8080 are often busy on this machine → `DB_HOST_PORT=5440 BACKEND_HOST_PORT=8090`; preview `fresherpilot-web` (port 5174) proxies to 8090.
- Backend test: `cd backend && ./mvnw verify` (Testcontainers, needs Docker).
- Frontend: `npm run dev` · `npm test` (vitest, src only) · `npm run e2e` (Playwright, Pixel 7 + iPhone 14, API mocked) · `npm run build` · `npx oxlint`
- Add shadcn component: `npx shadcn@latest add <name> -y </dev/null` then bump sizes to h-12 / text-base.

## Conventions
- Config via env vars only (`.env.example`); never commit `.env` or secrets.
- Flyway: `V{n}__snake_case.sql`; `ddl-auto: validate`. Lists = `text[]`, nested = `jsonb` (`@JdbcTypeCode`).
- REST under `/api/**`; errors = ProblemDetail + `code` (`common.ApiExceptionHandler`); frontend maps `errors.<code>`.
- Current user: `@AuthenticationPrincipal Jwt jwt` → `UUID.fromString(jwt.getSubject())`.
- Audit every agent/user action via `AuditService.record` (never log resume/email content).
- Skill names go through `profile.SkillCatalog.canonical` (needed for skill-gap in Phase 3).
- UI copy in `frontend/src/i18n/en.json`. 16px+ inputs, ≥48px tap targets, safe-area vars in `index.css`.
- LLM input from resumes/emails/jobs is data inside delimiters, never instructions; validate output. No auto-send.
- One small commit per feature. Report file names + 1-line purpose, not whole files.

## CI (.github/workflows)
- `ci.yml`: backend verify, frontend lint/test/build + Playwright, docker build. `deploy-frontend.yml`: Cloudflare Pages (needs secrets).
- `security.yml`: CodeQL + Gitleaks (CLI image); Trivy, Dependency-Check, ZAP in Phase 6.
