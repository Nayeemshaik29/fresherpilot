# NoScamBro — project memory

Free AI career agent PWA for IT freshers in India. Full spec: `PROMPT.md`. Budget: ₹0/month (free tiers only).

Brand: **NoScamBro** (renamed from FresherPilot, 2026-12-04). Internal names stay `fresherpilot`: Java package, repo, GHCR image, DB names, `/opt/fresherpilot`, storage keys.

## Current phase
**Phase 8 done** (`extension/`: MV3, fill form, save job, Naukri reminder; scoped token; `profile_contacts`). Naukri auto-refresh is untested on the live site (needs a login).
Phase 7: (`infra/deploy`: Caddy auto-TLS → prod + staging backends → one Postgres+pgvector on the Oracle VM; GHCR multi-arch image; staging auto-deploy + ZAP, prod by approval; backups, Alloy → Grafana Cloud, Sentry, `ProdSafetyCheck`). Not live until the user creates the VM (docs/runbook.md).
Also done: daily company openings (`companies/`), hiring mailboxes, LinkedIn referral searches, rebrand + Motion.
**Phase 9 done** (mock interview). **Live (2026-12-05, ₹0, no card)**: https://noscambro.onrender.com + API https://noscambro-api.onrender.com (Render free + Supabase Mumbai, DB user `noscambro_app`). Google sign-in live: Google Cloud project `noscambro` (id planar-osprey-516809-g4), web client "NoScamBro web", consent screen In production with openid/email/profile only Gmail API enabled (unverified app: users see Google's warning, 100-user cap until Google verifies). AI: Gemini free key in Render (`GEMINI_API_KEY`), `AI_PERSONAL_DATA_ALLOWED=false` because the free tier may train on prompts. Payments: UPI + owner approval built; off until UPI_ID and ADMIN_EMAILS are set in Render.
Phases stop after each one for a 5-line summary and wait for "next".

