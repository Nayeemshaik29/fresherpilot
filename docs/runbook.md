# Runbook

## Local
| Task | Command |
|---|---|
| Start DB | `docker compose -f infra/docker-compose.yml up -d` |
| Start DB + backend in Docker | `docker compose -f infra/docker-compose.yml --profile full up -d --build` |
| Backend health | `curl localhost:8080/api/health` |
| Reset local DB | `docker compose -f infra/docker-compose.yml down -v` (deletes local data) |
| Backend with dev sign-in (no Google needed) | `APP_AUTH_DEV_LOGIN=true docker compose -f infra/docker-compose.yml --profile full up -d --build` |
| Frontend e2e (Pixel 7 + iPhone 14) | `cd frontend && npx playwright install chromium webkit && npm run e2e` |

## Google sign-in setup (one time)
1. https://console.cloud.google.com → create project `fresherpilot`.
2. **APIs & Services → OAuth consent screen**: External, app name NoScamBro, your support email. Scopes: `openid`, `email`, `profile`. Publishing status **Testing**; add up to 100 test users' Gmail addresses.
3. **Credentials → Create credentials → OAuth client ID → Web application.**
   - Authorised redirect URIs:
     - `http://localhost:5173/login/oauth2/code/google` (local: Vite proxies to the backend)
     - `https://<backend-domain>/login/oauth2/code/google` (Phase 7)
4. Put the client ID/secret in `.env` as `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` and set a real `JWT_SECRET` (`openssl rand -base64 32`). Restart the backend; `GET /api/auth/providers` should show `"google": true`.

## Gmail setup (one time, same Google Cloud project)
1. **APIs & Services → Library → Gmail API → Enable.**
2. OAuth consent screen → **Data access / Scopes** → add `.../auth/gmail.readonly` and `.../auth/gmail.compose`. Keep publishing status **Testing** and add each tester's Gmail address as a test user (max 100). These are restricted scopes: public launch needs Google verification + a security assessment (see `docs/security.md`).
3. On the existing OAuth client, add the redirect URI `http://localhost:5173/api/gmail/oauth/callback` (and the production one later); put it in `GMAIL_REDIRECT_URI`.
4. `TOKEN_ENCRYPTION_KEY=$(openssl rand -base64 32)` in `.env`. Losing or changing this key makes stored Gmail tokens unreadable (users just reconnect).
5. Restart; Inbox → **Connect Gmail**. `GET /api/gmail/status` shows `"available": true`.
- In Testing mode Google expires refresh tokens after 7 days; the sync then detects `invalid_grant`, deletes the token and the user reconnects.

## Daily digest setup
- **Push**: `npx web-push generate-vapid-keys` → `VAPID_PUBLIC_KEY` / `VAPID_PRIVATE_KEY`. Never rotate casually: existing browser subscriptions are tied to the public key (users would need to turn notifications on again).
- **Email**: create a free Brevo account (300 emails/day) → SMTP & API → API key → `EMAIL_API_KEY`; verify a sender address/domain → `EMAIL_FROM`. Or `EMAIL_PROVIDER=resend` with a Resend key (100/day).
- iPhone: push works only after "Add to Home Screen" and opening the app from there (iOS 16.4+).
- Check a user's digest content: `GET /api/notifications/digest/preview`. Force a send locally: set the user's `digest_hour` to the current IST hour and `last_digest_on` to NULL in `notification_settings`; the next hourly run picks it up.
- Crypto self-check (optional): `cd backend && ./mvnw test -Dtest=WebPushCryptoTest` writes `target/webpush-fixture.json`; decrypt it with the `http_ece` npm package to confirm interoperability.

## Job sources
| Source | Key | Default | Notes |
|---|---|---|---|
| Greenhouse public boards | none | on | Board tokens in `app.jobs.sources.greenhouse.boards` |
| Lever public postings | none | on | Company slugs in `app.jobs.sources.lever.companies` |
| Adzuna (India) | `ADZUNA_APP_ID`, `ADZUNA_APP_KEY` | off until set | Best fresher volume. Show "Jobs by Adzuna" (done via `sourceLabel`) |
| Jooble | `JOOBLE_API_KEY` | off until set | |
| Remotive | none | **off** | Terms forbid displaying jobs behind sign-up; our feed needs sign-in |

