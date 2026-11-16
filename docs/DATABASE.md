# Database (Android, Room)

File: `fzo.db` · Version: **1** · Exported schema: `apps/android/app/schemas/com.flexzone.organizer.data.local.FzoDatabase/1.json` (committed).

## Tables

### `sync_outbox`
Foundation for the outbox sync pattern. **Empty in Sprint 1**: no feature writes to it yet.

| Column | Type | Notes |
|---|---|---|
| `id` | TEXT PK | Client UUID; also the idempotency key (`INSERT … OR IGNORE`) |
| `entity_type` | TEXT | e.g. `checklist_item` (future) |
| `entity_id` | TEXT | UUID of the changed entity |
| `operation` | TEXT | `UPSERT` \| `DELETE` |
| `payload_json` | TEXT NULL | Must never contain access codes in clear text |
| `base_version` | INTEGER NULL | Server version the edit was based on |
| `created_at` | INTEGER | Epoch ms; push order |
| `attempt_count` | INTEGER | Incremented on failure |
| `last_error_code` | TEXT NULL | Short machine code only, never a raw server message |
| `status` | TEXT | `PENDING` \| `FAILED` (rows are deleted once acknowledged) |

Indexes: `status`, (`entity_type`, `entity_id`).

## Preferences (DataStore, not Room)
File `datastore/fzo_settings.preferences_pb`. Key `theme_mode` = `system|light|dark`. Unknown values fall back to `system`; an unreadable file falls back to defaults instead of blocking startup.

## Migration strategy
1. Bump `FzoDatabase.VERSION` and let Room export the new schema JSON; commit it.
2. Add an explicit `Migration(n, n+1)` to `FzoMigrations.ALL` (or a Room `AutoMigration` where it is sufficient).
3. Add a `MigrationTestHelper` test from the previous schema. `FzoDatabaseTest.exportedSchemaV1MatchesEntities` already validates v1.
4. **Never** enable `fallbackToDestructiveMigration`: losing the worker's local data is unacceptable.

The schemas are added to the **debug** assets only, for Robolectric's `MigrationTestHelper`. Release APKs do not ship them.

## Extension points (not designed yet)
Schedules + checklist (Sprint 2), yards/positions/access info (Sprint 3, access codes encrypted — see SECURITY.md), packages (Sprint 4), addresses/zones (Sprint 5). Each new syncable entity should carry `id` (UUID), `version`, `updated_at` and `deleted_at`, matching `SyncableEntity` in the OpenAPI contract.
