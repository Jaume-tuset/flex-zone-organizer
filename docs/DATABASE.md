# Database (Android, Room)

File: `fzo.db` · Version: **8** · Exported schemas: `apps/android/app/schemas/com.flexzone.organizer.data.local.FzoDatabase/{1..8}.json` (committed).

| Version | Sprint | Change | Migration |
|---|---|---|---|
| 1 | 1 | `sync_outbox` | — |
| 2 | 2 | + `work_schedule`, `checklist_item`, `checklist_check`, `shared_image` | `AutoMigration(1→2)` (additive only), tested with data preserved |
| 8 | 8 | `delivery_stop` + `separate` (user split from a joint group), `shop_hours` (user-typed hours) | `AutoMigration(7→8)`, tested with a v7 stop kept |
| 7 | 7 | `delivery_stop` + `hub`, `business_hours`, `instruction`, `recipient` (erased after its day), `lat`, `lng` (geocoded on demand) | `AutoMigration(6→7)` |
| 6 | 6 | + `secure_note` (`id`, `title`, `body_enc` = AES-GCM ciphertext, `updated_at`; hard delete, never synced) | `AutoMigration(5→6)` |
| 5 | 5 | `delivery_stop` + `status` (`PENDING`/`DELIVERED`/`NOT_DELIVERED`, default `PENDING`) | `AutoMigration(4→5)`, tested: v4 stops come out `PENDING` |
| 4 | 4 | + `delivery_stop`, `place_info`, `rule_note` | `AutoMigration(3→4)` (new tables), migration test covers 1→4 |
| 3 | 3 | + `warehouse_reference`; `work_schedule` + `vehicle_label`, `access_code_enc` | `AutoMigration(2→3)` (additive only), tested with a v2 schedule preserved |

### `delivery_stop` (v4, local only)
`id` · `work_date` (indexed) · `sequence` · `address` · `bag_codes` NULL · `package_count` NULL · `mass_delivery`, `urgent`, `needs_password` (the only three notices) · `version` · `updated_at` · `deleted_at`.

### `place_info` (v4, local only)
PK `address_key` (lower-cased, spaces collapsed) · `photo_id` NULL (file in `filesDir/shared_images/`) · `notes` NULL · `updated_at`. Remembered across days for the same address.

### `rule_note` (v4)
`id` · `title` · `body` · `position` · `version` · `updated_at` · `deleted_at`. Editable rules block; "Cargar normas DMS" seeds the photo and absent-customer procedures.

### `warehouse_reference` (v3)
`id` TEXT PK · `kind` TEXT `YARD`/`POSITION`/`OTHER` · `label` TEXT (user's own label, never interpreted) · `notes` TEXT NULL · `version` · `updated_at` · `deleted_at`.

### `work_schedule` additions (v3)
`vehicle_label` TEXT NULL (free text) · `access_code_enc` TEXT NULL = Base64(ivLen ‖ 12-byte IV ‖ AES-256-GCM ciphertext+tag). Never plaintext; see SECURITY.md.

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
