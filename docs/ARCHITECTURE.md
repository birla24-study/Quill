# Quill Architecture

This document describes Quill's module structure, dependencies, data persistence, core runtime flows, and target Google-free architecture. **Read this document first before making any changes.**

---

## 1. Module Graph

Quill is a multi-module Android (Kotlin + Jetpack Compose) project using Gradle Version Catalog (`gradle/libs.versions.toml`), Koin for DI, Room for persistence, DataStore for preferences, WorkManager for background jobs, Readium for EPUB parsing/rendering, and Ktor for OPDS networking.

```text
+-------------------------------------------------------------------+
| :app (Application, MainActivity, Navigation, UI, Koin DI, Workers)|
+-------+---------------+---------------+---------------------------+
        |               |               |
        v               v               v
    :reader           :theme         :database
    (depends on                      (Room +
     :theme,                         kotlinx.json)
     :database,
     :domain)
        |
        v
     :domain (pure contracts & shared models)
```

### Module Responsibilities

| Module | Namespace | Responsibilities |
| :--- | :--- | :--- |
| `:app` | `com.yugentech.quill` | Application entry (`QuillApp`, `MainActivity`), Compose navigation (`AppNavHost` + feature graphs), feature ViewModels/Repositories (Library, Discover/Standard Ebooks OPDS, BookDetails, Insights, Storage, Categories, Notifications, Settings), Koin DI wiring, WorkManager setup. |
| `:reader` | `com.yugentech.quill.reader` | `ReaderActivity`, Readium navigator wrapper (`ReadiumEngine`, `ReadiumFragmentHost`, `ReadiumActionMode`), `ReaderViewModel`, reader settings (`ReaderDataStore`), reading sessions, offline StarDict dictionary engine (`DictZipReader`, `StarDictDictionary`, `EnglishWordNormalizer`, `DictionarySheet`), and ambient audio (`BackgroundSoundService` via Media3 ExoPlayer). |
| `:database` | `com.yugentech.quill.database` | Room `AppDatabase` (version 1), DAOs, Entities, `LibraryBookView`, mappers, and domain models (`Book`, `BookSource`, `Chapter`, `Category`, `UserData`). |
| `:domain` | `com.yugentech.quill.domain` | Cross-module repository interfaces (`DictionaryRepository`) and shared models (`SettingsConfiguration`, `DictionaryEntry`). |
| `:theme` | `com.yugentech.theme` | Material 3 expressive theme (`QuillTheme`, `SheetTheme`), dynamic theme reveal (`ThemeRevealHost`), design tokens (`spacing`, `corners`, `components`, `icons`, `elevation`), `LocaleContext`, and `AppConstants`. |

---

## 2. Persistence Layer (`:database` & DataStores)

### Room Database (`AppDatabase`, v1)
Defined in [AppDatabase.kt](../database/src/main/java/com/yugentech/quill/database/database/AppDatabase.kt):

| Entity / View | Table | Purpose | Phase 1 Status |
| :--- | :--- | :--- | :--- |
| `BookEntity` | `books` | Library metadata, download state, reading progress (`progressPercent`, `lastChapterIndex`, `lastLocatorJson`), `chapters`. | Active |
| `CategoryEntity` | `user_categories` | Custom shelves and system `Shelf` category. | Active |
| `CatalogCacheEntity` | `catalog_cache` | Cached Standard Ebooks OPDS feeds. | Keep |
| `CategoryCacheEntity` | `category_cache` | Cached OPDS subjects/categories. | Keep |
| `HighlightEntity` | `highlights` | User book highlights (foreign key cascade to `books`). | Keep |
| `ReadingSessionEntity` | `reading_sessions` | Timed reading sessions for Insights & streaks. | Keep |
| `UserEntity` | `users` | Single permanent local user profile (`userId`, `name`, `email`, `avatarId`). | Active |
| `LibraryBookView` | view | Read-optimized projection for Library UI. | Keep |

### Preferences DataStores (`DatastoreModule`)
* `theme`: Theme mode, color theme, AMOLED, font family (`ThemeService`).
* `user`: Onboarding completion, haptics toggle, offline mode toggle, watched library folder URI (`UserDataStore`), notification/reminder config (`NotificationDataStore`).
* `reader`: Typography, font size, margins, line height, reader theme (`ReaderDataStore`).

---

## 3. Core Subsystems & Data Flows

### 3.1 Book Discovery, Import & Reading (100% Local + OPDS)
1. **Discover**: `StandardApiService` fetches OPDS feeds over Ktor (`NetworkModule`) and caches them in `CatalogDao` / `CategoryCacheDao`.
2. **Download**: `BookDetailsRepositoryImpl.startDownload` enqueues `BookDownloadWorker`, saves the EPUB to `filesDir/books/{bookId}.epub`, parses chapters/pages via `EpubParser`, and updates Room.
3. **Local Import**: `ImportViewModel` → `LocalBookImporter` copies user `.epub` files into `filesDir/imports/` (via file picker, `ACTION_VIEW` "Open with Quill", or SAF watched folder rescan in Settings), parses metadata/cover with Readium, and inserts into `BookDao`.
4. **Offline Mode**: `UserDataStore` (`SettingsConfiguration.offlineMode`) disables Discover feeds, maintenance checks, and `BookDownloadWorker` downloads when enabled.
5. **Shelf Display Editing**: Users can edit a book's displayed shelf title and cover image (`EditBookDisplaySheet` via long-press in `LibraryScreen`/`AllBooksScreen` or the `BookDetailsTopBar` menu); overrides update `BookEntity` (`BookDao.updateBookDisplay`) and store custom covers in `filesDir/covers/` (`CoverStorage`) without modifying the underlying `.epub` file.
6. **Reader & Offline Dictionary**: `ReaderActivity` hosts `ReadiumEngine` (Readium Navigator), persists reading progress & highlights in Room, tracks sessions (`ReadingSessionRepository`) for `InsightsEngine`, plays ambient loops via `BackgroundSoundService`, and performs instant offline StarDict lookups (`DictionaryRepositoryImpl` reading the bundled `assets/dictionaries/quill_en.{ifo,idx,dict.dz}` dictzip bundle) when holding a single word while switching the selection toolbar to Highlight for multi-word selections.

---

## 4. Navigation & Startup Flow

* **Current (Post-Phase 1)**: `MainActivity` waits only on `showOnboarding` (`UserDataStore`) → `AppNavHost` routes directly to `Onboarding` (first launch) or `Main` (no `AuthGraph`, no `Subscriptions` paywall).
