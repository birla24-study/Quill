# Phase 3: Remove Aira & AI Features (Minimal Reader)

**Status:** Complete

**Goal:** Completely remove Aira AI, the `:aira` module, on-device ONNX/FTS RAG indexing, Gemini REST calls, AI Visuals, and all AI-related settings/onboarding/UI so Quill becomes a pure, minimal, offline-first EPUB reader.

**Fresh-Start Assumption:** No Room schema migration (`MIGRATION_5_6`) is required. Uninstall or clear app data after applying the database changes (or rely on `fallbackToDestructiveMigration(true)`).

**Execution Order:** Complete Steps 3.1 → 3.6 in order, then run the verification gate in Step 3.7.

---

## Step 3.1 — Remove `:aira` Module, Dependencies, Assets & `:domain` AI Contract

### Delete
* `aira/` directory completely (removes `model.onnx` ~33 MB, `tokenizer.json`, RAG pipeline, Gemini Ktor client, prompts, and unit tests).
* [domain/src/main/java/com/yugentech/quill/domain/ai/AiConfigProvider.kt](../domain/src/main/java/com/yugentech/quill/domain/ai/AiConfigProvider.kt) (and empty `ai/` directory).

### Modify
* [settings.gradle.kts](../settings.gradle.kts):
  * Remove `include(":aira")`.
* [app/build.gradle.kts](../app/build.gradle.kts):
  * Remove `implementation(project(":aira"))`.
  * Keep Ktor & `kotlinx-serialization-json` (still used by `StandardApiService` for Standard Ebooks OPDS feeds).
* [reader/build.gradle.kts](../reader/build.gradle.kts):
  * Remove `implementation(project(":aira"))`.
* [gradle/libs.versions.toml](../gradle/libs.versions.toml):
  * Remove `onnxruntimeAndroid` version and `onnxruntime-android` library entry.
* [app/proguard-rules.pro](../app/proguard-rules.pro):
  * Remove the `ai.onnxruntime.**` `-keep` / `-dontwarn` rules.

---

## Step 3.2 — Strip Aira from `:reader`

### Delete
* `reader/src/main/java/com/yugentech/quill/reader/viewmodel/quick/` (`QuickViewModel.kt`, `QuickUiState.kt`)
* `reader/src/main/java/com/yugentech/quill/reader/ui/components/aira/` (`AiraPeekBar.kt` and all files in `components/`)
* [reader/src/main/java/com/yugentech/quill/reader/ui/components/overlay/components/AskAiraButton.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/overlay/components/AskAiraButton.kt)
* `reader/src/main/java/com/yugentech/quill/reader/ui/common/components/ThinkingIndicator.kt`
* `reader/src/main/java/com/yugentech/quill/reader/ui/common/components/TypewriterText.kt`
* `reader/src/main/java/com/yugentech/quill/reader/ui/common/components/LongPressToCopy.kt` (unused)
* `reader/src/main/res/drawable/pneutral.xml`

### Modify
* [ReaderBookRepository.kt](../reader/src/main/java/com/yugentech/quill/reader/repository/book/ReaderBookRepository.kt) & [ReaderBookRepositoryImpl.kt](../reader/src/main/java/com/yugentech/quill/reader/repository/book/ReaderBookRepositoryImpl.kt):
  * Remove `BookIndexingStateDao` constructor dependency and `observeIsReady(bookId)`.
* [ReaderAction.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/overlay/ReaderAction.kt):
  * Remove `QuickPrompt` import and `OnAskAiraClick`, `OnAiraDismiss`, `OnStopGeneration`, `OnClearSelection`, `OnAiraSend`, `OnQuickAction`.
* [ReaderOverlayState.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/overlay/ReaderOverlayState.kt):
  * Remove `currentChapterIndex`, `selectedText`, and `selectedTextLocator` (only used by `AiraPeekBar`).
* [ReaderMenuOverlay.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/overlay/ReaderMenuOverlay.kt):
  * Remove `showAiraPeek`, `airaUiState`, `AiraPeekBar`, and `AskAiraButton`.
* [ReaderScreenState.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/parent/ReaderScreenState.kt):
  * Remove `showAiraPeek`, `selectedText`, `selectedTextLocator`, `currentChapterIndex`, `showAira(...)`, and `dismissAira()`.
  * Simplify `toggleMenu()` to `isMenuVisible = !isMenuVisible`.
* [ReaderScreen.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/parent/ReaderScreen.kt):
  * Remove `QuickViewModel`, `airaUiState`, `isReady`, `isAiraReady`, `onAskAira`, `showAiraPeek`, and Aira branches in `ReaderMenuOverlay`'s `onAction`.
