# Quill Architecture

This document describes Quill's module structure, dependencies, data persistence, core runtime flows, and target Google-free architecture. **Read this document first before making any changes.**

---

## 1. Module Graph

Quill is a multi-module Android (Kotlin + Jetpack Compose) project using Gradle Version Catalog (`gradle/libs.versions.toml`), Koin for DI, Room for persistence, DataStore for preferences, WorkManager for background jobs, Readium for EPUB parsing/rendering, ONNX Runtime for on-device embeddings, and Ktor for networking.

```text
+-------------------------------------------------------------------+
| :app (Application, MainActivity, Navigation, UI, Koin DI, Workers)|
+-------+---------------+---------------+---------------+-----------+
        |               |               |               |
        v               v               v               v
    :reader           :aira          :theme         :database
    (depends on       (depends on                   (Room + FTS +
     :aira, :theme,    :database,                    kotlinx.json)
     :database,        :domain)
     :domain)
        |               |
        +-------+-------+
                |
                v
             :domain (pure contracts & shared models)
```

### Module Responsibilities

| Module | Namespace | Responsibilities |
| :--- | :--- | :--- |
| `:app` | `com.yugentech.quill` | Application entry (`QuillApp`, `MainActivity`), Compose navigation (`AppNavHost` + feature graphs), feature ViewModels/Repositories (Library, Discover/Standard Ebooks OPDS, BookDetails, Insights, Storage, Categories, Announcements, Notifications, Settings), Koin DI wiring, WorkManager setup. |
| `:reader` | `com.yugentech.quill.reader` | `ReaderActivity`, Readium navigator wrapper (`ReadiumEngine`, `ReadiumFragmentHost`, `ReadiumActionMode`), `ReaderViewModel`, `QuickViewModel`, reader settings (`ReaderDataStore`), reading sessions, ambient audio (`BackgroundSoundService` via Media3 ExoPlayer), and `AiraPeekBar`. |
| `:aira` | `com.yugentech.quill.aira` | On-device RAG indexing (`BookEmbeddingWorker`, `EpubTextExtractor`, `ChunkingStrategy`, `WordPieceTokenizer`, `EmbeddingEngine` using `model.onnx` + `tokenizer.json`), hybrid retrieval (`RagRetriever` combining SQLite FTS + cosine similarity), intent routing (`IntentDetectionRepository`), chat orchestration (`AiraChatService`, `BookChatRepository`, `GeneralChatRepository`, `QuickChatRepository`), and AI API services. |
| `:database` | `com.yugentech.quill.database` | Room `AppDatabase` (version 4), migrations (`MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4`), DAOs, Entities, `LibraryBookView`, mappers, and domain models (`Book`, `BookSource`, `Chapter`, `Category`, `UserData`, `RetrievedChunk`). |
| `:domain` | `com.yugentech.quill.domain` | Cross-module repository interfaces and shared models (`SettingsConfiguration`, plus legacy Auth/Billing/Quota interfaces being removed in Phase 1). |
| `:theme` | `com.yugentech.theme` | Material 3 expressive theme (`QuillTheme`, `SheetTheme`), dynamic theme reveal (`ThemeRevealHost`), design tokens (`spacing`, `corners`, `components`, `icons`, `elevation`), `LocaleContext`, `AiraBeam`, and `AppConstants`. |

---

## 2. Persistence Layer (`:database` & DataStores)

### Room Database (`AppDatabase`, v4)
Defined in [AppDatabase.kt](../database/src/main/java/com/yugentech/quill/database/database/AppDatabase.kt):

| Entity / View | Table | Purpose | Phase 1 Status |
| :--- | :--- | :--- | :--- |
| `BookEntity` | `books` | Library metadata, download state, reading progress (`progressPercent`, `lastChapterIndex`, `lastLocatorJson`), `spoilerLockEnabled`, `chapters`. | Keep (`isSynced` column deprecated/removed) |
| `CategoryEntity` | `user_categories` | Custom shelves and system `Shelf` category. | Keep (`isSynced` column deprecated/removed) |
| `CatalogCacheEntity` | `catalog_cache` | Cached Standard Ebooks OPDS feeds. | Keep |
| `CategoryCacheEntity` | `category_cache` | Cached OPDS subjects/categories. | Keep |
| `BookChunkEntity` | `book_chunks` | Chunked chapter text + normalized float embeddings for RAG. | Keep |
| `BookChunkFtsEntity` | `book_chunks_fts` | SQLite FTS table mirroring `book_chunks` for exact entity/keyword lookup. | Keep |
| `BookIndexingStateEntity` | `book_indexing_state` | Per-book chapter checkpointing & `isComplete` flag for `BookEmbeddingWorker`. | Keep |
| `AiraMessageEntity` | `aira_messages` | Per-book Aira chat transcript (`USER` / `AIRA`). | Keep |
| `HighlightEntity` | `highlights` | User book highlights (foreign key cascade to `books`). | Keep |
| `VisualEntity` | `visuals` | Generated scene illustrations metadata & local file path (`filesDir/visuals/`). | Keep |
| `ReadingSessionEntity` | `reading_sessions` | Timed reading sessions for Insights & streaks. | Keep |
| `UserEntity` | `users` | Local user profile (`userId`, `name`, `email`, `avatarId`). | Keep for single local profile |
| `QuotaEntity` | `quotas` | Daily query usage counter tied to Play/Firestore quota. | Remove (Phase 1) |
| `LibraryBookView` | view | Read-optimized projection for Library UI. | Keep |

