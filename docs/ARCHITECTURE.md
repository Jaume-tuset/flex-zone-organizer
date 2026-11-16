# Architecture

## Principles
- **Offline-first**: on Android, the local database (Room) is the source of truth. Startup and every essential flow work without a network connection.
- **Honest state**: sync status is derived only from real local rows. Nothing is simulated.
- **Separated concerns** (future): OCR extraction ≠ validation ≠ geographic grouping ≠ route optimization.
- **Configurable labels**: warehouse references (Norte A-B, Sur Y-Z, A17, N1…) are user data, never hard-coded meanings.

## Android (`apps/android`, single `:app` module)

Clean Architecture by package. A multi-module split will be considered when feature modules arrive (DECISIONS D-004).

```
com.flexzone.organizer
├── domain/            pure Kotlin, no Android imports
│   ├── model/         ThemeMode, AppSettings, NetworkState, SyncState, ConnectionStatus
│   ├── repository/    SettingsRepository, NetworkMonitor, SyncStatusRepository (interfaces)
│   └── usecase/       ObserveConnectionStatusUseCase
├── data/
│   ├── local/         FzoDatabase (Room v1), OutboxEntity, OutboxDao, FzoMigrations
│   ├── preferences/   DataStoreSettingsRepository (Preferences DataStore)
│   ├── connectivity/  AndroidNetworkMonitor (ConnectivityManager callback → Flow)
│   └── sync/          RoomSyncStatusRepository (outbox counts → SyncState)
├── di/                Hilt modules (StorageModule, RepositoryModule)
└── ui/                Compose + Material 3, MVVM
    ├── theme/         FzoTheme (light/dark schemes + status colors)
    ├── navigation/    FzoApp: Scaffold + NavigationBar + NavHost (dashboard, settings)
    ├── dashboard/     DashboardViewModel + stateless DashboardScreen
    ├── settings/      SettingsViewModel + stateless SettingsScreen
    └── components/    StatusChip
```

Data flow: `Room/DataStore/ConnectivityManager → repositories (Flow) → use case → ViewModel (StateFlow) → stateless composable`.

**Startup:** `MainActivity` waits for the first DataStore read before drawing anything (a few ms), so the screen does not flash between light and dark. No step of startup touches the network.

**Connection status** (`ConnectionStatus.indicator`), highest priority first: `SYNC_ERROR` (any FAILED outbox row) → `SYNC_PENDING` (any PENDING row) → `ONLINE` / `OFFLINE`. `ONLINE` means Android reports `INTERNET` **and** `VALIDATED` capabilities for the default network.

## Web (`apps/web`)
- `ThemeProvider`: system/light/dark, persisted in `localStorage` (`fzo.themeMode`), toggles a `dark` class on `<html>`; native controls follow via `color-scheme`.
- `AppShell`: sidebar (desktop) or top bar (narrow) built from React Router `NavLink`s; routes `/`, `/ajustes`, `*`.
- `api/ApiClient`: typed wrapper over the OpenAPI contract. With an empty base URL it throws `ApiNotConfiguredError` without calling `fetch`.
- Colors are shared with Android through CSS variables (`src/index.css`).

## Synchronization (design only — Sprint 8)
Outbox pattern: each local change becomes a row with a client UUID. That id is the idempotency key, and the row carries `baseVersion`. A future WorkManager worker will push changes in batches to `/v1/sync/push` and pull from `/v1/sync/pull` with a cursor. The server increments `version` on each accepted change. Deletions are tombstones (`deletedAt`). A conflict is any push whose `baseVersion` is older than the server's version; the resolution policy will be decided per entity in Sprint 8. WorkManager is **not** a dependency yet (DECISIONS D-006).