* [ReadiumEngine.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/engine/ReadiumEngine.kt), [ReadiumFragmentHost.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/engine/ReadiumFragmentHost.kt), [ReadiumWrapperView.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/engine/ReadiumWrapperView.kt), [ReadiumActionMode.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/engine/ReadiumActionMode.kt):
  * Remove `isAiraReady`, `onAskAira`, and the `ASKAIRA` branch.
* [SelectionToolbar.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/components/engine/SelectionToolbar.kt):
  * Remove `isAiraReady`, `onAskAira`, and `AiraBadge()`, leaving **Highlight**, **Copy**, and **Share**.
* `reader/src/main/res/values*/strings.xml`:
  * Remove unused Aira/peek strings (`reader_ask_aira`, `reader_processing_selection`, `reader_stopped`, etc.).

---

## Step 3.3 — Clean `:database` Schema (Fresh Start, No Migration)

### Delete
* Entities:
  * `database/src/main/java/com/yugentech/quill/database/entity/AiraMessageEntity.kt`
  * `database/src/main/java/com/yugentech/quill/database/entity/BookChunkEntity.kt`
  * `database/src/main/java/com/yugentech/quill/database/entity/BookChunkFtsEntity.kt`
  * `database/src/main/java/com/yugentech/quill/database/entity/BookIndexingStateEntity.kt`
  * `database/src/main/java/com/yugentech/quill/database/entity/VisualEntity.kt`
* DAOs:
  * `database/src/main/java/com/yugentech/quill/database/dao/AiraMessageDao.kt`
  * `database/src/main/java/com/yugentech/quill/database/dao/BookChunkDao.kt`
  * `database/src/main/java/com/yugentech/quill/database/dao/BookIndexingStateDao.kt`
  * `database/src/main/java/com/yugentech/quill/database/dao/VisualDao.kt`
* Models:
  * `database/src/main/java/com/yugentech/quill/database/model/RetrievedChunk.kt`

### Modify
* [AppDatabase.kt](../database/src/main/java/com/yugentech/quill/database/database/AppDatabase.kt):
  * Remove the 5 entities and 4 DAOs from `@Database` and abstract methods.
* [RoomConverters.kt](../database/src/main/java/com/yugentech/quill/database/converter/RoomConverters.kt):
  * Remove `RetrievedChunk` import, `fromRetrievedChunkList`, and `toRetrievedChunkList`.
* [BookEntity.kt](../database/src/main/java/com/yugentech/quill/database/entity/BookEntity.kt):
  * Remove `spoilerLockEnabled`.
* [BookDao.kt](../database/src/main/java/com/yugentech/quill/database/dao/BookDao.kt):
  * Remove `getUnindexedDownloadedBooks()` and `updateSpoilerLock(...)`.
  * Simplify `getBookStorageBreakdown()` to query only `books.id` and `books.fileSizeBytes` (remove `book_chunks` and `aira_messages` joins), or return `0L` for removed fields.
* [BookStorageBreakdown.kt](../database/src/main/java/com/yugentech/quill/database/model/BookStorageBreakdown.kt):
  * Simplify to `bookId` + `fileSizeBytes` (`totalBytes = fileSizeBytes`).

---

## Step 3.4 — Clean `:theme` AI Effects & Constants

### Delete
* [theme/src/main/java/com/yugentech/theme/effects/AiraBeam.kt](../theme/src/main/java/com/yugentech/theme/effects/AiraBeam.kt)
* `theme/src/main/java/com/ismnoiet/borderbeam/` (entire package — only used by `AiraBeam`)
* Verify if `WindSongFont` (`theme/src/main/res/font/windsong.ttf` and `AppFont.kt`) has any remaining callers after Step 3.5; if none, remove it too.

### Modify
* [AppConstants.kt](../theme/src/main/java/com/yugentech/theme/tokens/AppConstants.kt):
  * Remove `ASKAIRA`.
  * Update `SHARE_MESSAGE` to remove `"AI"` (e.g., `"Check out Quill, a modern EPUB reader app\n$PLAY_STORE_URL"`).
* [LocaleContext.kt](../theme/src/main/java/com/yugentech/theme/locale/LocaleContext.kt):
  * Update comment mentioning Aira.

---

## Step 3.5 — Clean `:app` DI, Workers, Repositories, Backup & Insights

### Delete
* [app/src/main/java/com/yugentech/quill/di/modules/shared/AiraModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/shared/AiraModule.kt)
* [app/src/main/java/com/yugentech/quill/ai/AiSettingsDataStore.kt](../app/src/main/java/com/yugentech/quill/ai/AiSettingsDataStore.kt) (and empty `ai/` directory)

