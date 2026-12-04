# Quill Architecture & Migration Docs (Single Source of Truth)

This `docs/` directory is the authoritative specification for **Quill** — a **Google-free, account-free, offline-first, minimal EPUB reader**.

---

## Document Index

| Document | Purpose |
| :--- | :--- |
| [ARCHITECTURE.md](./ARCHITECTURE.md) | **Read first.** Module boundaries, Room schema, DataStores, RAG pipeline, and target Google-free architecture. |
| [PHASE_1_GOOGLE_REMOVAL.md](./PHASE_1_GOOGLE_REMOVAL.md) | Systematic removal of Firebase, Google Play Services, Play Billing, user accounts, Firestore Cloud Sync, and remote Quota. |
| [PHASE_2_ON_DEVICE_AI.md](./PHASE_2_ON_DEVICE_AI.md) | Keeping on-device ONNX/FTS RAG and moving Aira's Gemini API calls in-app via Ktor with a runtime API key setting. |
| [PHASE_3_AI_REMOVAL.md](./PHASE_3_AI_REMOVAL.md) | **Complete.** Removal of Aira AI, `:aira`, ONNX/RAG indexing, Visuals, and AI UI to turn Quill into a minimal EPUB reader (fresh DB start). |

---

## Target Architecture Summary

```text
+-------------------------------------------------------------------+
| :app (Compose UI, Navigation, Settings, Library, Insights, DI)    |
|  - Single permanent local profile (UserEntity / UserDao)          |
|  - Local JSON library export/import (GuestBackupManager)          |
|  - Standard Ebooks OPDS catalog & local EPUB import               |
+---------------------+----------------------+----------------------+
                      |                      |
                      v                      v
+---------------------------+  +------------------------------------+
| :reader                   |  | :theme                             |
| - Readium EPUB viewer     |  | - Material 3 expressive theme      |
| - Ambient audio (Media3)  |  | - Design tokens & LocaleContext    |
| - Highlights & StarDict   |  |                                    |
+-------------+-------------+  +-----------------+------------------+
              |                                  |
              +----------------+-----------------+
                               |
                               v
+-------------------------------------------------------------------+
| :database (Room) & :domain (pure Kotlin interfaces/models)        |
| - Zero Firebase, GMS, Play Billing, ONNX, or AI types             |
+-------------------------------------------------------------------+
```

### Core Architectural Invariants
1. **Zero Google Proprietary Runtime Dependencies**: No Firebase SDKs (`auth`, `firestore`, `functions`, `crashlytics`, `analytics`), no `play-services-auth`, no `billing-ktx`, no `google-services` Gradle plugin, and no `google-services.json`.
2. **Single Local Profile (No Auth Gate)**: App launches directly from `Onboarding` (first run) to `Main` without sign-in/sign-up or destructive guest exit flows.
3. **Local-First Persistence**: Books, chapters, highlights, reading sessions, and categories live in Room. Local JSON backup/restore works without accounts.
4. **Minimal Offline-First EPUB Reader**: Zero AI, ONNX, RAG, or Gemini dependencies. All reading, highlighting, ambient audio, and insights run 100% locally on-device.
