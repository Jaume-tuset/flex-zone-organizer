# API

Contract: [`shared/api-contracts/openapi.yaml`](../shared/api-contracts/openapi.yaml) (OpenAPI 3.1).

**Implementation status: no server exists.** All 19 operations are marked `x-fzo-status: planned`.

| Area | Endpoints | Target sprint |
|---|---|---|
| System | `GET /v1/health` | 8 |
| Auth | `POST /v1/auth/login`, `/refresh`, `/logout` | 8 |
| Settings | `GET/PUT /v1/settings` | 8 |
| Checklist | `GET /v1/checklist-items`, `PUT/DELETE /v1/checklist-items/{id}` | 2 (local) / 8 (server) |
| Priorities | `GET /v1/priorities`, `PUT/DELETE /v1/priorities/{id}` | 6 / 8 |
| Schedules | `GET /v1/work-schedules`, `PUT /v1/work-schedules/{id}` | 2 / 8 |
| Packages | `GET /v1/packages` | 4 / 8 |
| Zones | `GET /v1/zones` | 5 / 8 |
| Routes | `GET /v1/routes/{workDate}` | 6 / 8 |
| Sync | `POST /v1/sync/push`, `GET /v1/sync/pull` | 8 |

Conventions: client-generated UUIDs; optimistic concurrency through `version` (`409` on conflict); tombstones through `deletedAt`; error body `{code, message}`; bearer token auth. Domain shapes for future sprints are intentionally minimal and will be refined in the sprint that builds each feature.

Validation performed: a local structural check (YAML parses, every `$ref` resolves, operationIds are unique, every operation is marked planned). A full linter (Redocly) was **not** run: downloading it was not permitted in this environment.

Clients: `apps/web/src/api/client.ts` implements `health`, `getSettings` and `updateSettings` against the contract, and is unit-tested with a mocked `fetch`. Android has no HTTP client and no `INTERNET` permission yet.
