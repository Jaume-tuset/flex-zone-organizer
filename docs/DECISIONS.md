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

**D-011 — Sprint 2 entities do not enqueue outbox rows yet.** Enqueuing now would show "Sincronización pendiente" forever with no server behind it, and the payload format belongs to the Sprint 8 protocol. Every syncable row already carries `id`, `version`, `updated_at` and `deleted_at`, so pending changes can be backfilled into the outbox when sync is enabled.

**D-012 — OCR: ML Kit Text Recognition v2, bundled Latin model (`com.google.mlkit:text-recognition:16.0.1`).** The bundled model was chosen over the Play Services variant because it works fully offline from the first launch, with no model download and no Play Services dependency. It runs on-device only; recognized text is shown to the user and never logged. `MlKitTextRecognizer` implements the `TextRecognizer` interface; the ML Kit client is created lazily.
Cost: the debug APK grew from 12.6 MB to 56.8 MB, because the native libraries for 4 ABIs are included. **Release must ship as an Android App Bundle (AAB)**, so each phone downloads only its own ABI (expected increase of a few MB per device; to be measured in Sprint 9). Alternatively, use `abiFilters "arm64-v8a"` for direct-install builds.
Verification limit: ML Kit cannot run under Robolectric. The ViewModel flow is tested with a fake recognizer; **the real engine still has to be tested on a device.**

**D-013 — No image library.** The schedule editor shows a single image, so `BitmapFactory` with downsampling (max 1600 px) is enough. Coil will be considered when galleries appear (Sprint 4).

**D-014 — Text input for date and time.** Fields use dd/mm/aaaa and hh:mm with validation (end before start is rejected; overnight shifts are not expected). Material date and time pickers can be added later if field testing shows they are faster.

**D-015 — Suggested checklist.** The "Cargar pasos sugeridos" button loads the steps the product owner described (prompt §4.2) as editable items. It never runs automatically.

**D-016 — Sprint 3 "loading workflow" = existing checklist steps.** The steps the product owner described ("Cargar bolsas", then "Cargar paquetes sueltos") already exist as editable, ordered checklist items. A separate loading module would invent a procedure; it will be revisited with parcels and bags in Sprint 4.

**D-017 — Warehouse references are suggestions, not validation.** Yard and position stay free text; references only offer chips that copy the user's own label. A17 and N1 are loaded with the note "Significado sin confirmar" because their meaning is undocumented.

**D-018 — AES-GCM behind a `SecretCipher` interface.** Production uses `KeystoreSecretCipher`. Tests run the same `AesGcmCipher` code with an in-memory key, because Robolectric has no AndroidKeyStore. The real Keystore path was verified on the `FZO_Pixel` emulator.

**D-019 — Sprint 4 reprioritised to "Paradas" by the product owner (2026-11-26).** Scope: stops imported from itinerary screenshots (OCR + review) or typed in; only three notices (Entrega masiva, Urgente, Contraseña); "Ir" via Google Maps navigation; place memory (own photo + notes per address) and a Street View button; an editable rules block seeded with the DMS photo rules and absent-customer steps. Parcel/bag scanning from the original Sprint 4 is postponed.

**D-020 — Navigation through Google Maps intents, no in-app map.** It is free, needs no API key or tile provider, and gives real turn-by-turn navigation. An in-app map (MapLibre) remains a later option.

**D-021 — "Urgente" is mostly manual.** The delivery app shows urgency with an icon that OCR cannot read, so it is only auto-set when the word appears; the user toggles it during review.

**D-022 (revised 2026-11-26) — Private notes instead of stored credentials.** The product owner wants their delivery-app login available offline. FZO now has "Notas privadas": the body is AES-GCM encrypted with the Keystore key, hidden until "Mostrar", copied as a sensitive clip, screenshots blocked (FLAG_SECURE), hard-deleted, never synced. The **user types the content on the phone**; credentials are never written into code, the repository, docs or logs. A password manager remains the recommended option, and storing employer logins may conflict with company or Amazon policy.

**D-023 — Delivery status is manual and never reschedules (Sprint 5, from the roadmap's delivery workflow).** Three states only: pending, delivered, not delivered. FZO records what the user marks; it does not change the delivery app's records or create new attempts. Marking "No entregada" first shows the user's own "cliente no está" rule (from Normas) as a reminder. "Cancelada" and failure reasons are left out until needed.

**D-024 — Free, approximate route planning (product owner's choice, 2026-11-26).** No routing API: stops are geocoded on demand with the system Geocoder and ordered with straight-line distance × 1.4, average speeds and handling minutes. The 6-hour figure is an **estimate with a warning**, not a guarantee. Google's Route Optimization API (paid, real traffic) remains an upgrade path.

**D-025 — "Park and walk" plan.** Stops within ~250 m (same street first, same address always together) become one parking spot: park at the stop nearest the group's centre, take the listed bags, deliver on foot in street/number order, then drive to the next spot. Spot order: urgent first (a deadline beats fixed priority), then HUB, then mass delivery, then the rest; nearest neighbour + 2-opt inside each tier. All constants live in `RoutePlanner` and are assumptions to tune with real days.

**D-026 — Recipient names kept on the device only and erased once their day is over** (product owner's choice). Used for joint-order detection and as a delivery aid.

**D-027 — Reading the group's WhatsApp schedule images (Sprint 8).** The user sets "Mi nombre en los listados" in Ajustes; `WhatsAppScheduleParser` finds that row (accent/case-insensitive, all name tokens) and suggests: date from the "21-nov" header, order number, assignment text (N1, SSD1, MENTOR 1… never interpreted), start time from the "DEL x AL y" table, position code (CA_A14…) and the nearest group time/yard ("9:55H YARD SUR"), plus "EN LA OFICINA" notes. Several images can be shared at once (ACTION_SEND_MULTIPLE). Only empty fields are filled; nothing is guessed if the name is not found. Tests use fictitious names; no co-worker names are stored in the repository.

**D-028 — Shops with hours go before mass deliveries (2026-11-30).** Order (updated 2026-11-30 by the user): mass deliveries first; then shops (perfumería, peluquería, panadería, farmacia…, `shopWords`) sorted by closing time that day; then urgent, HUB and the rest, zone by zone. Inside a zone the planner always goes to the nearest spot next, so small streets between two addresses are covered on the way. FZO does **not** look hours up by itself: that needs a paid Places API key, which was declined. Instead the stop has a field for the user's hours and a button "Buscar horario en Google" that opens a Google search for the instruction and address.

**D-029 — Building, sector and "separate".** Stops at the same building (street + number) are one visit by default. The user can split a stop out of a wrongly joined group ("Separar del grupo"); a separated stop is never merged again. Planning orders parkings by sector (a ~1 km grid cell, nearest sector first) and then by street and number inside each sector. shortcut: sectors are a fixed grid, not Valencia's real districts; no 2-opt inside a sector.

**D-010 — Routing engine not chosen.** GraphHopper, Valhalla and OSRM are to be evaluated in Sprint 6 on licensing, offline capability, hosting cost and Spanish OSM data quality. No claim of optimal routing will be made before a real engine has been implemented and tested.
