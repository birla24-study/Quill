# Quill Architecture & Migration Docs (Single Source of Truth)

This `docs/` directory is the authoritative specification for transforming **Quill** into a **Google-free, account-free, offline-first EPUB reader** with **on-device RAG** and **runtime BYOK (Bring Your Own Key) Aira AI**.

---

## Document Index

| Document | Purpose |
| :--- | :--- |
| [ARCHITECTURE.md](./ARCHITECTURE.md) | **Read first.** Module boundaries, Room schema, DataStores, RAG pipeline, and target Google-free architecture. |
| [PHASE_1_GOOGLE_REMOVAL.md](./PHASE_1_GOOGLE_REMOVAL.md) | Systematic removal of Firebase, Google Play Services, Play Billing, user accounts, Firestore Cloud Sync, and remote Quota. |
| [PHASE_2_ON_DEVICE_AI.md](./PHASE_2_ON_DEVICE_AI.md) | Keeping on-device ONNX/FTS RAG and moving Aira's Gemini API calls in-app via Ktor with a runtime API key setting. |

---

## Target Architecture Summary

```text
+-------------------------------------------------------------------+
| :app (Compose UI, Navigation, Settings, Library, Insights, DI)    |
|  - Single permanent local profile (UserEntity / UserDao)          |
|  - Local JSON library export/import (LibraryBackupManager)        |
|  - Runtime AI API Key & model settings (AiSettingsDataStore)      |
+---------------------+----------------------+----------------------+
                      |                      |
                      v                      v
+---------------------------+  +------------------------------------+
| :reader                   |  | :aira                              |
| - Readium EPUB viewer     |  | - On-device RAG (ONNX + FTS5)      |
| - Ambient audio (Media3)  |  | - In-app Gemini REST client (Ktor) |
| - AiraPeekBar (no quota)  |  | - Ported prompts & spoiler rules   |
+-------------+-------------+  +-----------------+------------------+
              |                                  |
              +----------------+-----------------+
                               |
                               v
+-------------------------------------------------------------------+
| :database (Room + FTS) & :domain (pure Kotlin interfaces/models)  |
| - Zero Firebase, GMS, or Play Billing types                       |
+-------------------------------------------------------------------+
```

### Core Architectural Invariants
1. **Zero Google Proprietary Runtime Dependencies**: No Firebase SDKs (`auth`, `firestore`, `functions`, `crashlytics`, `analytics`), no `play-services-auth`, no `billing-ktx`, no `google-services` Gradle plugin, and no `google-services.json`.
2. **Single Local Profile (No Auth Gate)**: App launches directly from `Onboarding` (first run) to `Main` without sign-in/sign-up or destructive guest exit flows.
3. **Local-First Persistence**: Books, chapters, highlights, visuals, Aira chat history, reading sessions, and categories live in Room. Local JSON backup/restore works without accounts.
4. **On-Device RAG + Runtime BYOK AI**: EPUB text extraction, chunking, ONNX BGE embeddings (`model.onnx`), and Room FTS + cosine similarity retrieval run locally on-device. LLM & image calls use Ktor directly against the Gemini REST API with the user's runtime API key.
