# Flex Zone Organizer (FZO)

Private, offline-first productivity app for a parcel delivery worker. Android-first, with a desktop web companion.
UI language: Spanish. Code and technical docs: English.

> **Status: Sprint 1 (foundation).** No operational feature (schedules, parcels, routes…) is implemented yet.
> The dashboard shows them as clearly labelled "Próximamente · Sprint N" placeholders.

## Repository layout

| Path | Content | Status |
|---|---|---|
| `apps/android/` | Kotlin, Jetpack Compose, Material 3, Hilt, Room, DataStore | Implemented (foundation) |
| `apps/web/` | React 19, TypeScript, Vite, Tailwind CSS 4, React Router 7 | Implemented (foundation) |
| `backend/api/` | Future Laravel API | Empty — Sprint 8 |
| `shared/api-contracts/openapi.yaml` | OpenAPI 3.1 contract | All endpoints **planned** |
| `docs/` | Architecture, database, API, security, roadmap, decisions | Current |
| `prototype/` | Static HTML/CSS visual preview of the Android screens | Visual reference only |

## Requirements (verified on the dev machine, 2026-11-16)

- JDK 17+ — the JDK bundled with Android Studio (`jbr`, OpenJDK 21) is used. Java is **not** on PATH.
- Android SDK with platform 36 (`local.properties` → `sdk.dir`, not committed).
- Node.js 24 / npm 11.
- No emulator/AVD is installed and no device was connected (see Limitations).

## Android

```bash
cd apps/android
export JAVA_HOME="/c/Program Files/Android/Android Studio/jbr"   # Git Bash on Windows
./gradlew assembleDebug          # builds app/build/outputs/apk/debug/app-debug.apk
./gradlew testDebugUnitTest      # JVM + Robolectric tests (no emulator needed)
./gradlew installDebug           # requires a connected device or running emulator
```

Create `apps/android/local.properties` with `sdk.dir=C\:/Users/<you>/AppData/Local/Android/Sdk` if Android Studio has not done it.

## Web

```bash
cd apps/web
npm install
npm run dev        # http://localhost:5173
npm test           # Vitest + Testing Library
npm run typecheck
npm run build      # production build in dist/
```

Optional: copy `.env.example` to `.env`. Keep `VITE_API_BASE_URL` empty — no backend exists, and with it empty the app makes no network requests.

## Current limitations

- The Android app has been compiled and tested on the JVM (Robolectric) but **not run on a real device or emulator**.
- No synchronization exists. The outbox table is in place, but nothing writes to it yet, so the status shows "Sin cambios pendientes".
- The web app does not store any operational data. Its theme is saved in `localStorage` and is not synchronized with Android.
- Web "online" comes from `navigator.onLine` (network interface present), not from reaching a server.

See [docs/ROADMAP.md](docs/ROADMAP.md) for the sprint plan and [docs/SECURITY.md](docs/SECURITY.md) for the security model.
