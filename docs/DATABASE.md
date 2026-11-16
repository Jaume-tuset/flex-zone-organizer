# Database (Android, Room)

File: `fzo.db` · Version: **2** · Exported schemas: `apps/android/app/schemas/com.flexzone.organizer.data.local.FzoDatabase/{1,2}.json` (committed).

| Version | Sprint | Change | Migration |
|---|---|---|---|
| 1 | 1 | `sync_outbox` | — |
| 2 | 2 | + `work_schedule`, `checklist_item`, `checklist_check`, `shared_image` | `AutoMigration(1→2)` (additive only), tested with data preserved |

### `work_schedule` (v2)
`id` TEXT PK (UUID) · `work_date` TEXT `yyyy-MM-dd` (indexed) · `start_time`/`end_time` TEXT `HH:mm` NULL · `assignee`, `yard_label`, `position_label`, `notes` TEXT NULL (free text, trimmed, blank → NULL, **never interpreted**) · `source_image_id` TEXT NULL · `version` INTEGER · `updated_at` INTEGER · `deleted_at` INTEGER NULL (tombstone).
No access-code column: that arrives encrypted in Sprint 3.

### `checklist_item` (v2)
`id` TEXT PK · `title` TEXT · `position` INTEGER (dense 0..n-1, renumbered on move) · `enabled` INTEGER · `version` · `updated_at` · `deleted_at`.

### `checklist_check` (v2)
PK (`work_date`, `item_id`), FK `item_id` → `checklist_item.id` ON DELETE CASCADE · `checked_at`. A row means "ticked that day"; ticks are per day, so each working day starts clean.

### `shared_image` (v2, local only — never synced)
`id` TEXT PK (also the file name in `filesDir/shared_images/`) · `mime_type` (jpeg/png/webp) · `size_bytes` (≤ 20 MB) · `received_at`.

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
