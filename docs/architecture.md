# Architecture

```
 Phone / desktop browser                         Free-tier services
┌───────────────────────┐   HTTPS + JWT   ┌──────────────────────────┐    ┌───────────────┐
│ React PWA             │ ──────────────▶ │ Spring Boot API          │ ─▶ │ Postgres 17   │
│ (Cloudflare Pages)    │                 │ (Oracle VM, Docker+Caddy)│    │ + pgvector(VM)│
│ service worker cache  │                 │  scheduled jobs (ShedLock│    └───────────────┘
└───────────────────────┘                 │  + Postgres job queue)   │ ─▶ Gemini / Groq (LlmClient)
┌───────────────────────┐   HTTPS + JWT   │                          │ ─▶ Adzuna, Jooble, Remotive,
│ Chrome extension (MV3)│ ──────────────▶ │                          │    Greenhouse/Lever JSON
└───────────────────────┘                 └──────────────────────────┘ ─▶ Gmail API (OAuth), Brevo/Resend
```

## Key decisions
- **Monorepo**: backend, frontend, extension, content, infra, docs in one repo for one CI.
- **Spring Boot 4.1** (not 3.x): Initializr no longer offers 3.x and 3.5 open-source support ended in 2026.
- **No Kafka in MVP**: a Postgres-backed job queue behind a `JobQueue` interface (Phase 2) so Kafka can be swapped in later.
- **LLM behind `LlmClient`**: Gemini (`gemini-flash-lite-latest`) default, Groq fallback, plain `RestClient` instead of Spring AI (fewer moving parts across two providers). All calls go through `LlmGateway`: DB cache by content hash, per-user daily request/token budget, audit. Free tiers are tiny (Flash ~20 req/day reported), so every AI feature needs a non-AI fallback: resume parsing falls back to a keyword extractor.
- **Auth**: Google OIDC login on the backend → our own JWT handed to the PWA in the URL fragment → bearer tokens (no cross-site cookies, which Safari blocks).
- **Embeddings in pgvector**: `gemini-embedding-001` at 768 dims (normalised) for jobs and profiles, HNSW cosine index. Optional: without a key, matching is skill-based only.
- **Job pipeline** (daily 05:30 IST, ShedLock): sources → India-eligible filter → HTML→text (jsoup) → rule tags (skills via `SkillCatalog`, min years, fresher-friendly) → upsert by `(source, external_id)` with content hash (unchanged jobs keep their embedding) → `EMBED_JOBS` tasks (≤1000/run) → `MATCH_USER` per confirmed profile (3 min later). Jobs unseen for 30 days are deleted.
- **Matching**: `MatchScorer` weights skills, semantic similarity, target role, location and fresher-fit; freshers never see 3+ years / senior roles; generic skills (DSA, Git…) can't create a match alone. Top 200 per user stored in `job_matches` (`missing_skills` feeds Phase 3). One batched LLM call writes reasons for the top 5.
- **Company openings**: `content/companies.json` lists the companies. Those with a public job-board feed (Greenhouse, Lever, Ashby, SmartRecruiters: 50 of 80) are read in the daily ingest; the rest are link-only because they have no public feed and scraping their portals isn't allowed or reliable. "New" = first seen in the last 24 h, excluding a board's first import. A job is open if it was on the board at the last check.
- **Hiring contacts and referrals**: only shared mailboxes a company published in its own posts or careers page, on its own domain, shown with the sentence and source (most are for scam checks or accommodations, not resumes). Referral help opens LinkedIn people searches in the user's own account; the server never reads LinkedIn and stores no names.
- **Mock interview**: 7 questions (introduction, 2 on the user's own projects, 3 technical, 1 HR) planned by rules from the profile, so it works with no AI. Technical questions come from `content/interview.json`; feedback is which key points an answer mentions, and the UI says it can't judge correctness. If `AI_PERSONAL_DATA_ALLOWED=true`, one AI call writes the project questions and one writes the final notes. Questions are stored as asked. Speech to text happens in the browser; the user is told that most browsers send the sound to their maker.
- **Task queue**: `task_queue` table, `FOR UPDATE SKIP LOCKED`, exponential backoff, dedupe keys, stuck-task recovery. `TaskQueue` interface so Kafka can replace it.
- **PWA, not native**: no store fees. Code stays Capacitor-ready (no browser-only API without a fallback).
- **Content in Git** (`/content`): 11 roadmaps + per-skill resources as JSON, one source for both apps. The backend jar bundles it (Maven resource, so the Docker build context is the repo root); the PWA imports it via `import.meta.glob` as lazy chunks that the service worker precaches (offline). `content/check-links.mjs` checks every link in CI.
- **Skill-gap engine**: SQL over `job_matches ⨝ jobs.skills` minus the profile's skills → "75% of your matched jobs want Docker". Each gap links to a roadmap (via the roadmap's `skills`) or curated resources, else a YouTube beginner search. No LLM: free, instant, and no invented links. "I know this" adds the skill and re-runs matching.
- **Progress & streaks**: `learning_plans`, `learning_progress`, `learning_activity` (one row per IST day with a completed step). Today's task = next unfinished step of the most recently active roadmap.
- **Gmail assistant**: separate OAuth code flow (PKCE + one-time state) with only `gmail.readonly` + `gmail.compose`, offline refresh token encrypted with AES-256-GCM (`TokenCipher`). `GMAIL_SYNC` task (on connect, on demand, twice daily) lists the last 14 days (max 30, skips promotions/social), rule-filters job mail (personal mail is never stored or sent to an LLM), runs the rule-based `ScamDetector` (fees, messaging apps, free-mail HR, Reply-To mismatch, SPF/DKIM/DMARC fail, RDAP domain age < 180 days), then classifies in batches of 10 per LLM call with a keyword fallback. The LLM may never label SCAM; only rules can. Drafts: LLM or template; sending is a separate explicit endpoint, blocked for high risk, acknowledgement for medium, threaded MIME with header-injection-safe values. Stored mail is deleted after 60 days or on disconnect.
- **Application tracker**: `applications` + `application_events`. Saving a job (event) adds a Saved card; "Did you apply?" adds Applied; classified recruiter emails (`EmailClassifiedEvent`) move the matching card forward only (fuzzy company / sender-domain match), never from scam emails, and add Assessment/Interview/Offer cards for new companies. Users can move cards anywhere.
- **Daily digest**: hourly ShedLock'd job enqueues `SEND_DIGEST` for users whose chosen IST hour it is (once per day). Web Push is implemented with JDK crypto only (RFC 8291 aes128gcm + RFC 8292 VAPID ES256), verified against the `http_ece` reference decryptor; endpoints limited to FCM/Mozilla/Apple/WNS hosts (SSRF guard), 404/410 subscriptions pruned. Email (Brevo or Resend behind `EmailSender`) is opt-in with HMAC-signed one-click unsubscribe. The service worker imports `public/push-sw.js` for push/notificationclick (same-origin URLs only). iOS: push only inside the installed PWA after a tap; the UI says so.
- **Request pipeline (API chain)**: JWT validation (signature, issuer, expiry **and** `UserGate`: account still exists, token not revoked) → `RateLimitFilter` (body cap, per-IP/per-user/per-endpoint Bucket4j buckets, DPDP consent gate) → controllers. Buckets are in memory (single backend instance on the free VM); a second instance would need a shared store (bucket4j-postgresql).
- **Privacy**: `privacy.PrivacyService` handles consent (versioned notice, 18+), export (every table, secrets excluded) and hard delete (FK cascades; audit rows keep `user_id NULL`). `llm_cache` rows are owned per user and deleted with the account. Personal content reaches an LLM only when `AI_PERSONAL_DATA_ALLOWED=true`.
- **Deployment**: one Oracle Always Free VM (ARM A1) runs Caddy (auto-TLS, h3) → `backend-prod` + `backend-staging` → one Postgres 17 + pgvector with two databases and two least-privilege users. Postgres is self-hosted, not Neon: the always-on queue poller would use ~180 compute-hours/month vs Neon's free 100. CI builds the tested jar once, wraps it in a multi-arch image (amd64 + arm64) on GHCR, deploys staging automatically, runs ZAP against staging, then waits for a human approval for prod. The CI SSH key is a forced command (can only run `deploy.sh`), which health-checks and rolls back. Staging ingests jobs weekly to save free quotas.
- **Observability**: Sentry (backend errors, only with `SENTRY_DSN`, no PII, no request bodies), Micrometer → `/actuator/prometheus` on an internal port (8081, never routed by Caddy) → Grafana Alloy → Grafana Cloud with Docker logs (ECS JSON) to Loki. UptimeRobot pings `/api/health` on both hosts. `ProdSafetyCheck` refuses to start the prod profile with dev login, weak DB password, missing secrets, or non-HTTPS origins.
- **Chrome extension**: no host permissions; `activeTab` + `scripting` inject one bundled script into the tab the user clicked on. The PWA page `/extension/connect` mints a scoped token (`scope=extension`) and passes it by same-origin `postMessage` to a content script that runs only on that page. Contact details live in `profile_contacts`, separate from the AI-parsed profile, and never go to an LLM. Field matching is rules only (label first, then markup hints; other people's details excluded).
- **PWA service worker**: Workbox `generateSW` with the runtime inlined, so precache errors fail loudly. An e2e test goes offline and opens a roadmap.

## Phase status
| Phase | Scope | Status |
|---|---|---|
| 0 | Scaffold, health endpoint, PWA shell, compose, CI | Done |
| 1 | Google login, resume upload + AI parse, profile edit | Done |
| 2 | Job ingestion, embeddings, match scoring, job feed | Done |
| 3 | Skill-gap engine, learning hub, progress/streaks | Done |
| 4 | Gmail: classify, scam check, draft replies, approve-to-send | Done |
| 5 | Application tracker + daily digest (Web Push + email) | Done |
| 6 | Security hardening, full CI security gates, DPDP pages | Done |
| 7 | Deploy backend (Oracle VM, Docker + Caddy), staging + prod, monitoring | Done |
| 8 | Chrome extension: fill applications, save jobs, Naukri reminder | Done |
| 9 | Mock interview: own projects, skills, HR; voice or typing | Done |