### Modify
* [QuillApp.kt](../app/src/main/java/com/yugentech/quill/di/QuillApp.kt):
  * Remove `AiraStrings.init(...)`, `airaModule`, and `BookDetailsRepository.indexUnfinishedBooks()` launch.
* [DatabaseModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/DatabaseModule.kt):
  * Remove `airaMessageDao()`, `bookChunkDao()`, `bookIndexingStateDao()`, and `visualDao()` bindings.
* [DatastoreModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/DatastoreModule.kt):
  * Remove `aiSettingsDataStore` (`named("ai_settings")`).
* [WorkerModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/WorkerModule.kt):
  * Remove `BookEmbeddingWorker` registration.
* [ReaderModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/shared/ReaderModule.kt):
  * Remove `indexingStateDao` from `ReaderBookRepositoryImpl`, and remove `QuickViewModel`.
* [BookDetailsModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/shared/BookDetailsModule.kt):
  * Remove `indexingStateDao` from `BookDetailsRepositoryImpl`, and remove `AiraViewModel` and `VisualsViewModel`.
* [SettingsModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/config/SettingsModule.kt):
  * Remove `aiConfigProvider` from `SettingsViewModel`, and remove `AiSetupViewModel`.
* [InsightsModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/books/InsightsModule.kt):
  * Remove `airaMessageDao` and `visualDao` from `InsightsRepositoryImpl`.
* [BookDownloadWorker.kt](../app/src/main/java/com/yugentech/quill/bookDetails/worker/BookDownloadWorker.kt) & [ImportViewModel.kt](../app/src/main/java/com/yugentech/quill/library/viewmodel/ImportViewModel.kt):
  * Remove `BookEmbeddingWorker.enqueue(...)`.
* [BookDetailsRepository.kt](../app/src/main/java/com/yugentech/quill/bookDetails/repository/BookDetailsRepository.kt) & [BookDetailsRepositoryImpl.kt](../app/src/main/java/com/yugentech/quill/bookDetails/repository/BookDetailsRepositoryImpl.kt):
  * Remove `indexingStateDao`, `BookEmbeddingWorker` cancel/enqueue calls, `observeIsReady`, `isSpoilerLockEnabled`, `setSpoilerLock`, `indexUnfinishedBooks`, and `isIndexingQueued`.
* [StorageViewModel.kt](../app/src/main/java/com/yugentech/quill/storage/viewmodel/StorageViewModel.kt):
  * Sum `breakdown.fileSizeBytes` for `appStorageUsedBytes` (no `chunksBytes` / `messagesBytes`).
* [GuestBackupManager.kt](../app/src/main/java/com/yugentech/quill/auth/guest/GuestBackupManager.kt):
  * Remove `"spoilerLockEnabled"` export and import lines.
* [InsightsRepository.kt](../app/src/main/java/com/yugentech/quill/insights/repository/InsightsRepository.kt), [InsightsRepositoryImpl.kt](../app/src/main/java/com/yugentech/quill/insights/repository/InsightsRepositoryImpl.kt), [InsightsViewModel.kt](../app/src/main/java/com/yugentech/quill/insights/viewmodel/InsightsViewModel.kt), [InsightsReport.kt](../app/src/main/java/com/yugentech/quill/insights/engine/InsightsReport.kt), [InsightsEngine.kt](../app/src/main/java/com/yugentech/quill/insights/engine/InsightsEngine.kt), and [InsightsEngineTest.kt](../app/src/test/java/com/yugentech/quill/insights/InsightsEngineTest.kt):
  * Remove `AiraMessageDao`, `VisualDao`, `AiraData`, `AiraStats`, `visuals`, `totalQuestions`, and `questionsPerBook`.

---

## Step 3.6 — Clean `:app` UI, Navigation, Resources & Docs

### Delete
* `app/src/main/java/com/yugentech/quill/ui/book/airaChat/` (entire package)
* `app/src/main/java/com/yugentech/quill/ui/book/visuals/` (entire package)
* `app/src/main/java/com/yugentech/quill/ui/about/aira/` (entire package)
* `app/src/main/java/com/yugentech/quill/ui/config/ai/` (entire package)
* `app/src/main/java/com/yugentech/quill/ui/info/indexing/` (entire package)
* `app/src/main/java/com/yugentech/quill/ui/info/insights/components/AiraCard.kt`
* `app/src/main/java/com/yugentech/quill/ui/access/common/components/AiraScene.kt`
* `app/src/main/java/com/yugentech/quill/ui/access/common/components/FeatureHighlights.kt`
* `app/src/main/java/com/yugentech/quill/ui/access/common/components/ProFeaturesSection.kt`
* `app/src/main/java/com/yugentech/quill/ui/common/components/FloatingActionButton.kt` (unused Aira FAB; keep `CapabilityItem.kt` as it is used by `moreApps`)
* Drawables: `app/src/main/res/drawable/aira_*.xml`, `pexplaining.xml`, `preading.xml`, `psmile_calm.xml`

