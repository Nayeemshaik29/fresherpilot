# FresherPilot Chrome extension (Manifest V3)

Runs in the user's own browser and acts only when they click:
- **Fill this form**: types the profile and contact details into the visible, empty fields of the current page. Never overwrites, never touches hidden fields, never submits. The user attaches the resume and submits.
- **Save this job**: puts the role, company and link of the current page on the application board (reviewed before saving).
- **Naukri profile**: optional reminder every 3 days. On the user's profile page, one click re-saves their resume headline unchanged (at most once a day). If the page looks different from what we expect, it stops and says what to click.

No portal passwords, no host permissions: page access comes from `activeTab` (the tab where the user clicked). The API token is limited to `/api/extension/**`, lasts 30 days and is revoked by "Sign out on all devices".

## Develop
```
npm ci
FP_WEB_ORIGIN=http://localhost:5174 FP_API_ORIGIN=http://localhost:8090 npm run build   # default 5173 / 8080
npm test        # field matching, job reading, Naukri rules (jsdom)
npm run e2e     # built extension in real Chromium (needs localhost:5173 and :8080 free)
```
Chrome → `chrome://extensions` → Developer mode → **Load unpacked** → `extension/dist`. Then click the icon → Connect.

## Release
`FP_WEB_ORIGIN=https://… FP_API_ORIGIN=https://… npm run package` writes `fresherpilot-extension-<version>.zip`.
Free: share the zip (users unzip and "Load unpacked"). Chrome Web Store: one-time developer registration fee, needs a privacy policy URL (`/privacy`).

## Files
`src/popup.ts` UI and API calls · `src/page.ts` injected on click · `src/fill.ts` field matching · `src/job.ts` job page reader · `src/naukri.ts` headline re-save · `src/connect.ts` token hand-over on our connect page · `src/background.ts` token storage, reminder · `build.mjs` bundle + manifest
