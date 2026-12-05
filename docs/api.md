# API

Base path `/api`. JSON only. Authenticated endpoints need `Authorization: Bearer <JWT>`.
Errors are RFC 9457 problem JSON with a stable `code` the UI translates:
`{"status":400,"detail":"…","code":"not_pdf"}`.

## Public
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/health` | `{status, version, time}` for the PWA status chip and uptime monitors |
| GET | `/api/auth/providers` | `{google, devLogin}`: which sign-in buttons to show |
| POST | `/api/auth/dev-login` | `{email, name}` → `{token}`. **404 unless `APP_AUTH_DEV_LOGIN=true`** (local/e2e only) |
| GET | `/oauth2/authorization/google` | Starts Google sign-in (browser navigation, not fetch) |
| GET | `/login/oauth2/code/google` | Google redirect URI. On success redirects to `FRONTEND_URL/auth/callback#token=<JWT>` |
| GET | `/api/gmail/oauth/callback` | Google redirect for Gmail connect. Only a valid one-time `state` (from `/api/gmail/connect`, 10 min) is accepted; redirects to `FRONTEND_URL/inbox?gmail=connected\|denied\|missing_scopes\|expired\|error` |
| GET/POST | `/api/notifications/unsubscribe?u=&sig=` | HMAC-signed email-digest unsubscribe (GET redirects to `/profile?unsubscribed=1\|0`; POST = RFC 8058 one-click) |
| GET | `/actuator/health/liveness`, `/readiness` | Container probes |

