# FresherPilot

A free AI career agent for IT freshers in India: learning roadmaps, job matching from legal public
sources, a recruiter-email assistant with scam checks, and a skill-gap engine that links the two.

Installable PWA (Android + iOS), Spring Boot backend, Postgres + pgvector. Runs on free tiers only.

## Quick start

```bash
cp .env.example .env
docker compose -f infra/docker-compose.yml up -d
cd backend && ./mvnw spring-boot:run
cd frontend && npm install && npm run dev
```

Open http://localhost:5173. See [CLAUDE.md](CLAUDE.md) for commands and conventions and
[docs/](docs/) for architecture, API, security and runbook.

| Folder | What |
|---|---|
| `backend/` | Spring Boot API |
| `frontend/` | React PWA |
| `extension/` | Chrome extension: fill applications, save jobs, Naukri reminder |
| `content/` | Learning roadmaps (Phase 3) |
| `infra/` | docker-compose, Dockerfiles, Caddy (Phase 7) |
| `docs/` | Architecture, API, security, runbook |
