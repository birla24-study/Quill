# AGENTS.md

## Single Source of Truth (`docs/`)

Treat the `docs/` directory as the **single source of truth** for Quill's architecture, migration plan, module boundaries, and implementation status.

Before making any code, dependency, schema, or UI changes:
1. Read `docs/ARCHITECTURE.md` **first** before doing anything else, to understand the module boundaries, persistence layer, and core runtime flows.
2. Read `docs/README.md` to review the target architecture summary and document index.
3. Read the active phase document (`docs/PHASE_3_AI_REMOVAL.md` or earlier phases for history) completely before editing files.
4. Phase status:
   - **Phase 1** (`docs/PHASE_1_GOOGLE_REMOVAL.md`): Removed all accounts, Firebase, Google Play Services, Google Play Billing, Firestore Cloud Sync, and remote Quota dependencies.
   - **Phase 2** (`docs/PHASE_2_ON_DEVICE_AI.md`): Moved Aira Gemini calls in-app (superseded by Phase 3).
   - **Phase 3** (`docs/PHASE_3_AI_REMOVAL.md`): Removed Aira AI, `:aira`, ONNX/RAG indexing, Visuals, and all AI UI to make Quill a minimal, offline-first EPUB reader.

## Non-Negotiable Project Rules

- **No Google / Firebase / Account Dependencies**: Do not add or re-introduce `com.google.gms.*`, `com.google.firebase.*`, `com.google.android.gms.*`, `com.android.billingclient.*`, Google Sign-In, Firebase Auth, Firestore, Crashlytics, Analytics, or remote user accounts.
- **No Hardcoded Secrets**: Never embed API keys in `BuildConfig`, `local.properties` release defaults, or source code.
- **Keep `docs/` Synchronized**: Whenever you complete a step, alter a design decision, change a Room schema, or add/remove modules or screens, update the relevant checklist/section in `docs/` in the same task.
- **Verify After Milestones**: Run Gradle build and unit tests (`./gradlew assembleDebug` and `./gradlew testDebugUnitTest`) after completing each sub-phase or significant change, and record verified results.
