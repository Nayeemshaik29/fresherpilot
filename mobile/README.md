# Android demo app

An offline demo of NoScamBro to share before the server is live: the web app in an Android shell (Capacitor), with a small server inside the app (`frontend/src/demo/`, only in `VITE_DEMO=1` builds) and a snapshot of real openings. Everything typed stays on the phone. No Gmail, notifications, voice answers or fresh jobs.

```
npm ci
npm run web   # builds the app and takes today's openings (local backend on :8090 with dev login, database container running)
ANDROID_HOME=~/Library/Android/sdk JAVA_HOME=$(/usr/libexec/java_home -v 21 -F) npm run apk
```
APK: `android/app/build/outputs/apk/release/app-release.apk`. It is signed with this computer's debug key, which is fine for sharing a demo but not for the Play Store. The real app will have its own id and private key.

`src/demo/rules.ts` copies a few server rules (matching, scam check, answer check). When those change on the server, update them here too.