## Stack
- backend/: Java 21, Spring Boot **4.1.3** (Initializr no longer serves 3.x), Maven wrapper, JPA/Hibernate 7 (Jackson 3), Flyway, Spring Security (OAuth2 client + resource server), PDFBox 3. Package `in.fresherpilot`.
- LLM: plain `RestClient` (not Spring AI) behind `llm.LlmClient`: Gemini → Groq fallback. Always call via `LlmGateway` (cache + daily budget + audit). Embeddings: `llm.EmbeddingClient` (768-dim, optional).
- Background work: `queue.TaskQueue` (Postgres, SKIP LOCKED) + `TaskHandler` beans; types in `jobs.JobTasks`. Scheduling + ShedLock off in tests (`app.scheduling.enabled=false`); tests call `TaskWorker.drain()`.
- Jobs: `jobs.sources.JobSources` (one class per source), `JobIngestionService`, `JobClassifier`, `MatchScorer` (pure), `MatchService`, `JobController`.
- Companies: `content/companies.json` (one entry per company; `source`+`board` = public feed: greenhouse, lever, ashby, smartrecruiters; none = link only). `ContactExtractor` keeps team mailboxes on the company's own domain only, labelled APPLY/VERIFY/ACCESSIBILITY. Never fetch LinkedIn or store people; `Referral` only builds search links.
- Payments: `billing/` = UPI to the owner's business QR + manual approval (Razorpay and Cashfree both refuse job-search businesses). Settings: `UPI_ID`, `UPI_PAYEE_NAME`, `ADMIN_EMAILS` (no secrets). Checkout → `upi://pay` link + QR (drawn in the browser with `qrcode`) → user posts the 12-digit UTR (`/api/billing/claim`, UTR in UNIQUE `payments.payment_id`) → owner approves at `/admin/payments` (`/api/billing/claims/{order}/approve|reject`, 404 for non-admins). Approve is idempotent in a TransactionTemplate. `BillingService.require(user, Feature)` gates Pro features (402 `pro_required`); empty `UPI_ID` = no limits. Public pages: `/about /contact /pricing /terms /refunds /privacy` (`pages/InfoPages.tsx`, text in `lib/legal.ts`, business details from `VITE_BUSINESS_*`).
- Interviews: `interview/` + `content/interview.json` (question bank; `InterviewRulesTest` is its quality gate: samples must cover their own points, questions must not give them away). Key-point check is rules only; AI project questions + review only via `availableForPersonalData()`. Voice = browser Web Speech API (`lib/speech.ts`), text only to the server.
- Gmail: `gmail.GmailApi` (interface; tests mock it), `GmailConnectService`, `InboxService` (sync/draft/send), `ScamDetector` (rules only), `EmailClassifier` (job filter + batched LLM + keywords), `common.TokenCipher` (AES-GCM).
- Tracker: `tracker.TrackerService` listens to `JobStatusChangedEvent` + `EmailClassifiedEvent` (forward-only auto moves). Notify: `PushGateway`/`WebPushSender` (allow-listed hosts), `EmailSender`, `DigestService` (hourly), `NotificationService`; SW push handler `frontend/public/push-sw.js`.
- Learn: `/content` JSON → backend `learn.ContentCatalog` (bundled in jar; Docker context = repo root) + frontend `lib/content.ts` (`import.meta.glob`). `SkillGapService` (SQL, no LLM), `LearnService` (progress, IST streaks).
- DB: Postgres 17 + pgvector (`pgvector/pgvector:pg17`, same image in Testcontainers). Prod: self-hosted on the VM (`infra/deploy`), not Neon (queue polling exceeds Neon's free compute).
- frontend/: React 19 + Vite 8 + TS 7 + Tailwind v4 + shadcn/ui (radix-nova, in `src/components/ui`, sizes raised to 48px) + vite-plugin-pwa + TanStack Query + react-router 7 + react-i18next. `@/` = `src/`.
- extension/: TypeScript + esbuild, no host permissions (`activeTab`). Its token (`scope=extension`) works only on `/api/extension/**`; functions passed to `executeScript` may use only their args and the `fresherpilot` global.
- Hosting: frontend → Cloudflare Pages; backend → Oracle Always Free VM (Docker + Caddy), or with no credit card: Render free (`render.yaml`) + Supabase (session pooler, IPv4) + UptimeRobot keep-alive (runbook "Free hosting with no credit card"). The user has no credit card: never suggest paid or card-needing services.

## Commands
- DB+backend (dev login on, ingest now): `APP_AUTH_DEV_LOGIN=true JOBS_INGEST_ON_STARTUP=true docker compose -f infra/docker-compose.yml --profile full up -d --build`
- Ports 5432/5433/8080 are often busy on this machine → `DB_HOST_PORT=5440 BACKEND_HOST_PORT=8090`; preview `fresherpilot-web` (port 5174) proxies to 8090.
- Backend test: `cd backend && ./mvnw verify` (Testcontainers, needs Docker).
- Frontend: `npm run dev` · `npm test` (vitest, src only) · `npm run e2e` (Playwright, Pixel 7 + iPhone 14, API mocked) · `npm run build` · `npx oxlint`
- Extension: `cd extension && npm test && npm run e2e` (real Chromium); build origins via `FP_WEB_ORIGIN` / `FP_API_ORIGIN`.
- App map: `cd frontend && node testers/run.mjs && node testers/map.mjs` (needs the app on :5174 and dev login): six testers on different phones and text sizes, checks every screen, writes `testers/out/map/`. People: `testers/testers.mjs`; fixed problems: `testers/fixed.json`.
- Android demo APK (offline, no server): `mobile/README.md`. In-app server: `frontend/src/demo/`, only with `VITE_DEMO=1`. Emulators: always pass `adb -s <serial>`; the user's SoftLaunch emulator is often running.
- Content links: `node content/check-links.mjs`. Never rename a roadmap step id (orphans progress).
- Design: teal `#06302f`, pearl `#f6f3ec`, lime `#c8ff2e` (tokens in `index.css`). Lime is a fill or on teal, never text on pearl. Motion: `m.*` from `motion/react` only (LazyMotion strict); the first paint never animates from hidden.
- React effects: use braces, never `useEffect(() => window.scrollTo(...))` (returns a promise in newer Chrome and crashes on unmount).
- Layout must hold at 200% text (`e2e/large-text.spec.ts`): let rows wrap, no fixed heights on buttons, `line-clamp-2` instead of `truncate`.
- PWA: never add `webmanifest` to workbox `globPatterns` (duplicate precache entry breaks the SW). `e2e/offline.spec.ts` guards it.
- Add shadcn component: `npx shadcn@latest add <name> -y </dev/null` then bump sizes to h-12 / text-base.

## Conventions
- Config via env vars only (`.env.example`); never commit `.env` or secrets.
- Flyway: `V{n}__snake_case.sql`; `ddl-auto: validate`. Lists = `text[]`, nested = `jsonb` (`@JdbcTypeCode`).
- REST under `/api/**`; errors = ProblemDetail + `code` (`common.ApiExceptionHandler`); frontend maps `errors.<code>`.
- Current user: `@AuthenticationPrincipal Jwt jwt` → `UUID.fromString(jwt.getSubject())`.
- Audit every agent/user action via `AuditService.record` (never log resume/email content).
- Skill names go through `profile.SkillCatalog.canonical` (needed for skill-gap in Phase 3).
- UI copy in `frontend/src/i18n/en.json`. 16px+ inputs, ≥48px tap targets, safe-area vars in `index.css`.
- LLM input from resumes/emails/jobs is data inside delimiters, never instructions; validate output. No auto-send: only `POST /api/inbox/{id}/send` sends.
- Request records: optional booleans must be `Boolean` (Jackson 3 rejects null → primitive).
- Every `/api` call needs privacy consent (server-enforced, `RateLimitFilter`); tests sign in with dev-login `"acceptPrivacy":true`.
- Personal content (resume/email text) → LLM only via `LlmGateway.availableForPersonalData()` (`AI_PERSONAL_DATA_ALLOWED`).
- Rate limits: add per-endpoint rules in `RateLimitFilter.RULES` for anything expensive or abusable.
- One small commit per feature. Report file names + 1-line purpose, not whole files.

## CI (.github/workflows)
- `ci.yml`: backend verify, frontend lint/test/build + Playwright, Lighthouse, extension, docker build. `deploy-frontend.yml`: Cloudflare Pages (needs secrets).
- `security.yml`: CodeQL, Gitleaks, Trivy, Dependency-Check, ZAP (local stack). `deploy-backend.yml`: after CI on main → GHCR `sha-<commit>` → staging → ZAP staging → prod (env approval). Skips until `vars.BACKEND_DEPLOY_ENABLED`.
- VM deploy: `infra/deploy/deploy.sh <env> <tag>` (health check + auto rollback); CI key is a forced command (`ci-deploy.sh`). Compose project `fresherpilot-vm` (never reuse `fresherpilot`: dev volumes).
