# Security model

## Data classification
| Data | Sensitivity | Sprint 1 status |
|---|---|---|
| Theme preference | Low | Stored (DataStore / localStorage) |
| Schedules, yard/position labels | Medium | Not stored yet |
| Access codes | **High** | Not stored yet |
| Delivery addresses, parcel info, photos | **High** (third-party personal data) | Not stored yet |

## Controls implemented (Sprint 1)
- Android requests only `ACCESS_NETWORK_STATE`. **No `INTERNET` permission** while no backend exists.
- `allowBackup="false"`, plus `data_extraction_rules.xml` excluding every domain from cloud backup and device transfer.
- No logging of any user data. The outbox stores error *codes* only, never raw server messages.
- No secrets in the repo. `.gitignore` excludes `.env*` (except `.env.example`), keystores and `local.properties`.
- Web: with `VITE_API_BASE_URL` empty, the API client makes no requests. The bearer token is passed through a callback and never logged.
- R8 minification is enabled for release builds.

## Controls implemented (Sprint 2)
- Images enter **only** when the user explicitly shares them (`ACTION_SEND`). The app has no storage permission and does not read WhatsApp in any other way.
- Shared images are copied to `filesDir/shared_images/`: private to the app, excluded from backups, never uploaded. They are limited to JPEG, PNG or WEBP and to 20 MB, and a failed copy is deleted.
- Schedules store no access codes. Yard and position fields are free text and are never interpreted.
- OCR (ML Kit, bundled model) runs **on-device and offline**. It only fills empty fields, the user confirms before saving, and the recognized text is never logged.

## Controls implemented (Sprint 3)
- **Access codes encrypted at rest:** AES-256-GCM with a non-exportable key in the Android Keystore (alias `fzo_access_code_v1`) and a fresh IV per value. The column stores only ciphertext; verified on the emulator, where the DB file holds no plaintext code.
- The code is decrypted **only** when the user taps "Mostrar" in the schedule editor. It is never shown on the dashboard, never logged, and never written to the outbox. The field is masked and has autocorrect off.
- If the key is lost (app data restored on another device, for example), decryption fails gracefully and the user is asked to type the code again.
- Known limit: no `FLAG_SECURE` while the code is visible, so screenshots are possible (documented shortcut in code).

## Controls implemented (Sprint 4: stops)
- Itinerary screenshots are picked with the system Photo Picker (no storage permission). They are copied, read on-device by ML Kit, and the **copy is deleted immediately**; only the reviewed stop fields are kept.
- Delivery addresses, customer-related notes and place photos stay **on the device**; they are not synced and excluded from backups.
- "Ir" hands the address to Google Maps, and "Street View" resolves it with the system Geocoder (Google backend). Both send the address to Google, **only when the user taps them**.
- Place photos are taken through a private FileProvider path (`cache/camera/`); the previous photo file is deleted when replaced.
- Account credentials (e.g. for the delivery app) are **never** stored in FZO, the repository or logs; use a password manager.

## Controls implemented (Sprint 6: private notes)
- `secure_note.body_enc` uses the same Keystore AES-GCM cipher as access codes; titles are plain so they can be listed.
- The notes screen sets `FLAG_SECURE` (screenshots/recents blank; verified on the emulator); "Copiar" marks the clip sensitive on Android 13+.
- Delete is a hard delete (no tombstone); notes are local only and excluded from backups.

## Controls implemented (Sprint 7)
- Recipient names extracted by OCR stay on the device and are set to NULL for any day before today on every Paradas visit.
- "Calcular recorrido" geocodes pending addresses with the system Geocoder (Google backend): addresses are sent to Google only when the user taps it. Coordinates are cached per stop and cleared if the address changes.

## Planned controls
- **Access codes in sync (Sprint 8):** never included in list APIs or put into the outbox in clear text; the transport design is still to be decided. Encrypting the whole database (e.g. SQLCipher) will be evaluated against its cost before personal data arrives (Sprint 4–5).
- **Images (Sprint 2):** received only through Android's share sheet (`ACTION_SEND`). They are stored in app-private storage, never uploaded automatically, and OCR runs on-device (ML Kit). The app does not read WhatsApp data in any other way.
- **Auth (Sprint 8):** short-lived access tokens plus rotating refresh tokens, with tokens stored encrypted with a Keystore key. HTTPS only (a network security config will block cleartext traffic), and login is rate-limited.
- **Backups (Sprint 9):** an explicit, encrypted, user-initiated design.

## Out of scope / rules
No scraping of WhatsApp, no bypassing of Android permissions, no access to company or Amazon systems without an authorized integration, and no impersonation of official apps.
