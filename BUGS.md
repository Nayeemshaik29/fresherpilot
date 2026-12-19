# NoScamBro QA report (2026-12-19)

Scope: live site https://noscambro.onrender.com (signed out), the live API (unauthenticated probes only), and a local copy (backend on port 8090, dev login) for everything that needs an account.
Only "verified" items were reproduced. "Unverified" items come from reading the code or could not be reproduced from here.

| ID | Severity | Where | Steps to reproduce | Expected vs actual | Proposed fix | Status |
|----|----------|-------|--------------------|--------------------|--------------|--------|
| B-01 | High | Deploy pipeline / live API | `curl https://noscambro-api.onrender.com/api/health` shows `sha-dc34216` (old Cashfree-era build). Workflow "Deploy backend" job `render` is skipped (`RENDER_DEPLOY_ENABLED` is not `true`). | Expected: the live API runs the latest main. Actual: no UPI payments, no `/admin` dashboard, no usage tracking on the live API while the live website is new. | Owner: set repo variable `RENDER_DEPLOY_ENABLED=true` and secret `RENDER_DEPLOY_HOOK_URL`, or Manual Deploy in Render. | Fixed 2026-12-19 (API redeployed; auto-deploy on: RENDER_DEPLOY_ENABLED + RENDER_DEPLOY_HOOK_URL, workflow render job verified) |
| B-02 | Medium | `ApiExceptionHandler` (backend). Endpoints `/api/applications/{id}`, `/api/jobs/{id}`, `/api/inbox/{id}`, `/api/interviews/{id}` | Signed in: `GET /api/jobs/abc`, `PATCH /api/applications/abc`, `GET /api/inbox/abc`, `GET /api/interviews/abc`, `PATCH /api/applications/99999999999999999999`. | Expected: 400 or 404 with a clear message. Actual: 500 "Something went wrong" (generic handler; logged as server error). | Handle `MethodArgumentTypeMismatchException` as 404/400 in `ApiExceptionHandler`. Add a test. | Fixed (commit "bad ids return 400"; test BadInputIntegrationTest) |
| B-03 | Medium | Text fields saved to Postgres: profile, application company/role/notes, contact city | Signed in: `PUT /api/profile` with `fullName` containing `\u0000`; `POST /api/applications` with company `a\u0000b`; `PUT /api/profile/contact` with city `Hyd\u0000`. | Expected: 400 validation message (or the NUL character stripped). Actual: 500 (Postgres rejects NUL in text). | Strip or reject `\u0000` in request strings (one Jackson deserializer or a filter). Add a test. | Fixed (commit "reject NUL characters"; test BadInputIntegrationTest) |
| B-04 | Medium | Frontend, whole app | No React error boundary found (`grep ErrorBoundary src` is empty). | Expected: a friendly "Something went wrong, reload" screen. Actual (by code): any uncaught render error leaves a blank white page. | Add one top-level error boundary with a reload button and a test. | Fixed (ErrorBoundary + test) |
| B-05 | Medium | `RateLimitFilter` / proxy config | Limits are keyed by `req.getRemoteAddr()`. `server.forward-headers-strategy: framework` does not rewrite the client IP, and no `server.tomcat.remoteip` is set. Behind Render's proxy every visitor may share one IP bucket (120/min, 240 when signed in), so busy times could return 429 to everyone. | Expected: per-visitor limits. Actual (by code): possibly one shared bucket. A 150-request burst on the live (old) API gave no 429, so it could not be confirmed. | Use `server.forward-headers-strategy: native` (Tomcat remote IP valve) or read the proxy header once, trusted only from the proxy. Touches security config: needs your OK. | Not a bug (2026-12-19): on Render the socket address is already the visitor's real IP (checked with a temporary header log). Optional client-ip-header setting added, off by default; test ClientIpTest |
| B-06 | Low | `POST /api/applications` | 8 parallel creates of the same company/role with no job id. | Expected: one card (or a duplicate warning). Actual: 8 identical cards. The UI disables the button while pending, so only scripts or two tabs hit it. | Optional: ignore an identical card created in the last few seconds. | Fixed (advisory lock + 10 s twin check; test DuplicateApplicationIntegrationTest) |
| B-07 | Low | Frontend performance | `npm run build`: `index-*.js` is 648 kB (209 kB gzip); Vite warns about chunks over 500 kB. | Expected: a smaller first load on a cheap phone. | Split rarely used libraries (QR, motion features) with dynamic import. | Verified |
| B-08 | Low | `/sitemap.xml` on the website | `curl -i https://noscambro.onrender.com/sitemap.xml` returns `200 text/html` (the app shell). | Expected: a real sitemap or 404. Actual: HTML served as a sitemap, which search engines may flag. | Add `public/sitemap.xml` or remove the route. | Fixed (public/sitemap.xml, robots.txt line, test) |
| B-09 | Low | Frontend dependencies | `npm audit --omit=dev`: 1 low (minimatch inside `@ts-morph/common`, via the shadcn tooling). | Not reachable at runtime as far as seen. | Update when shadcn updates it. Dependency change: needs your OK. | Fixed (minimatch 11.0.19; prod audit 0). 4 moderate remain in dev build tooling only (vite-plugin-pwa/workbox-build), npm's fix is a breaking downgrade |
| B-10 | Low | `frontend/src/lib/api.ts` | `request()` has no timeout. On a hung connection the loader spins until the browser gives up. A "waking up" hint exists (Layout.tsx) and slow starts do work. | Expected: after about 30 s show an error with Retry. | Add an `AbortController` timeout and map it to the existing network error. | Fixed (90 s timeout, "timeout" error; api.test.ts) |

