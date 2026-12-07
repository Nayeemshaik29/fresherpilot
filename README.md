<p align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset=".github/assets/banner-dark.svg">
    <source media="(prefers-color-scheme: light)" srcset=".github/assets/banner-light.svg">
    <img src=".github/assets/banner-dark.svg" width="100%" alt="NoScamBro: a free career agent for IT freshers in India. Three recruiter messages are marked as scams.">
  </picture>
</p>

NoScamBro finds jobs a fresher can actually get, shows which skills are missing, and checks every recruiter email for scam signs before you reply. It is an installable web app (PWA) for Android and iOS, and it runs on free tiers only.

[![CI](https://github.com/Nayeemshaik29/fresherpilot/actions/workflows/ci.yml/badge.svg)](https://github.com/Nayeemshaik29/fresherpilot/actions/workflows/ci.yml)
[![Security](https://github.com/Nayeemshaik29/fresherpilot/actions/workflows/security.yml/badge.svg)](https://github.com/Nayeemshaik29/fresherpilot/actions/workflows/security.yml)
![Java](https://img.shields.io/badge/Java-21-06302F?logo=openjdk&logoColor=C8FF2E)
![Spring Boot](https://img.shields.io/badge/Spring_Boot-4.1.3-06302F?logo=springboot&logoColor=C8FF2E)
![React](https://img.shields.io/badge/React-19-06302F?logo=react&logoColor=C8FF2E)
![PostgreSQL](https://img.shields.io/badge/PostgreSQL-17_+_pgvector-06302F?logo=postgresql&logoColor=C8FF2E)

**Live:** [noscambro.onrender.com](https://noscambro.onrender.com) (the API sleeps on Render's free plan, so the first request can be slow)

## Why it exists

Fresher job hunting in India has three recurring problems:

- Fake recruiters who ask for a "registration fee", a "laptop deposit" or your Aadhaar and PAN.
- Job posts that say "fresher" but ask for three or more years of experience.
- No clear answer to "what should I learn next to get hired?"

NoScamBro answers each one: a rule-based scam check, a matcher that hides senior roles from freshers, and a skill-gap report built from your own matched jobs.

## What you can do

| Feature | What happens |
|---|---|
| Upload a resume | A PDF becomes an editable profile. If the AI quota runs out, a keyword extractor takes over. |
| See matched jobs | Jobs are collected daily from public sources, scored against your profile and ranked. |
| Find skill gaps | "75% of your matched jobs want Docker." Each gap links to a roadmap or a curated resource. |
| Learn from roadmaps | 11 roadmaps with progress and daily streaks. They work offline. |
| Check recruiter email | Connect Gmail (read and compose only). Job mail is sorted, scored for scam risk and answered with a draft you approve. |
| Track applications | Cards move forward when recruiter emails arrive. A scam email never moves a card. |
| Practise interviews | Seven questions from your own projects, skills and HR, answered by voice or text. |
| Browse companies | 80 listed companies. Those with a public job-board feed show current openings. |
| Fill forms faster | A Chrome extension fills application forms and saves jobs. It never submits for you. |

<table>
  <tr>
    <td align="center"><img src="docs/shot-jobs.jpg" width="260" alt="Job feed with match score, skills you have and skills to learn"/><br/><b>Job feed</b><br/><sub>Sample data</sub></td>
    <td align="center"><img src="docs/shot-scams.jpg" width="260" alt="Job scam guide with real-world scam message examples"/><br/><b>Scam guide</b><br/><sub>Six scams that target freshers</sub></td>
  </tr>
</table>

<sub>Captured from the production build on a Pixel 7 viewport, with the API mocked.</sub>

## How the scam check works

Only rules can label an email as a scam. The language model sorts mail into categories but cannot raise or clear a scam verdict, so an email cannot talk its way out of a warning. The rules in `ScamDetector` look for:

- Fees and deposits (registration, security, training, laptop) and payment-app requests (UPI, GPay, PhonePe, Paytm).
- A push to WhatsApp or Telegram, or a phone number in a recruiter message.
- Promises such as "no interview" or "guaranteed placement", and urgency such as "within 24 hours".
- Requests for Aadhaar, PAN, bank details, OTP or passwords.
- Short links, failed SPF, DKIM or DMARC checks, a Reply-To that does not match the sender, and sender domains younger than 180 days (RDAP lookup).

High and medium warnings link to cybercrime.gov.in and the 1930 helpline. Replies to high-risk mail are refused by the server.

## Architecture

```mermaid
flowchart LR
    PWA["React PWA<br/>service worker, offline roadmaps"] -->|HTTPS + JWT| API
    EXT["Chrome extension<br/>activeTab, scoped token"] -->|HTTPS + scoped JWT| API

    subgraph Backend["Spring Boot API (Docker image on GHCR)"]
        API["REST API<br/>JWT check, rate limits, consent gate"]
        JOBS["Scheduled jobs<br/>ShedLock, daily 05:30 IST"]
        Q["Task queue in Postgres<br/>FOR UPDATE SKIP LOCKED"]
        API --- Q
        JOBS --- Q
    end

    API --- DB[("PostgreSQL 17 + pgvector")]
    Q --- DB
    API -->|LlmGateway: cache, budget, audit| LLM["Gemini, Groq fallback"]
    JOBS -->|ingest| SRC["Greenhouse, Lever, Ashby,<br/>SmartRecruiters, Adzuna, Jooble"]
    API -->|OAuth, PKCE| GM["Gmail API"]
    API -->|digest| OUT["Web Push, Brevo or Resend"]
```

**Where it runs today:** the web app and API are on Render's free plan with a Supabase database (Mumbai), kept awake by a scheduled ping. A second path, an Oracle Cloud VM with Caddy and a self-hosted Postgres, is documented in [docs/runbook.md](docs/runbook.md) and is not live.

### Job pipeline

```mermaid
flowchart TD
    A["Sources"] --> B["India-eligible filter"]
    B --> C["HTML to text (jsoup)"]
    C --> D["Rule tags: skills, minimum years, fresher-friendly"]
    D --> E["Upsert by source + external id<br/>unchanged jobs keep their embedding"]
    E --> F["Embed jobs (768-dim, pgvector HNSW)"]
    F --> G["Score per user: skills, meaning, role, location, fresher fit"]
    G --> H["Top 200 matches stored per user"]
    H --> I["Skill gaps: SQL over matches minus your skills"]
```

Freshers never see roles asking for three or more years. Generic skills such as Git or DSA cannot create a match on their own.

## Tech stack

| Layer | Technology |
|---|---|
| Backend | Java 21, Spring Boot 4.1.3, Spring Security, Flyway, Bucket4j 8.23, ShedLock 7.12, PDFBox 3.0.8 |
| Data | PostgreSQL 17 with pgvector (HNSW, cosine) |
| AI | Gemini default, Groq fallback, plain `RestClient` behind `LlmClient` |
| Frontend | React 19, Vite 8, TypeScript 7, Tailwind 4, TanStack Query 5, React Router 7, vite-plugin-pwa 2, Montserrat |
| Extension | TypeScript, esbuild, Manifest V3 |
| Delivery | Docker, GitHub Actions, GHCR, Render, Supabase |
| Observability | Sentry (opt-in by DSN), Micrometer to Prometheus, UptimeRobot ping |

## Getting started

You need JDK 21, Node, and Docker.

```bash
cp .env.example .env
# Start the database and the backend, with dev sign-in so you don't need Google credentials
APP_AUTH_DEV_LOGIN=true JOBS_INGEST_ON_STARTUP=true \
  docker compose -f infra/docker-compose.yml --profile full up -d --build

# In another terminal
cd frontend && npm ci && npm run dev
```

Open <http://localhost:5173>. If ports 5432 or 8080 are busy, set `DB_HOST_PORT` and `BACKEND_HOST_PORT` before starting.

| Task | Command |
|---|---|
| Backend tests (needs Docker for Testcontainers) | `cd backend && ./mvnw verify` |
| Frontend unit tests | `cd frontend && npm test` |
| Frontend end-to-end (Pixel 7 and iPhone 14, API mocked) | `cd frontend && npm run e2e` |
| Extension tests | `cd extension && npm test` |
| Check roadmap links | `node content/check-links.mjs` |

Google sign-in, Gmail, push notifications and payments need extra setup. The steps are in [docs/runbook.md](docs/runbook.md).

## Project structure

```
backend/     Spring Boot API: auth, jobs, llm, gmail, tracker, interview, billing, privacy, queue, notify
frontend/    React PWA
extension/   Chrome extension (fill forms, save jobs, Naukri reminder)
content/     Roadmaps, skills, interview bank and company list as JSON
mobile/      Capacitor wrapper for an offline Android demo
infra/       Compose file, Dockerfiles, Oracle VM deploy scripts
docs/        architecture, api, security, runbook
.github/     CI, security, deploy and keep-alive workflows
```

## Security and privacy

- Sign-in uses Google. The API checks every JWT against the account, so deleted accounts and signed-out devices get a 401.
- Gmail uses OAuth with PKCE and only the read and compose scopes. Refresh tokens are encrypted with AES-256-GCM. Only job-related mail is stored, for 60 days.
- Rate limits apply per IP, per user and per endpoint. Push endpoints are limited to known hosts to block server-side request forgery.
- A privacy notice and an 18+ confirmation are required before any processing. Users can export their data or delete it for good.
- Personal data goes to an AI model only when `AI_PERSONAL_DATA_ALLOWED=true`. The live site keeps it off.
- CI runs Gitleaks, CodeQL and Trivy, and Mondays at 09:00 IST it runs again on a schedule.

Details: [docs/security.md](docs/security.md).

## Known limits

- The Gmail app is unverified, so users see Google's warning and the project is capped at 100 users until Google verifies it.
- Payments use UPI with manual owner approval (Razorpay and Cashfree both declined job-search businesses). They stay off until `UPI_ID` and `ADMIN_EMAILS` are set.
- The Naukri profile refresh in the extension is untested on the live site because it needs a login.

## Author

**Shaik Nayeem Basha**, Associate Software Engineer.
[GitHub](https://github.com/Nayeemshaik29) · [LinkedIn](https://www.linkedin.com/in/nayeem-shaik29/)
