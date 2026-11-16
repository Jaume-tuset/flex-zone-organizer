# Decisions log

**D-001 — Monorepo in a new subfolder.** The parent folder holds many unrelated user files and is not a git repository, so the project lives in `flex-zone-organizer/` with its own git repo. Nothing outside it was modified, except one entry added to the parent `.claude/launch.json` so the web preview can be launched.

**D-002 — Toolchain versions.** AGP 8.13.0, Gradle 8.14.3 (wrapper), Kotlin 2.2.20, KSP 2.2.20-2.0.3, Hilt 2.57.1, Room 2.8.1, DataStore 1.1.7, Compose BOM 2025.09.00, compileSdk/targetSdk 36, minSdk 26 (Android 8.0). These are well-established versions compatible with the installed SDK 36 and the Android Studio JDK 21; they were preferred over AGP 9.x to reduce migration risk. minSdk 26 matches the delivery-worker device range and avoids legacy APIs.

**D-003 — Robolectric for Android tests.** No emulator or AVD is installed and no device is connected. Robolectric runs Room, DataStore, Compose UI and a full Hilt `MainActivity` launch on the JVM. This is not a substitute for on-device testing (see report).

**D-004 — Single `:app` module with layered packages.** Splitting into Gradle modules now would add build complexity before any feature exists. This will be revisited when Sprint 2–3 introduce real feature boundaries.

**D-005 — `hilt-lifecycle-viewmodel-compose` instead of `hilt-navigation-compose`.** `hiltViewModel()` moved to that artifact in 1.3.0; the old one emitted deprecation warnings.

**D-006 — WorkManager and ML Kit deferred.** Both are part of the target stack but have no use in Sprint 1. Each will be added in the sprint that needs it (sync worker → 8, OCR → 2).

**D-007 — No `INTERNET` permission in Sprint 1.** Connectivity can be read with `ACCESS_NETWORK_STATE` alone. Adding `INTERNET` before a backend exists would only widen the attack surface.

**D-008 — "Online" = Android `VALIDATED`.** This avoids claiming online status on captive portals. The web app can only use `navigator.onLine`, which is weaker; this is documented as a limitation.

**D-009 — Web stack versions.** React 19, React Router 7 (library mode), Vite 7, Tailwind CSS 4 (CSS-first config, `@tailwindcss/vite`), Vitest 3 + Testing Library with jsdom, TypeScript 5.9 strict.

**D-010 — Routing engine not chosen.** GraphHopper, Valhalla and OSRM are to be evaluated in Sprint 6 on licensing, offline capability, hosting cost and Spanish OSM data quality. No claim of optimal routing will be made before a real engine has been implemented and tested.
