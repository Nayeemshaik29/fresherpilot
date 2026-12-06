# NoScamBro 🛡️

<p align="center"><img src="docs/banner.svg" width="100%" alt="NoScamBro banner"/></p>

> A free **AI career agent for IT freshers in India**: learning roadmaps, job matching from legal public sources, a recruiter-email assistant with scam checks, and a skill-gap engine that ties it all together.

![Java](https://img.shields.io/badge/Java-21+-orange?logo=openjdk)
![Spring Boot](https://img.shields.io/badge/Spring%20Boot-4.1-6DB33F?logo=springboot)
![React](https://img.shields.io/badge/React-PWA-61DAFB?logo=react&logoColor=black)
![PostgreSQL](https://img.shields.io/badge/Postgres%2017-pgvector-336791?logo=postgresql&logoColor=white)
![Docker](https://img.shields.io/badge/Docker-Compose-2496ED?logo=docker&logoColor=white)
![Chrome](https://img.shields.io/badge/Chrome%20Extension-MV3-4285F4?logo=googlechrome&logoColor=white)
![Cost](https://img.shields.io/badge/runs%20on-free%20tiers%20only-success)

Fresher job hunting in India is noisy and risky: fake recruiters, "registration fee" scams, and roles asking for 3+ years of experience. NoScamBro is an installable PWA (Android + iOS) that finds roles a fresher can actually get, tells you what skills you are missing, and checks every recruiter email for scam signals before you reply.

## ✨ Features

| | Feature | How it works |
|---|---|---|
| 📄 | **Resume to profile** | Upload a PDF, AI parses it into an editable profile; keyword-extractor fallback when AI quota runs out |
| 🎯 | **Job matching** | Daily ingest from public sources, embeddings in pgvector, weighted scoring (skills, semantics, role, location, fresher-fit). Senior roles never reach freshers |
| 🧭 | **Skill-gap engine** | "75% of your matched jobs want Docker" computed in SQL, each gap linked to a roadmap or curated resource. No LLM, so no invented links |
| 📚 | **Learning hub** | 11 roadmaps stored in Git, offline-capable, progress and daily streaks |
| ✉️ | **Recruiter-email assistant** | Gmail OAuth (read + compose only), rule-based scam detector, AI-classified job mail, draft replies, approve-to-send |
| 🗂️ | **Application tracker** | Cards move automatically when recruiter emails arrive; scam emails never move a card |
| 🎤 | **Mock interview** | 7 questions from your own projects, skills and HR, voice or typing |
| 🔔 | **Daily digest** | Web Push and opt-in email |
| 🧩 | **Chrome extension** | Fill applications, save jobs, Naukri reminder, with no broad host permissions |
| 🔒 | **Privacy first** | Consent, data export and hard delete, personal data never reaches an LLM unless explicitly enabled |

## 📱 Screenshots

<table>
  <tr>
    <td align="center"><img src="docs/shot-jobs.jpg" width="260" alt="Job feed with match score, skills you have and skills to learn"/><br/><b>🎯 Job feed</b><br/><sub>Match score, skills you have, skills to learn<br/>(sample data)</sub></td>
    <td align="center"><img src="docs/shot-scams.jpg" width="260" alt="Job scam guide with real-world scam message examples"/><br/><b>🛡️ Scam guide</b><br/><sub>Six scams that target freshers in India</sub></td>
  </tr>
</table>

<sub>Captured from the production build on a Pixel 7 viewport, with the API mocked by the project's own e2e approach.</sub>

## 🏗️ Architecture

```mermaid
flowchart LR
    PWA["📱 React PWA<br/>service worker cache"] -->|HTTPS + JWT| API
    EXT["🧩 Chrome extension<br/>MV3, scoped token"] -->|HTTPS + JWT| API

    subgraph Backend["Spring Boot API (Docker + Caddy)"]
        API["REST API<br/>JWT + rate limit + DPDP consent"]
        JOBS["Scheduled jobs<br/>ShedLock"]
        Q["Postgres task queue<br/>SKIP LOCKED"]
        API --- Q
        JOBS --- Q
    end

    API --- DB[("PostgreSQL 17<br/>+ pgvector")]
    Q --- DB
    API -->|LlmClient| LLM["Gemini / Groq"]
    JOBS -->|ingest| SRC["Adzuna · Jooble · Remotive<br/>Greenhouse · Lever · Ashby"]
    API -->|OAuth| GM["Gmail API"]
    API -->|digest| MAIL["Brevo / Resend<br/>Web Push"]
```

**Design highlights:** a Postgres-backed task queue behind a `TaskQueue` interface (Kafka can replace it later), every AI call routed through one `LlmGateway` with caching and per-user budgets, and a rule that *only rules, never the LLM, may label an email as SCAM*. Full detail in [docs/architecture.md](docs/architecture.md).

## 🧰 Tech Stack

| Layer | Technology |
|---|---|
| Backend | Java, Spring Boot 4.1, Spring Security, Bucket4j, ShedLock, jsoup |
| Data | PostgreSQL 17, pgvector (HNSW cosine, 768-dim embeddings) |
| AI | Gemini (default), Groq (fallback) behind `LlmClient` |
| Frontend | React + Vite PWA, Workbox, i18n |
| Extension | Chrome Manifest V3 (`activeTab` + `scripting`) |
| Mobile | Capacitor-ready (`mobile/`) |
| Infra | Docker Compose, Caddy (auto TLS), GitHub Actions, GHCR multi-arch images |
| Observability | Sentry, Micrometer to Grafana Cloud, Loki, UptimeRobot |

## 🚀 Quick Start

```bash
cp .env.example .env
docker compose -f infra/docker-compose.yml up -d     # Postgres + pgvector
cd backend  && ./mvnw spring-boot:run                # API
cd frontend && npm install && npm run dev            # PWA
```

Open <http://localhost:5173>.

## 📁 Repository Layout

| Folder | What |
|---|---|
| `backend/` | Spring Boot API: auth, jobs, llm, gmail, tracker, interview, privacy, queue, notify |
| `frontend/` | React PWA |
| `extension/` | Chrome extension |
| `content/` | Learning roadmaps, skills catalogue, interview bank, company list (JSON in Git) |
| `mobile/` | Capacitor wrapper |
| `infra/` | Compose files, Dockerfiles, Caddy |
| `docs/` | [Architecture](docs/architecture.md) · [API](docs/api.md) · [Security](docs/security.md) · [Runbook](docs/runbook.md) |

## 🗺️ Phases

| Phase | Scope | Status |
|---|---|---|
| 0-1 | Scaffold, Google login, resume parse | ✅ |
| 2 | Job ingestion, embeddings, matching | ✅ |
| 3 | Skill-gap engine, learning hub | ✅ |
| 4 | Gmail classify, scam check, drafts | ✅ |
| 5 | Application tracker, daily digest | ✅ |
| 6-7 | Security hardening, staging + prod deploy | ✅ |
| 8 | Chrome extension | ✅ |
| 9 | Mock interview | ✅ |

## 🛡️ Security & Privacy

JWT with revocation checks, per-IP/per-user rate limits, AES-256-GCM encrypted Gmail refresh tokens, SSRF guards on push endpoints, ZAP scan in CI, human approval gate before production deploys, and DPDP-style consent, export and delete. See [docs/security.md](docs/security.md).

---

<p align="center">Built by <a href="https://github.com/Nayeemshaik29"><b>Shaik Nayeem Basha</b></a> · Java Backend Engineer · <a href="https://nayeem-shaik.vercel.app">Portfolio</a></p>
