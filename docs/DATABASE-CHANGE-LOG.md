# Database Change Log

## Phase 1 — Architecture and core foundation

- Existing migration baseline inspected: Flyway migrations V1–V33 under `backend/src/main/resources/db/migration/`.
- No schema migration was added in Phase 1.
- No existing migration was edited and no production database was contacted or changed.
- Backend startup configuration changed to validate migration history by default and no longer run `repair()` automatically. This prevents application startup from silently rewriting historical migration checksums. A mismatch now fails validation and must be resolved explicitly.
- A PostgreSQL migration test exists (`PostgresMigrationTests`) and uses Testcontainers; its execution result is recorded in `TEST-EXECUTION-REPORT.md`.