To add a company: check `https://boards-api.greenhouse.io/v1/boards/<token>/jobs` or `https://api.lever.co/v0/postings/<slug>?mode=json` returns India jobs, then append it to the list in `application.yml`.

Run ingestion now (local): `JOBS_INGEST_ON_STARTUP=true` and restart the backend. Watch: `docker logs fresherpilot-backend-1 | grep 'Job '`.
Queue health: `SELECT type, status, count(*) FROM task_queue GROUP BY 1,2;` (FAILED rows keep `last_error`).

## Security gates
| Gate | Where | Local run |
|---|---|---|
| Gitleaks | security.yml | `docker run --rm -v "$PWD:/repo" ghcr.io/gitleaks/gitleaks:v8.24.3 git /repo --redact` |
| Trivy deps | security.yml | `docker run --rm -v "$PWD:/src:ro" -v "$HOME/.m2:/root/.m2:ro" aquasec/trivy:0.76.1 fs --scanners vuln --severity HIGH,CRITICAL --ignore-unfixed --offline-scan /src` (mount ~/.m2: Maven Central rate-limits scanners) |
| Trivy image | security.yml | `docker build -f infra/backend.Dockerfile -t fp:scan . && docker run --rm -v /var/run/docker.sock:/var/run/docker.sock aquasec/trivy:0.76.1 image --severity HIGH,CRITICAL --ignore-unfixed fp:scan` |
| Dependency-Check | security.yml (needs `NVD_API_KEY` secret; free at nvd.nist.gov/developers/request-an-api-key) | `cd backend && ./mvnw -Pdependency-check -DskipTests -DnvdApiKey=... verify` |
| ZAP baseline | security.yml | Start the stack, `npx wrangler@4 pages dev frontend/dist --port 8788`, then `zap-baseline.py -t <url> -c rules.tsv -I` in `zaproxy/zap-stable:2.17.1` with a **fresh** temp work dir (Docker Desktop on macOS can serve a stale copy of a re-written mounted file). Rules + reasons: `.zap/rules.tsv` |
| npm audit | ci.yml | `cd frontend && npm audit --audit-level=high` |

False positives: Dependency-Check → `backend/dependency-check-suppressions.xml` (with `<notes>`); Gitleaks → `.gitleaksignore` (fingerprint + reason comment); ZAP → `.zap/rules.tsv` (reason in the third column).

## Privacy operations (DPDP)
- **Changing the privacy notice**: edit `frontend/src/lib/privacyNotice.ts`; for material changes bump the date in both `PRIVACY_VERSION` (frontend) and `UserGate.PRIVACY_VERSION` (backend). Every user then sees the consent screen again.
- **Grievance contact**: set `VITE_PRIVACY_CONTACT` in the Cloudflare Pages build env before public launch.
- **User asks for deletion by email**: they can do it in Profile → Your data. If they can't sign in, verify ownership of the email, then `DELETE FROM users WHERE email = ?` (cascades) and revoke any Gmail grant from the Google Cloud console.
- **Turning on AI for resumes/emails**: only after enabling billing on the Gemini project (paid-tier data terms) set `AI_PERSONAL_DATA_ALLOWED=true`, and update the privacy notice if providers change.

## Payments (Cashfree, NoScamBro Pro)
Pro = ₹79 for 30 days, paid once (Cashfree Payment Gateway, API 2023-08-01, JS SDK v3 modal). No subscription, no auto-debit. Free users get 3 answered mock interviews a month; Pro adds unlimited interviews and the Chrome extension. With no keys set, nothing is limited.
Razorpay rejected NoScamBro (2026-12-05: "job search services" are outside its supported categories), so payments use Cashfree.

Only two settings: `CASHFREE_APP_ID` and `CASHFREE_SECRET_KEY` (Cashfree → Developers → API keys). An app id starting `TEST` = sandbox. Each order sets its own `notify_url` (`https://<api>/api/billing/webhook`), so no webhook has to be configured in the dashboard, and Cashfree signs webhooks with the same secret key (base64 HMAC-SHA256 of timestamp + raw body).

Flow: `POST /api/billing/checkout {phone}` creates order `nsb_<24 hex>` → browser opens Cashfree's modal with `payment_session_id` → `POST /api/billing/confirm {orderId}` makes the server ask Cashfree (`GET /orders/{id}/payments`) for a SUCCESS payment of the exact amount → +30 days. The webhook only triggers the same check. Idempotent; amount/currency mismatches are stored as MISMATCH, never unlock Pro.