## Authenticated
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/me` | `{id, email, name, avatarUrl, aiConsent, profileStatus: NONE\|DRAFT\|CONFIRMED, consentRequired, privacyVersion}` |
| POST | `/api/me/consent` | `{version, adult: true}` → 204. Until this is done every other `/api` call returns 403 `privacy_consent_required` |
| GET | `/api/me/export` | JSON download of all stored data (no tokens/keys). 5/hour |
| POST | `/api/me/sign-out-everywhere` | 204; every token issued before now stops working |
| DELETE | `/api/me` | `{confirm: "DELETE"}` → 204. Revokes Gmail at Google, hard-deletes everything |
| POST | `/api/profile/resume?consent=true` | multipart `file` (PDF ≤2 MB). Parses the resume → `ProfileView` with `status: DRAFT` |
| GET | `/api/profile` | `ProfileView` (404 `not_found` before first upload) |
| PUT | `/api/profile` | `ProfileData` (validated + normalised) → `ProfileView` with `status: CONFIRMED` |
| GET/PUT | `/api/profile/contact` | `{phone, currentCity, linkedinUrl, githubUrl, portfolioUrl}`, all optional, links https only. Used to fill applications |
| POST | `/api/me/extension-token` | `{token}`: 30-day token that works only on `/api/extension/**`. 10/hour |
| GET | `/api/jobs/feed?filter=all\|saved\|remote\|cities&page=0&size=20` | `{state: NO_PROFILE\|MATCHING\|READY, items: JobCard[], hasMore, matchedAt}` |
| GET | `/api/jobs/{id}` | `{job: JobCard, description}` (plain text, never HTML) |
| PUT | `/api/jobs/{id}/status` | `{status: NEW\|SAVED\|HIDDEN}` → `JobCard` |
| POST | `/api/jobs/refresh` | 202; queues a re-match (de-duplicated) |
| POST | `/api/profile/skills` | `{skill}` → `ProfileView`. Adds one skill ("I know this") and re-runs matching |
| GET | `/api/skills/gaps` | `{state: NO_MATCHES\|NOT_ENOUGH_DATA\|READY, matchedJobs, gaps: [{skill, jobs, percent, learn: {roadmapId, resources[]}}], strengths: [{skill, jobs, percent}]}` |
| GET | `/api/learn/progress` | `{streak: {current, longest, activeToday}, roadmaps: [{roadmapId, startedAt, completedSteps[], totalSteps, done}], today: {roadmapId, stepId} \| null}` |
| POST | `/api/learn/roadmaps/{roadmapId}/start` | → progress (404 for unknown roadmap) |
| GET | `/api/gmail/status` | `{available, connected, email, lastSyncAt, syncing}` |
| POST | `/api/gmail/connect` | `{url}` → open it (same tab) for Google consent (PKCE, gmail.readonly + gmail.compose) |
| DELETE | `/api/gmail` | Revoke Google access, delete token and all stored emails (204) |
| POST | `/api/inbox/sync` | 202; queues a sync (also runs 07:00 and 19:00 IST) |
| GET | `/api/inbox?filter=needs_reply\|all\|scams` | `EmailCard[]` |
| GET | `/api/inbox/{id}` | `{email: EmailCard, body, replyTo}` |
| POST | `/api/inbox/{id}/draft` | `{to, subject, body, draftedBy: ai\|template}`. Nothing is sent. 400 `scam_blocked` for likely scams |
| POST | `/api/inbox/{id}/send` | `{subject, body, acknowledgeRisk?}` → 204. The only send path; 400 `scam_blocked` / `risk_ack_required` |
| PUT | `/api/inbox/{id}/status` | `{status: NEW\|DONE}` |
| POST | `/api/inbox/check` | `{from?, replyTo?, subject?, body}` → `{scam: {risk, score, reasons[]}, category, summary}`. Paste-check, nothing stored |
| GET | `/api/applications` | Tracker cards `[{id, jobId, company, role, applyUrl, stage: SAVED\|APPLIED\|ASSESSMENT\|INTERVIEW\|OFFER\|REJECTED, source: MANUAL\|JOB\|EMAIL, notes, createdAt, stageChangedAt}]` |
| POST | `/api/applications` | `{jobId}` or `{company, role, applyUrl?}`, optional `stage` (default APPLIED) → 201 card |
| PATCH | `/api/applications/{id}` | `{stage?, notes?}` |
| DELETE | `/api/applications/{id}` | 204 |
| GET | `/api/applications/{id}/events` | Timeline `[{fromStage, toStage, cause: user\|email, emailId, emailSubject, createdAt}]` |
| GET | `/api/notifications/settings` | `{pushAvailable, vapidPublicKey, emailAvailable, digestPush, digestEmail, digestHour, devices}` |
| PUT | `/api/notifications/settings` | `{digestPush?, digestEmail?, digestHour? (0-23 IST)}` (400 `email_unavailable`) |
| POST | `/api/notifications/subscriptions` | Browser `PushSubscription.toJSON()`; only known push-service hosts (400 `bad_push_endpoint`) |
| DELETE | `/api/notifications/subscriptions` | `{endpoint}` |
| POST | `/api/notifications/test` | `{sent}`: test push to this user's devices |
| GET | `/api/notifications/digest/preview` | Today's digest content (what would be sent) |
| PUT | `/api/learn/roadmaps/{roadmapId}/steps/{stepId}` | `{done: true\|false}` → progress. Completing a step counts toward today's streak (IST) |

`JobCard = {id, title, company, location, remote, applyUrl, source, sourceLabel, salary, postedAt, fresherFriendly, score (0-100), matchedSkills[], missingSkills[], reason, status}`

`ProfileView = {profile: ProfileData, status, parsedBy: gemini|groq|basic|null, updatedAt}`

`ProfileData = {fullName, headline, experienceLevel: FRESHER|INTERN|EXPERIENCED, skills[], targetRoles[], preferredCities[], projects[{name, description, techStack[], url}], education[{degree, field, institution, startYear, endYear, score}], experience[{title, company, duration, summary}]}`

Limits: skills ≤60, roles/cities ≤10, projects ≤15, education ≤8, experience ≤10; URLs must be http(s).

`EmailCard = {id, fromName, fromEmail, subject, receivedAt, category: INTERVIEW|ASSESSMENT|OFFER|REJECTION|APPLICATION_UPDATE|RECRUITER_OUTREACH|SPAM|SCAM, company, role, summary, needsReply, deadline, scamRisk: NONE|LOW|MEDIUM|HIGH, scamReasons[], status: NEW|REPLIED|DONE}`

Learning content itself is static JSON in `/content`, bundled into the PWA (no API).

## Error codes
| Code | When |
|---|---|
| `consent_required` | first resume upload without `consent=true` |
| `not_pdf`, `file_too_large`, `empty_file`, `invalid_pdf`, `encrypted_pdf`, `too_many_pages`, `no_text` | resume file checks |
| `rate_limited` (429) | daily AI budget used (the upload still succeeds via keyword fallback) |
| `validation_failed` | bad request body |
| `bad_filter` | unknown job feed filter or page size > 50 |
| `profile_required` | adding a skill before the profile is saved |
| `bad_request` | body missing or not valid JSON |
| `scam_blocked`, `risk_ack_required`, `gmail_not_connected`, `gmail_unavailable`, `no_recipient` | inbox replies / Gmail |
| `privacy_consent_required` (403) | privacy notice not accepted (or a new version exists) |
| `privacy_version_mismatch`, `age_required`, `confirm_required` | consent / account deletion |
| `rate_limited` (429) | per-IP / per-user / per-endpoint limit hit; `Retry-After` header says when to retry |
| `payload_too_large` (413) | JSON body over 256 KB |
| `unauthorized` (401) | missing/expired/invalid token |

## Mock interviews
| Method | Path | Purpose |
|---|---|---|
| POST | `/api/interviews` | `{jobId?}` → 7 questions (that job's skills first). 400 `profile_needed` without a confirmed profile. 10/hour |
| GET | `/api/interviews`, `/api/interviews/{id}` | History (latest 30) and one interview. Key points and sample answers appear only after a question is answered |
| PUT | `/api/interviews/{id}/answers/{position}` | `{answer}` → the question with feedback. Repeatable until finished |
| POST | `/api/interviews/{id}/finish` | → `review`: key points mentioned, topics to revise, `ai` notes or null. 10/hour |
| DELETE | `/api/interviews/{id}` | 204 |

## Billing (NoScamBro Pro)
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/billing` | `{available, live, pro, proUntil, priceRupees, days, freeInterviewsPerMonth, interviewsThisMonth, payments[], pendingSince, rejectedAt, admin}` |
| POST | `/api/billing/checkout` | Opens (or reuses) a UPI order → `{orderId, upiId, payeeName, amount, upiLink}`. 20/hour |
| POST | `/api/billing/claim` | `{orderId, utr}` (12 digits) → plan with `pendingSince`. 409-style `utr_used` if the UTR was used. 20/hour |
| GET | `/api/billing/claims` | Admin only (else 404): claims waiting for a check |
| POST | `/api/billing/claims/{orderId}/approve` / `reject` | Admin only. Approve adds the days once; reject frees the UTR |

Pro-only calls answer 402 `pro_required` when payments are on.

## Companies
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/companies` | `{companies, openings, newToday, checkedAt, items[]}`. `live: false` = no public feed, counts unknown |
| GET | `/api/companies/{id}` | Openings (fresher-friendly first, senior titles last), published hiring mailboxes with purpose and source, referral searches and messages |

## Chrome extension
Only the extension token works here (the app token gets 403), and the extension token gets 403 everywhere else. CORS allows `chrome-extension://` origins on these paths only.
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/extension/autofill` | Name, email, contact details, and from a CONFIRMED profile: headline, skills, latest education |
| POST | `/api/extension/applications` | `{role, company, url, applied}` → `{id, stage}`. One card per URL; `applied` moves Saved → Applied |
