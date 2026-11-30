# Architecture

```
 Phone / desktop browser                         Free-tier services
┌───────────────────────┐   HTTPS + JWT   ┌──────────────────────────┐    ┌───────────────┐
│ React PWA             │ ──────────────▶ │ Spring Boot API          │ ─▶ │ Neon Postgres │
│ (Cloudflare Pages)    │                 │ (Oracle VM, Docker+Caddy)│    │ + pgvector    │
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
- **Embeddings in pgvector**: profile and job embeddings in the same DB, so matching is one SQL query.
- **PWA, not native**: no store fees. Code stays Capacitor-ready (no browser-only API without a fallback).
- **Content in Git** (`/content`): roadmaps are JSON, served statically, cached offline by the service worker.

## Phase status
| Phase | Scope | Status |
|---|---|---|
| 0 | Scaffold, health endpoint, PWA shell, compose, CI | Done |
| 1 | Google login, resume upload + AI parse, profile edit | Done |
| 2 | Job ingestion, embeddings, match scoring, job feed | Next |
| 3–9 | See `PROMPT.md` | Planned |