### Modify
* [AppScreen.kt](../app/src/main/java/com/yugentech/quill/navigation/screen/AppScreen.kt):
  * Remove `Aira`, `Queue`, `AboutAira`, `AiSetup`, `VisualsScreen`.
* [BookFeatureGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/BookFeatureGraph.kt):
  * Remove `VisualsScreen` and `Aira` routes; remove `airaEnabled`, `onAiraClick`, and `onVisualsClick` from `BookDetailsScreen`.
* [SettingsGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/SettingsGraph.kt):
  * Remove `Queue` and `AiSetup` routes.
* [AboutGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/AboutGraph.kt):
  * Remove `AboutAira` route.
* [AccountGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/AccountGraph.kt):
  * Remove `showAira = true` argument from `InsightsScreen`.
* [MainGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/MainGraph.kt) & [MainScreen.kt](../app/src/main/java/com/yugentech/quill/ui/main/parent/MainScreen.kt):
  * Remove `IndexingViewModel`, `isIndexingActive`, `onAiraSettings`, `onAiSetup`, and `onViewIndexingQueue`.
* [SettingsViewModel.kt](../app/src/main/java/com/yugentech/quill/ui/tabs/settingsScreen/viewmodel/SettingsViewModel.kt) & [SettingsScreen.kt](../app/src/main/java/com/yugentech/quill/ui/tabs/settingsScreen/parent/SettingsScreen.kt):
  * Remove `AiConfigProvider`, `hasApiKey`, `chatModel`, and the entire **AI** `SectionHeader` + its items (`Meet Aira`, `AI Setup`, `Indexing Queue`).
* [BookDetailsScreen.kt](../app/src/main/java/com/yugentech/quill/ui/book/bookDetails/parent/BookDetailsScreen.kt) & [BookDetailsTopBar.kt](../app/src/main/java/com/yugentech/quill/ui/book/bookDetails/components/BookDetailsTopBar.kt):
  * Remove `airaEnabled`, `onAiraClick`, `onVisualsClick`, and the **Visuals** dropdown item.
* [InsightsScreen.kt](../app/src/main/java/com/yugentech/quill/ui/info/insights/parent/InsightsScreen.kt) & [HighlightsCard.kt](../app/src/main/java/com/yugentech/quill/ui/info/insights/components/HighlightsCard.kt):
  * Remove `showAira`, `AiraCard`, and the `visuals` counter tile in `HighlightsCard`.
* [OnboardingContent.kt](../app/src/main/java/com/yugentech/quill/ui/access/onboarding/components/OnboardingContent.kt):
  * Remove `Scene.Aira` (leaving 3 onboarding scenes: `FirstLine`, `Library`, `Habit`).
* [LicensesContent.kt](../app/src/main/java/com/yugentech/quill/ui/about/attributions/components/LicensesContent.kt):
  * Remove the `ONNX Runtime` attribution entry.
* [WhatsNewScreen.kt](../app/src/main/java/com/yugentech/quill/ui/about/whatsNew/parent/WhatsNewScreen.kt):
  * Optionally remove or trim Aira items from release notes.
* `app/src/main/res/values*/strings.xml`:
  * Remove unused Aira, AI Setup, Visuals, Indexing Queue, and onboarding-Aira strings.
* Update [AGENTS.md](../AGENTS.md), [docs/README.md](./README.md), and [docs/ARCHITECTURE.md](./ARCHITECTURE.md) to match the minimal-reader architecture.

---

## Step 3.7 — Verification Gate

1. Confirm zero remaining references to Aira / ONNX / Gemini across source modules:
   ```bash
   grep -rn -i -E "aira|onnxruntime|gemini|BookChunk|BookIndexingState|VisualEntity" app/ reader/ database/ domain/ theme/
   ```
2. Build and run unit tests:
   ```bash
   ./gradlew assembleDebug testDebugUnitTest
   ```
3. Uninstall existing app (fresh DB install) and smoke-test:
   * Onboarding (3 slides) → Library & Discover (Standard Ebooks OPDS) → Download/Import EPUB → Reader (Readium, highlights, copy, share, ambient sound, settings) → Insights → Storage → Backup export/import.
