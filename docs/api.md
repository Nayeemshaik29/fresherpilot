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
| GET | `/actuator/health/liveness`, `/readiness` | Container probes |

## Authenticated
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/me` | `{id, email, name, avatarUrl, aiConsent, profileStatus: NONE\|DRAFT\|CONFIRMED}` |
| POST | `/api/profile/resume?consent=true` | multipart `file` (PDF ≤2 MB). Parses the resume → `ProfileView` with `status: DRAFT` |
| GET | `/api/profile` | `ProfileView` (404 `not_found` before first upload) |
| PUT | `/api/profile` | `ProfileData` (validated + normalised) → `ProfileView` with `status: CONFIRMED` |
| GET | `/api/jobs/feed?filter=all\|saved\|remote\|cities&page=0&size=20` | `{state: NO_PROFILE\|MATCHING\|READY, items: JobCard[], hasMore, matchedAt}` |
| GET | `/api/jobs/{id}` | `{job: JobCard, description}` (plain text, never HTML) |
| PUT | `/api/jobs/{id}/status` | `{status: NEW\|SAVED\|HIDDEN}` → `JobCard` |
| POST | `/api/jobs/refresh` | 202; queues a re-match (de-duplicated) |
| POST | `/api/profile/skills` | `{skill}` → `ProfileView`. Adds one skill ("I know this") and re-runs matching |
| GET | `/api/skills/gaps` | `{state: NO_MATCHES\|NOT_ENOUGH_DATA\|READY, matchedJobs, gaps: [{skill, jobs, percent, learn: {roadmapId, resources[]}}], strengths: [{skill, jobs, percent}]}` |
| GET | `/api/learn/progress` | `{streak: {current, longest, activeToday}, roadmaps: [{roadmapId, startedAt, completedSteps[], totalSteps, done}], today: {roadmapId, stepId} \| null}` |
| POST | `/api/learn/roadmaps/{roadmapId}/start` | → progress (404 for unknown roadmap) |
| PUT | `/api/learn/roadmaps/{roadmapId}/steps/{stepId}` | `{done: true\|false}` → progress. Completing a step counts toward today's streak (IST) |

`JobCard = {id, title, company, location, remote, applyUrl, source, sourceLabel, salary, postedAt, fresherFriendly, score (0-100), matchedSkills[], missingSkills[], reason, status}`

`ProfileView = {profile: ProfileData, status, parsedBy: gemini|groq|basic|null, updatedAt}`

`ProfileData = {fullName, headline, experienceLevel: FRESHER|INTERN|EXPERIENCED, skills[], targetRoles[], preferredCities[], projects[{name, description, techStack[], url}], education[{degree, field, institution, startYear, endYear, score}], experience[{title, company, duration, summary}]}`

Limits: skills ≤60, roles/cities ≤10, projects ≤15, education ≤8, experience ≤10; URLs must be http(s).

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
| `unauthorized` (401) | missing/expired/invalid token |
