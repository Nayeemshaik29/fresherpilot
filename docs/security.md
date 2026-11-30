# Security

## Principles
- No passwords for Gmail, Naukri or LinkedIn are ever stored. Google access is OAuth only.
- OAuth refresh tokens are encrypted at rest with AES-256-GCM; the key comes from `TOKEN_ENCRYPTION_KEY` (env), never the repo.
- Secrets only via env vars / GitHub Secrets. `.env.example` is committed, `.env` is git-ignored.
- Email and job text is untrusted **data**. It is never used as LLM instructions, and the LLM cannot trigger an action without the user tapping to confirm. Nothing auto-sends.
- Every agent action goes to an audit log (who, what, when).

## In place (Phase 0)
- Strict CORS on `/api/**` (`CORS_ALLOWED_ORIGINS`).
- Frontend security headers on Cloudflare Pages (`frontend/public/_headers`): CSP, HSTS, X-Frame-Options DENY, nosniff, Referrer-Policy, Permissions-Policy. `connect-src` is narrowed to the real API origin in Phase 7.
- Stack traces never returned in error responses; Actuator exposes only `health` and `info`.
- Postgres bound to 127.0.0.1 in local compose; backend container runs as a non-root user.
- CI: CodeQL (Java + TS) and Gitleaks on every push/PR; Dependabot for Maven, npm and Actions.

## Planned
- Phase 1: Spring Security OAuth2 login + JWT, upload limits (PDF only, ≤2 MB, content-type + `%PDF` magic-byte check), Jakarta Validation, Bucket4j per-user/per-IP rate limits.
- Phase 6: Trivy (image + deps), OWASP Dependency-Check, OWASP ZAP baseline against staging, backend secure headers.
- Phase 7: Caddy auto-TLS, HTTPS-only.

## Gmail OAuth verification path
Gmail read (`gmail.readonly`) is a **restricted** scope; drafts use `gmail.compose`.
1. **MVP:** keep the Google Cloud OAuth consent screen in **Testing** mode. Up to 100 test users, added by email. Refresh tokens for testing apps expire after 7 days, so users re-consent weekly.
2. **Public launch:** publish the app, verify the domain, publish a privacy policy that matches the Google API Services User Data Policy (Limited Use), record a demo video of each scope in use, and pass the restricted-scope **security assessment** (CASA) by a Google-approved assessor. The assessment can cost money, so it is a launch decision, not an MVP one.
3. Fallback if verification isn't affordable: let users forward recruiter emails to a parsing address instead of granting Gmail scopes.

## India DPDP Act (Phase 6)
Explicit consent screen before any processing, privacy policy page, "Download my data" (JSON export), and "Delete my account" (hard delete including encrypted tokens and embeddings).

## Reporting
Report vulnerabilities privately via GitHub Security Advisories on this repo.