1. **Test first**: Cashfree sandbox keys in Render (or locally). Pay with Cashfree's test UPI/card, then check Profile → Your plan shows Pro.
2. **Go live**: complete Cashfree KYC (individual/sole proprietor: PAN + bank) and website review (`/about`, `/contact`, `/pricing`, `/terms`, `/privacy`, `/refunds` must show `VITE_BUSINESS_*`). Then put the production keys in Render. `ProdSafetyCheck` refuses production keys on staging.
3. Refunds: Cashfree dashboard → Transactions → the payment → Refund. Then shorten Pro by hand if needed: `UPDATE users SET pro_until = now() WHERE id = '<user id>';`
4. Payment rows stay after an account is deleted (user id set to NULL): Indian tax law needs the records.

## Adding a company
Add an entry to `content/companies.json` (`id`, `name`, email `domain`, `careersUrl`). If its careers page is hosted on Greenhouse, Lever, Ashby or SmartRecruiters, also set `source` and `board` (the name in the board URL). Then run `node content/check-links.mjs`. Hand-added `contacts` need a `purpose`, the company's own wording in `note`, and a `sourceUrl`.

## Learning content
- Edit or add `content/roadmaps/<id>.json` (`id`, `title`, `summary`, `level`, `estHours`, `skills` = canonical names from `SkillCatalog`, `steps[{id, title, description, resources[{title, url, type}]}]`). Free resources only.
- Extra links for skills without a roadmap: `content/skills.json`.
- Check links: `node content/check-links.mjs` (also a CI job). Validity rules: `ContentAndStreakTest` (backend) and `learn.test.tsx` (frontend).
- Changing a step `id` orphans users' progress for that step; add new ids instead of renaming.

## AI keys (optional)
- Gemini: https://aistudio.google.com → Get API key → `GEMINI_API_KEY`. Default model alias `gemini-flash-lite-latest` (bigger free daily quota than Flash). Check your project's limits on AI Studio's rate-limit page.
- Groq (fallback): https://console.groq.com → API keys → `GROQ_API_KEY`.
- With no keys, resume parsing uses the built-in keyword extractor (`parsedBy: "basic"`).

## Frontend deploy (Cloudflare Pages)
`.github/workflows/deploy-frontend.yml` builds `frontend/` and deploys `dist/` with Wrangler on every push to `main` that touches `frontend/`.

One-time setup:
1. Cloudflare dashboard → Workers & Pages → Create → Pages → **Direct Upload**, project name `noscambro`.
2. Create an API token with **Account → Cloudflare Pages → Edit**.
3. GitHub repo → Settings → Secrets and variables → Actions:
   - Secrets: `CLOUDFLARE_API_TOKEN`, `CLOUDFLARE_ACCOUNT_ID`
   - Variables: `CLOUDFLARE_PAGES_ENABLED=true` (the deploy job is skipped until this is set), and `VITE_API_BASE_URL` (optional until Phase 7)
4. The site is served at `https://noscambro.pages.dev` (free subdomain).

SPA routing: `frontend/public/_redirects`. Headers/CSP: `frontend/public/_headers`.

## Free hosting with no credit card (Render + Supabase + Cloudflare Pages)
Oracle asks for a Visa/Mastercard credit card. This setup needs none (sign in with GitHub everywhere). Cost ₹0.
Limits: Render free = 512 MB, 0.1 CPU, 750 hours/month (one service awake all month), sleeps after 15 min idle;
Supabase free = 500 MB, pauses after 7 days with no activity. A new version takes ~5–8 min to answer after a deploy.
No staging here (the hours cover one service only).

