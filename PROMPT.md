# FresherPilot — build spec (summary)

The full original build prompt was supplied in the Claude Code session that created this repo. This is the
condensed spec the project follows; `CLAUDE.md` tracks the current phase.

## Product
Free AI career agent for IT freshers in India: teaches (roadmaps + free resources), finds and applies to jobs,
handles recruiter emails, and links them via a skill-gap engine ("60% of your matched jobs want Docker").

## Platforms
Mobile-first installable PWA (Android `beforeinstallprompt`; iOS 16.4+ Safari "Add to Home Screen" with an
in-app guide). iOS: apple-touch-icon 180, splash screens, `viewport-fit=cover` + safe-area insets, no
hover-only UI, 16px+ inputs. Web Push on iOS only after install and a user tap; email digest fallback.
Capacitor-ready. Desktop: same app + Chrome MV3 extension.

## Features
MVP: 1 Onboarding (Google sign-in, resume PDF → AI profile) · 2 Job feed (Adzuna, Jooble, Remotive,
Greenhouse/Lever JSON; pgvector + LLM reason; no Naukri/LinkedIn scraping) · 3 Skill-gap engine ·
4 Learning hub (`/content`, progress + streaks) · 5 Gmail assistant (OAuth, classify, draft; user taps Send) ·
6 Scam check. Later: 7 Chrome extension · 8 Application tracker · 9 Mock interview · 10 Daily digest.

## Stack
Java 21, Spring Boot, Spring Security (OAuth2 + JWT), Spring AI, JPA, Flyway, Bucket4j, ShedLock; Postgres-backed
job queue (Kafka later). Postgres + pgvector (Neon). Gemini Flash default, Groq fallback, behind `LlmClient`;
cached, batched, per-user daily cap. React + Vite + TS + Tailwind + shadcn/ui + vite-plugin-pwa + TanStack Query.
Cloudflare Pages, Oracle Always Free VM (Docker + Caddy), Brevo/Resend, UptimeRobot, Grafana Cloud, Sentry, GitHub Actions.

## Security (non-negotiable)
No stored portal passwords; minimal Gmail scopes in OAuth Testing mode (≤100 users); AES-256-GCM token
encryption; secrets via env; HTTPS + CSP/HSTS/XFO + strict CORS; validation + PDF ≤2 MB magic-byte check;
per-user/IP rate limits; prompt-injection guard; audit log; DPDP consent, privacy policy, export, hard delete;
CI gates: CodeQL, Gitleaks, Trivy, Dependency-Check, ZAP baseline, Dependabot.

## Testing
JUnit 5 + Mockito + Testcontainers (≥70% service coverage); Vitest + RTL; Playwright (signup, job feed, email
draft approve) on Pixel 7 + iPhone 14 profiles; Lighthouse CI ≥90 (PWA, a11y, perf, mobile).

## Phases (stop after each, 5-line summary, wait for "next")
0 Scaffold · 1 Login + resume parse + profile · 2 Job ingestion + matching + feed · 3 Skill gap + learning hub ·
4 Gmail · 5 Tracker + digest · 6 Security hardening + DPDP · 7 Deploy backend · 8 Extension · 9 Mock interview.

## UI
Bottom nav: Home, Jobs, Learn, Inbox, Profile. Home = top 5 jobs, emails to reply, today's task, skill-gap card.
Skeleton loaders, offline Learn cache, helpful empty states, simple English, i18n-ready (Telugu/Hindi).

## Done means
Installs on Android + iOS, <3 s on 4G, Lighthouse ≥90, correct notch/home-bar layout; a new user can sign in,
upload a resume, see jobs and skill gaps, follow a plan, approve an AI-drafted reply; CI security green; ₹0/month.