## What I checked and found fine
- Security headers on site and API (CSP, HSTS, frame, nosniff), CORS (evil origin rejected, real origin allowed), unauthenticated routes (401), `/api/auth/dev-login` is off on the live API (404), oversized body (413), bad token (401), admin routes 404 for non-admin.
- Injection and XSS: SQL-injection strings in filters and ids returned normal 200/400/404; `<script>` and `<img onerror>` payloads are stored as text, and the frontend has no `dangerouslySetInnerHTML`/`innerHTML`/`eval`. No secrets found in tracked files.
- Validation: huge, empty and wrong-type inputs for profile, contact, applications, jobs feed, paste check, interviews, push subscriptions (internal addresses rejected) and payment claims all return 400/404/413/415 (apart from B-02 and B-03).
- Live site at 360 px, dark and light, 19 URLs: no console errors, no failed requests, no sideways scrolling, no WCAG A/AA violations found by axe. Signed-out visits to protected pages go to Sign in.
- Existing tests: backend `verify` passes, frontend 56 unit tests, 28 Playwright tests (27 pass, 1 skipped), extension 11 tests, build and lint clean (2 existing react-refresh warnings).

## Not tested (could not)
- Signed-in screens on the live site (I never enter your credentials). Google sign-in, Gmail connect and sync, real UPI payment, push notifications and the Chrome extension on real accounts.
- Real slow-network and real Render cold start timing.

## Fix summary (2026-12-19)
Fixed: B-01, B-02, B-03, B-04, B-06, B-08, B-09, B-10. B-05 turned out not to be a bug.
Not fixed: B-07 (bundle size: bigger refactor, no bug).
After the fixes: backend 102 tests pass, frontend 62 unit tests pass, Playwright 27 pass / 1 skipped, build and lint clean (1 existing warning).
Note: B-03's message for users is "Text can't contain control characters." (code `bad_text`).

## UX polish list (not done)
- Loading: first load after Render sleeps shows skeletons plus a "waking up" line after a delay; a progress hint ("about a minute") would calm people.
- Errors: show a Retry button on failed lists (jobs, inbox, tracker) instead of only a text message.
- Mobile: the owner dashboard is built for phones; on desktop it is a narrow column (same as the rest of the app).
- Empty states: a first-time signed-in user sees many "upload your resume" cards on Home; one primary card would be calmer.
- Bundle: split QR and motion code to cut the 648 kB first download (B-07).