1. **Database (Supabase)**: supabase.com → New project, region **Mumbai (ap-south-1)**, choose a long database password
   (save it in your password manager). Project → **Connect** → **Session pooler** (IPv4; the direct host is IPv6-only, which Render can't reach).
   Turn it into: `DB_URL=jdbc:postgresql://aws-0-ap-south-1.pooler.supabase.com:5432/postgres?sslmode=require`,
   `DB_USERNAME=postgres.<project-ref>`, `DB_PASSWORD=<that password>`. Flyway creates the tables and the `vector` extension on first start.
2. **Backend (Render)**: render.com → New → **Blueprint** → this repo (`render.yaml`). Type in the `sync:false` values
   (DB_* from step 1; leave Google and Cashfree empty for now). `JWT_SECRET` and `TOKEN_ENCRYPTION_KEY` are generated by Render.
   API URL = `https://noscambro-api.onrender.com` → check `/api/health`.
3. **Keep it awake**: `.github/workflows/keepalive.yml` pings `<API>/api/health` every 10 minutes (repo variable
   `PROD_API_URL`). This also keeps Supabase active. (UptimeRobot every 5 minutes works too.)
4. **Website**: the same Blueprint creates the static site `noscambro` → **https://noscambro.onrender.com** (headers and SPA
   rewrite in `render.yaml`; free static sites use no instance hours). Cloudflare Pages ("Frontend deploy" below) is optional.
   Live since 2026-12-05: API `https://noscambro-api.onrender.com`, database user `noscambro_app` (its own role, made with
   `infra/deploy/set-db-password.sh`; password in the owner's macOS Keychain item `noscambro-db`).
5. **CI deploys**: Render service → Settings → **Deploy Hook** → copy. GitHub → Settings → Environments → `production`:
   secret `RENDER_DEPLOY_HOOK_URL`; repo variables `RENDER_DEPLOY_ENABLED=true`, `PROD_API_URL=<API>`.
   Every green CI on `main` then deploys that exact image (`render` job in `deploy-backend.yml`).
6. **Google sign-in**: redirect URIs `<API>/login/oauth2/code/google` and `<API>/api/gmail/oauth/callback`; put
   `GOOGLE_CLIENT_ID`, `GOOGLE_CLIENT_SECRET`, `GMAIL_REDIRECT_URI` in Render → Environment. Branding needs homepage,
   privacy (`/privacy`) and terms (`/terms`) links plus both onrender.com hosts as authorised domains; then Audience →
   **Publish app** (basic scopes only = no Google review; anyone can sign in). Done 2026-12-05 (project `noscambro`).

The image ships a class-data-sharing archive (`infra/backend.runtime.Dockerfile`), which halves start-up on 0.1 CPU.

## Backend deploy (Oracle Always Free VM)
Stack (`infra/deploy/`): Caddy (auto-TLS) → `backend-prod` + `backend-staging` → Postgres 17 + pgvector (two databases, two users), optional Grafana Alloy. Pipeline (`.github/workflows/deploy-backend.yml`): CI green on `main` → jar → multi-arch image `ghcr.io/nayeemshaik29/fresherpilot-backend:sha-<commit>` (+ Trivy) → staging → smoke test → ZAP baseline on staging → **approval** → prod.

### First deploy (one time)
1. **VM**: Oracle Cloud → Compute → Create instance → Ubuntu 24.04, shape `VM.Standard.A1.Flex` 2 OCPU / 12 GB (Always Free; if "out of capacity", retry another availability domain or later). Upload your own SSH key. Mumbai/Hyderabad region for low latency.
2. **Network**: VCN → default security list → add ingress TCP 80, TCP 443, UDP 443 from 0.0.0.0/0.
3. **DNS**: two A records to the VM's public IP, e.g. free DuckDNS `api-noscambro.duckdns.org` and `staging-api-noscambro.duckdns.org` (or a domain on Cloudflare, DNS-only/grey cloud).
4. **CI deploy key**: `ssh-keygen -t ed25519 -N "" -f fp_deploy -C github-actions-deploy`.
5. **Bootstrap**: `ssh ubuntu@VM`, download `infra/deploy/bootstrap.sh`, read it, `sudo bash bootstrap.sh "$(cat fp_deploy.pub)"`. It installs Docker, opens 80/443 in iptables, adds swap, hardens SSH, enables fail2ban + unattended upgrades, creates the `deploy` user (CI key = forced command, can only run `deploy.sh`), `/opt/fresherpilot`, and the nightly backup timer.
6. **Secrets**: `sudo -u deploy /opt/fresherpilot/setup-env.sh <api-domain> <staging-api-domain> <website-domain> <email>` creates the three env files with separate random secrets for prod and staging. Google and other keys can be added later (then `docker compose up -d` again). **Copy `backup.key` to your password manager.**
7. **Google OAuth**: add `https://<api>/login/oauth2/code/google` and `https://<api>/api/gmail/oauth/callback` (and staging's) as redirect URIs.
8. **Start**: `cd /opt/fresherpilot && sudo -u deploy docker compose up -d` → `curl https://<api>/api/health`.
9. **GitHub** (Settings → Environments): create `staging` and `production`; on `production` add yourself as **required reviewer** and restrict to `main`. Repo secrets: `VM_HOST`, `VM_SSH_KEY` (private `fp_deploy`), `VM_KNOWN_HOSTS` (`ssh-keyscan -t ed25519 <VM>`). Variables: `BACKEND_DEPLOY_ENABLED=true`, `STAGING_API_URL`, `PROD_API_URL`, `STAGING_WEB_URL`, `VITE_API_BASE_URL` (prod API), `VITE_STAGING_API_BASE_URL`.
10. **GHCR**: the image is already public, so the VM needs no registry login.

### Routine
- Deploy: merge to `main`. Staging updates automatically; approve the `production` job in Actions when staging looks right.
- Manual deploy / **rollback**: Actions → Deploy backend → re-run an older run's `production` job, or on the VM `./deploy.sh prod sha-<older commit>`. `deploy.sh` rolls back automatically if `/api/health` isn't UP within 3 minutes.
- Logs: `docker compose logs -f backend-prod` (ECS JSON) or Grafana Cloud → Explore → Loki `{container="fresherpilot-vm-backend-prod-1"}`.
- Startup refuses unsafe prod config (`ProdSafetyCheck`): the log says exactly which setting is wrong.

### Backups and restore
- Nightly 02:30 IST: `pg_dump` both DBs → AES-256 encrypted with `backup.key` → `backups/` (7 days) → Oracle Object Storage if `rclone.conf` exists (Always Free 20 GB; create bucket `fresherpilot-backups` + Customer Secret Key, rclone S3 provider `Other`, endpoint `https://<namespace>.compat.objectstorage.<region>.oraclecloud.com`).
- Restore (test quarterly on staging): `openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass file:backup.key -in X.dump.enc | docker compose exec -T postgres pg_restore -U postgres -d fresherpilot_staging --clean --if-exists`.
- Whole VM lost or reclaimed: new VM → steps 1–8 → restore the latest dump from Object Storage → redeploy the last tag.

### Monitoring (all free tiers)
- **UptimeRobot**: HTTP(s) keyword monitors on `https://<api>/api/health` and staging, keyword `UP`, 5-min interval, email alerts. Also monitor `https://noscambro.pages.dev`.
- **Grafana Cloud**: create a stack (Mumbai region) → Connections → Prometheus/Loki details + an access-policy token with `metrics:write`, `logs:write` → fill `monitoring.env` → `docker compose --profile monitoring up -d`. Import dashboard "JVM (Micrometer)" (ID 4701); alert on `up == 0`, 5xx rate, and heap > 85 %.
- **Sentry**: create a Spring Boot project → `SENTRY_DSN` in `prod.env`/`staging.env` (environment tagged automatically; no PII, no request bodies, 4xx ignored).
- Oracle idle reclamation: Always Free VMs with < 20 % CPU/network/memory for 7 days may be reclaimed. Two JVMs + Postgres normally keep memory above that; if Oracle emails a warning, upgrade the account to Pay-As-You-Go (stays free within Always Free limits).

### Secret rotation
- `JWT_SECRET`: change, `docker compose up -d backend-prod` → everyone signs in again.
- `TOKEN_ENCRYPTION_KEY`: rotating makes stored Gmail tokens unreadable → users reconnect Gmail. Rotate only if leaked.
- DB passwords: `ALTER ROLE fp_prod PASSWORD '…'` in psql, update `.env` + `prod.env`, restart the backend.
- CI deploy key: new keypair, re-run `bootstrap.sh` with the new public key, update `VM_SSH_KEY`.

### Cost check (monthly)
Oracle billing must show ₹0 (only Always Free resources: ≤ 4 OCPU / 24 GB A1, ≤ 200 GB block storage, 20 GB object storage). Cloudflare Pages, GHCR (public), Grafana Cloud free, Sentry Developer, UptimeRobot free, DuckDNS: all ₹0.

### Test the production stack locally
Copy `infra/deploy` to a temp dir, add `local_certs` to the Caddyfile global block, use `api.localhost` / `staging-api.localhost`, fill env files with random secrets, `docker compose up -d`, then `DEPLOY_SKIP_PULL=1 ./deploy.sh staging <local tag>`.
