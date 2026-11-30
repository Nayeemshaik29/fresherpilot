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

## In place (Phase 1)
- **Sign-in:** Google OAuth2/OIDC with only `openid email profile` (Gmail scopes are asked for separately in Phase 4). Unverified Google emails are refused. The login chain keeps a session only for the OAuth `state` round-trip and drops it after success.
- **API auth:** our own HS256 JWT (`JWT_SECRET`, ≥32 bytes, issuer checked, `JWT_TTL` default 7 days) sent as a bearer token. The token reaches the PWA in the URL **fragment** (never sent to servers or in Referer) and the callback page removes it from history. Bearer tokens instead of cookies because cross-site cookies are blocked by Safari ITP when the PWA and API are on different domains; no cookies means no CSRF surface. Trade-off: the token lives in `localStorage`, so XSS must be prevented (strict CSP, React escaping, no `dangerouslySetInnerHTML`).
- **Dev sign-in** (`/api/auth/dev-login`) is off unless `APP_AUTH_DEV_LOGIN=true`; returns 404 otherwise. Never enable it outside local/e2e.
- **Resume upload:** multipart limit 2 MB (Spring) + controller check; browser content-type must be PDF **and** `%PDF-` magic bytes within the first 1 KB; encrypted PDFs, >10 pages, and image-only PDFs are rejected; text capped at 20k chars. The PDF file is never stored, only the extracted text.
- **Consent:** first resume upload requires an explicit consent tick (`ai_consent_at` stored).
- **Prompt-injection guard:** resume text is sent as the user turn inside `<resume>…</resume>` (any delimiter inside the text is stripped), the system prompt says to treat it as data only, the model can only return JSON, and the output is validated + normalised (lengths, list sizes, http(s)-only URLs, canonical skill names) before saving. The LLM can't take any action.
- **LLM cost/abuse limits:** responses cached by content hash; per-user daily request and token budgets (`LLM_DAILY_*`); keyword fallback keeps onboarding working when quota is gone.
- **Validation:** Jakarta Validation on every request body; errors are RFC 9457 problem JSON without stack traces.
- **API headers:** `Content-Security-Policy: default-src 'none'; frame-ancestors 'none'`, X-Frame-Options DENY, nosniff, no-cache (Spring Security defaults).
- **Audit log:** `LOGIN`, `LLM_CALL` (purpose, provider, tokens), `RESUME_PARSED`, `PROFILE_CONFIRMED`. No resume content is logged.

## In place (Phase 2)
- **Legal sources only**: official APIs and public company job-board JSON; no scraping of Naukri/LinkedIn. Generic User-Agent (no user or project details sent). Remotive disabled because of its terms.
- **Third-party content**: job HTML is converted to plain text server-side (jsoup, `Safelist.none()`); the UI renders text only. Apply links must be http(s) and open with `rel="noopener noreferrer"`.
- **Prompt injection via job text**: job descriptions go to the LLM inside `<job id>` blocks with any `<job>`/`</job>` tags stripped, the prompt marks them as untrusted data, and output is accepted only for known job ids, stripped of `<`/`>` and capped at 300 chars.
- **Per-user data**: every jobs query filters by the JWT's user id; status updates only touch the caller's own `job_matches` rows. Save/hide are audited (`JOB_SAVED`, `JOB_HIDDEN`).

## In place (Phase 3)
- Learning links come only from curated, link-checked `/content` (never from an LLM), open in a new tab with `rel="noopener noreferrer"`.
- Roadmap/step ids from the client are validated against the content catalog (404 otherwise); all progress rows are scoped to the JWT user.
- Skill gaps are computed per user from their own `job_matches`; adding a skill goes through the same normalisation and audit (`SKILL_ADDED`) as profile edits.

## In place (Phase 4)
- **Gmail OAuth**: authorization-code flow with PKCE (S256), 32-byte random one-time `state` bound to the signed-in user (10-minute expiry, deleted on use), `prompt=consent` + `access_type=offline`. Only `gmail.readonly` and `gmail.compose` are requested; if the user unticks either, the grant is revoked and nothing is stored. `include_granted_scopes` keeps sign-in scopes separate from Gmail.
- **Token storage**: refresh token AES-256-GCM encrypted (`v1:` + random 12-byte IV + ciphertext/tag), key only in `TOKEN_ENCRYPTION_KEY`. Access tokens are never stored. Disconnect revokes at Google and hard-deletes the token, emails and seen ids. Revoked access (`invalid_grant`) auto-cleans.
- **Data minimisation**: only job-related mail (rule filter) is stored, body capped at 4,000 chars of plain text, deleted after 60 days. Non-job mail is never stored or sent to an LLM.
- **Prompt injection via email**: emails go to the LLM inside `<email id>` blocks (delimiters stripped from content), output limited to a fixed category enum for known ids; the LLM can't mark or unmark SCAM (rules only) and can't send anything.
- **Approve-to-send**: the only send path is `POST /api/inbox/{id}/send` with the user's own edited text after a second confirm tap in the UI. Replies to SCAM/HIGH risk are refused server-side; MEDIUM risk requires `acknowledgeRisk`. Reply goes to Reply-To only when it shares the sender's registrable domain. Header values are stripped of CR/LF and non-ASCII subjects are RFC 2047 encoded. Every send is audited (`EMAIL_SENT`, recipient domain only).
- **Scam help**: high/medium warnings link to the Government of India cybercrime portal (cybercrime.gov.in) and helpline 1930.

## In place (Phase 5)
- **Web Push SSRF guard**: push endpoints are browser-supplied URLs the server POSTs to, so only https endpoints on FCM, Mozilla autopush, Apple and WNS hosts (port 443, no userinfo) are accepted; redirects are not followed. Keys are length-checked (65-byte p256dh, 16-byte auth). Push payloads are end-to-end encrypted (RFC 8291) so push services can't read them.
- **Notification clicks** only navigate to same-origin paths.
- **Email digests** are opt-in (explicit checkbox, audited `DIGEST_EMAIL_OPT_IN`), carry RFC 8058 one-click unsubscribe headers, and the unsubscribe link is an HMAC-SHA256 signature (key derived from `JWT_SECRET`, compared in constant time). The VAPID `sub` is a project URL, never a user's address.
- **Tracker**: all queries scoped to the JWT user; apply URLs must be http(s); stage moves are audited (`TRACKER_*`) with a per-card timeline.

## Planned
- Phase 6: Bucket4j per-IP/per-user HTTP rate limits, Trivy (image + deps), OWASP Dependency-Check, OWASP ZAP baseline against staging, backend secure headers.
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
