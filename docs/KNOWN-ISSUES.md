# Known Issues and Validation Blockers

## Phase 1

- ESLint now exits successfully with six existing warnings: four in the booking wizard, one unused Admin panel, and one image optimization warning in the healer page. The two initial hook-rule errors were corrected while preserving their workflows.
- Maven initially could not create its default repository at `C:\.m2\repository`; the test suite passed with a workspace-local repository after Maven Central access was approved.
- The migration integration test was skipped because no Docker environment is available. Phase 1 remains gated until database migration validation can run in an isolated PostgreSQL environment.
- Requirement dependencies are `TBD` at requirement level in the supplied tracker. The dependency matrix only specifies module-level mappings; detailed cross-requirement links remain to be analyzed during the relevant phases.
- Existing audit coverage is distributed across selected services; the supplied centralized audit requirement is not yet satisfied by the baseline implementation.
- The supplied dependency matrix classifies many modules as `Partial` or `Specification-only`; they are not treated as complete based on their presence in the repository.
