# Roadmap

| Sprint | Scope | Status |
|---|---|---|
| 1 | Foundation: monorepo, Android + web shells, theme, Room, DataStore, connection status, OpenAPI, docs, tests | Done (except on-device run) |
| 2 | Work schedules (manual entry + share-sheet image import, OCR architecture), editable/reorderable checklist | Done (share + ML Kit verified on emulator) |
| 3 | Yards, parking positions, vehicle assignment, access info (encrypted), configurable references, loading workflow | **In review**: references screen, vehicle field, Keystore-encrypted access code (emulator-verified); loading = checklist steps (D-016) |
| 4 | **Reprioritised (D-019): Paradas**: stops from itinerary screenshots, 3 notices, Google Maps "Ir", place photo/notes, Street View, rules block | **In review**: emulator-verified (OCR on a real photo, Maps, rules); camera photo not tested on device |
| 4b | Parcels and bags: OCR-assisted capture, status, grouping/filtering | Postponed |
| 5 | **Reprioritised: delivery status** (from Sprint 7): delivered / not delivered per stop, day progress, absent-customer reminder, dashboard counter | **In review**, emulator-verified |
| 6 | **Private notes** (encrypted, user-typed) | Done |
| 7 | **Analysis + park-and-walk route**: notices (HUB, masiva, urgente, local con horario, instrucciones), multi-screenshot import, grouping by street, joint orders, bags per parking spot, approximate route with 6 h warning | **In review**, emulator-verified |
| 8 | **WhatsApp schedule images**: my-name setting, order/hours/code tables, multi-image share | **In review**: unit-tested with the real layouts; end-to-end on the emulator pending |
| 9 | **Shops and grouping**: shops with hours before mass deliveries, Google hours search, split joint orders, building and sector order | **In review**: unit-tested (82 tests) and checked on the emulator (split, shop badge, hours field) |
| 5b | Addresses, coordinates, zone grouping, map (MapLibre + OSM, licensing to be verified) | Not started |
| 6 | Route optimization with a real engine (GraphHopper / Valhalla evaluation), priorities CRUD, time windows | Not started |
| 7 | Delivery workflow: delivered / failed / not delivered / pending, notes, summaries | Not started |
| 8 | Laravel + MySQL backend, auth, sync engine, conflict resolution, web ↔ Android sync | Not started |
| 9 | Hardening: performance, accessibility, security testing, backups, release | Not started |

Rule: no sprint starts without explicit approval from the product owner.