### Preferences DataStores (`DatastoreModule`)
* `theme`: Theme mode, color theme, AMOLED, font family (`ThemeService`).
* `user`: Onboarding completion, haptics toggle (`UserDataStore`), notification/reminder config (`NotificationDataStore`).
* `reader`: Typography, font size, margins, line height, reader theme (`ReaderDataStore`).
* `announcements`: Seen release announcement IDs and last acknowledged version (`AnnouncementDataStore`).
* `sync`: `user_fetch_done` flag (`SyncDataStore`) — **removed in Phase 1**.
* `ai_settings` (planned in Phase 2): Runtime Gemini API key and optional model configuration.

---

## 3. Core Subsystems & Data Flows

### 3.1 Book Discovery, Import & Reading (100% Local + OPDS)
1. **Discover**: `StandardApiService` fetches OPDS feeds over Ktor (`NetworkModule`) and caches them in `CatalogDao` / `CategoryCacheDao`.
2. **Download**: `BookDetailsRepositoryImpl.startDownload` enqueues `BookDownloadWorker`, saves the EPUB to `filesDir/books/{bookId}.epub`, parses chapters/pages via `EpubParser`, updates Room, and enqueues `BookEmbeddingWorker`.
3. **Local Import**: `ImportViewModel` → `LocalBookImporter` copies user `.epub` files into `filesDir/imports/`, parses metadata/cover with Readium, inserts into `BookDao`, and enqueues `BookEmbeddingWorker`.
4. **Reader**: `ReaderActivity` hosts `ReadiumEngine` (Readium Navigator), persists reading progress & highlights in Room, tracks sessions (`ReadingSessionRepository`) for `InsightsEngine`, and plays ambient loops via `BackgroundSoundService`.

### 3.2 On-Device RAG Pipeline (`:aira`)
1. **Indexing (`BookEmbeddingWorker`)**:
   * Extracts chapters cleanly via `EpubTextExtractor` (filtering front/back-matter).
   * Splits text into ~1,500-char chunks with 250-char overlap (`ChunkingStrategy`).
   * Tokenizes with `WordPieceTokenizer` (`assets/tokenizer.json`) and computes normalized BGE embeddings using ONNX Runtime (`EmbeddingEngine` + `assets/model.onnx`).
   * Saves chunks + embeddings to `BookChunkDao` and checkpoints per chapter in `BookIndexingStateDao`.
2. **Retrieval (`RagRetriever` + `BookChatRepositoryImpl` + `QuickChatRepositoryImpl`)**:
   * Enforces `spoilerLockEnabled` (`chapterIndex <= lastChapterIndex + 1`).
   * Uses specialized retrieval strategies depending on query intent:
     * Direct full-chapter extraction (`CHAPTER_SUMMARY`, chapter-scoped `THEME_ANALYSIS` / `SIGNIFICANCE`).
     * SQLite FTS + progress-zone / recency / 20-60-20 arc sampling + BGE facet re-ranking (`CHARACTER_PROFILE`, `CHARACTER_RECENT`, `CHARACTER_ARC`).
     * FTS narrowing + multi-query vector expansion + ±1 neighbor chunk expansion (`PLOT_EVENT`, `RELATIONSHIP`, `QUOTE_LOOKUP`, general book questions).

### 3.3 AI Execution Layer (Current vs Target)
* **Current (Legacy — being replaced across Phases 1 & 2)**:
  * `:aira` services (`IntentDetectionService`, `BookChatService`, `GeneralChatService`, `QuickChatService`, `VisualizeService`) call `FirebaseFunctions` (`functions/src/`), which check `request.auth`, apply prompts, and call Gemini with a server-side key.
  * Access is gated by Firebase Auth, Play Billing `isPro`, and Firestore `QuotaService`.
* **Target (Post-Phase 1 & Phase 2)**:
  * Zero accounts, zero Firebase, zero Play Billing, zero remote quota.
  * Prompts & history sanitization live in `:aira` (ported from `functions/src/`).
  * `:aira` services call the Gemini REST API directly via Ktor using the user's runtime API key configured in Settings.

---

## 4. Navigation & Startup Flow

* **Current**: `MainActivity` waits on `authViewModel.authState.isInitializing` and `showOnboarding` → `AppNavHost` routes to `Onboarding`, `AuthGraph` (`SignIn`/`SignUp`), or `MainGraph` (`MainScreen` with `Library`, `Discover`, `Settings` tabs).
* **Target (Post-Phase 1)**: `MainActivity` waits only on `showOnboarding` (`UserDataStore`) → `AppNavHost` routes directly to `Onboarding` (first launch) or `Main` (no `AuthGraph`, no `Subscriptions` paywall).
