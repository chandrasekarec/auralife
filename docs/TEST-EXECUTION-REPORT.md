# Test Execution Report

## Phase 1 baseline and validation

| Check | Result | Details |
|---|---|---|
| Frontend TypeScript | Passed | `npm.cmd run typecheck` completed successfully after the final source edits. |
| Frontend ESLint | Passed with warnings | `npm.cmd run lint` exited 0 with six pre-existing warnings and zero errors. |
| Frontend production build | Passed | `npm.cmd run build` compiled and generated all 36 static pages after the final source edits. |
| Backend compilation and tests | Passed | `mvn.cmd -s target/maven-settings.xml test`: 33 tests, zero failures/errors. Maven used a workspace-local repository because its default `C:\.m2` repository is not writable in this environment. |
| PostgreSQL migrations | Not validated | `PostgresMigrationTests` was skipped because no Docker environment is available. No live database was used. |

## Phase gate

Phase 1 remains open until the PostgreSQL migration test (or an equivalent isolated PostgreSQL validation) can execute successfully. Do not start Phase 2 before that check passes.

Checks are recorded only as passed when their commands finish successfully. This file will be updated with the final results before the phase gate is decided.

## Customer Documents batch

| Check | Result | Details |
|---|---|---|
| Frontend TypeScript | Passed | `npm.cmd run typecheck` completed successfully. |
| Frontend ESLint | Passed with existing warnings | `npm.cmd run lint` exited 0 with six warnings and zero errors. |
| Frontend production build | Passed | `npm.cmd run build` compiled and generated all 36 pages. |
| Backend tests | Passed | `mvn.cmd -s target/maven-settings.xml test`: 33 tests, zero failures/errors. |
| PostgreSQL migration validation | Skipped | The Testcontainers migration test could not start because Docker is unavailable. V34 was not applied to a live PostgreSQL instance. |
| Diff whitespace check | Passed | `git diff --check`; only a line-ending normalization warning was reported for `frontend/package.json`. |
