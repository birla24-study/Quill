# Phase 2: On-Device RAG + In-App Aira AI (Runtime API Key)

**Goal:** Keep Quill's 100% on-device RAG pipeline (Readium extraction, chunking, ONNX BGE embeddings, Room FTS5 + vector retrieval) and replace the 5 Firebase Cloud Functions with direct in-app Ktor calls to the Gemini REST API using a user-supplied runtime API key configured in Settings.

**Prerequisite:** Phase 1 ([PHASE_1_GOOGLE_REMOVAL.md](./PHASE_1_GOOGLE_REMOVAL.md)) must be complete.

**Status:** Implemented (in-app Gemini REST client, `AiSettingsDataStore`, Settings › AI › Set up screen with live model discovery, `AiraChatScreen` & `AiraPeekBar` API key gating, and legacy `functions/` removal).

---

## Step 2.1 — Ungate On-Device RAG & Replace `GlobalSyncManager`

The local RAG pipeline in `:aira` already runs completely offline without Google Services:
* [EpubTextExtractor.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/EpubTextExtractor.kt)
* [ChunkingStrategy.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/ChunkingStrategy.kt)
* [WordPieceTokenizer.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/WordPieceTokenizer.kt)
* [EmbeddingEngine.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/EmbeddingEngine.kt) (`assets/model.onnx` + `assets/tokenizer.json`)
* [RagRetriever.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/RagRetriever.kt)
* [BookEmbeddingWorker.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/BookEmbeddingWorker.kt)

### Changes Required
1. [BookEmbeddingWorker.kt](../aira/src/main/java/com/yugentech/quill/aira/rag/BookEmbeddingWorker.kt):
   * Remove `authRepository: AuthRepository` constructor parameter and the `if (authRepository.isGuest) return@withContext Result.success()` early exit.
   * Update [WorkerModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/WorkerModule.kt) (`workerOf(::BookEmbeddingWorker)` resolves without `AuthRepository`).
2. [AiraChatService.kt](../aira/src/main/java/com/yugentech/quill/aira/service/AiraChatService.kt):
   * Remove `authRepository: AuthRepository`. Read the reader's name directly from `userDao` (using the local profile row) for prompt personalization, or `null` if unnamed.
3. **Startup Indexing**:
   * Ensure `bookDetailsRepository.indexUnfinishedBooks()` is launched on app startup (e.g., inside `QuillApp.onCreate()` on a `SupervisorJob() + Dispatchers.IO` scope) so interrupted indexing resumes automatically.

---

## Step 2.2 — Runtime API Key Storage & Settings UI

### Storage (`AiSettingsDataStore` or `UserDataStore`)
* Store Aira configuration locally on-device (DataStore Preferences in `DatastoreModule`, or `EncryptedSharedPreferences` backed by Android Keystore if stricter at-rest key encryption is desired):
  * `geminiApiKey: String` (default `""`)
  * Optional: `chatModel: String` (default matching `CHAT_MODEL`), `liteModel: String` (default matching `LITE_MODEL`)
* Create an interface in `:domain` or `:aira` (e.g., `AiConfigProvider` with `val apiKey: Flow<String>` and `suspend fun currentApiKey(): String?`) so `:aira` reads the runtime key without depending on `:app`.
* **Security rule:** Never log the API key in `Timber` / `AiraLog` / `Ktor`.

### Settings UI (`SettingsScreen` & `AiSetupScreen`)
* Under the **AI** section in [SettingsScreen.kt](../app/src/main/java/com/yugentech/quill/ui/tabs/settingsScreen/parent/SettingsScreen.kt), added a **Set up** row (`AppScreen.AiSetup`):
  * Subtitle reflects current status (`"Configured • <chatModel>"` or `"Not set — tap to add API key"`).
  * Opens [AiSetupScreen.kt](../app/src/main/java/com/yugentech/quill/ui/config/ai/parent/AiSetupScreen.kt) (`AiSetupViewModel`):
    * Password/masked `OutlinedTextField` with paste & eye toggle for the Google AI Studio Gemini API key.
    * Automatically fetches available `generateContent` models from `GET https://generativelanguage.googleapis.com/v1beta/models` (with `x-goog-api-key` header) when a key is pasted or saved, and caches them in `AiSettingsDataStore`.
    * Expressive grouped model selection lists for **Chat model** and **Fast model (intent & quick actions)**.
* **When No Key Is Set**:
  * `AiraUiState` and `QuickUiState` expose `hasApiKey: Boolean` (observed from `AiConfigProvider`).
  * `AiraEmptyState` (in `AiraChatScreen`) and `PeekResponseArea` (in `AiraPeekBar`) show a clean prompt/action to add the Gemini API key in **Settings › AI › Set up**.

---

## Step 2.3 — Port Prompts & Models from `functions/src/` into `:aira`

Port the existing server-side prompt logic verbatim so Aira's behavior, grounding, and spoiler protection remain identical:

| Source (`functions/src/`) | Target (`aira/src/main/java/com/yugentech/quill/aira/`) | Contents |
| :--- | :--- | :--- |
| `core/models.ts` | `api/GeminiModels.kt` | Model IDs (`CHAT_MODEL`, `LITE_MODEL`, `IMAGE_MODEL`) and per-endpoint `thinkingLevel` / `maxOutputTokens` settings. |
| `ai/prompts/aira.ts` | `prompts/AiraPrompts.kt` | `ReaderContext`, `spoilerRule`, `SCOPE_RULE`, `buildChatPrompt`, `cleanPassages`, `trimClosingQuestion`. |
| `ai/intent/detectIntent.ts` | `prompts/IntentPrompts.kt` | `buildRouterPrompt(...)`. |
| `ai/chat/bookChat.ts` | `prompts/BookChatPrompts.kt` | `INTENT_TASKS`, `GENERIC_TASK`, `CONFLICT_RULE`, `ATTRIBUTION_RULE`, `buildSystemPrompt`, `buildUserMessage`. |
| `ai/chat/generalChat.ts` | `prompts/GeneralChatPrompts.kt` | `generalChat` task prompt & `buildUserMessage`. |
| `ai/chat/quickChat.ts` | `prompts/QuickChatPrompts.kt` | `ACTION_PROMPTS` map for all 9 `QuickChatType` actions + `quickRules`. |
| `ai/image/visualizeScene.ts` | `prompts/VisualizePrompts.kt` | Painterly scene generation prompt. |

* Note: Check `CHAT_MODEL` / `LITE_MODEL` IDs against current Gemini REST API model availability before finalizing defaults (in `functions/src/core/models.ts`, these were `"gemini-3.8-flash"` and `"gemini-3.5-flash-lite"`, and in `visualizeScene.ts`, `"gemini-2.5-flash-image"`). Make defaults easy to override in one place.

---

## Step 2.4 — Implement In-App Gemini REST Client via Ktor

### Dependencies (`aira/build.gradle.kts`)
* Add Ktor client dependencies (`ktor-client-core`, `ktor-client-content-negotiation`, `ktor-serialization-kotlinx-json`) and `kotlinx-serialization-json`, plus `kotlin-serialization` plugin to `:aira`.
* Inject the `HttpClient` from `NetworkModule` (increase `requestTimeoutMillis` / `socketTimeoutMillis` to `120_000L` for `visualizeScene`, or configure per-request timeout in Ktor `timeout { requestTimeoutMillis = 120_000 }`).

### Gemini REST API Contract
* **Endpoint**:
  `POST https://generativelanguage.googleapis.com/v1beta/models/{model}:generateContent`
* **Headers**:
  `x-goog-api-key: <user_runtime_key>`
  `Content-Type: application/json`
* **Request Body (`@Serializable` DTOs)**:
  * `contents`: list of `{ role: "user" | "model", parts: [{ text: ... }] }` (using `cleanHistory` + `trimClosingQuestion`)
  * `system_instruction`: `{ parts: [{ text: systemPrompt }] }` (omit for `detectIntent` & `visualizeScene` where prompt is in `contents`)
  * `safetySettings`: `HARM_CATEGORY_HARASSMENT`, `HARM_CATEGORY_HATE_SPEECH`, `HARM_CATEGORY_SEXUALLY_EXPLICIT`, `HARM_CATEGORY_DANGEROUS_CONTENT` → `BLOCK_ONLY_HIGH`
  * `generationConfig`:
    * `maxOutputTokens`
    * `thinkingConfig: { thinkingLevel }` (where supported by the selected model)
    * `responseMimeType: "application/json"` (for `detectIntent`)
    * For `visualizeScene`: `responseModalities: ["TEXT", "IMAGE"]`, `imageConfig: { aspectRatio: "3:4" }`
* **Response Parsing & Error Mapping (`AiraErrors.kt`)**:
  * Check `promptFeedback.blockReason` and `candidates[0].finishReason` against `BLOCK_REASONS` (`SAFETY`, `PROHIBITED_CONTENT`, `BLOCKLIST`, `SPII`, `IMAGE_SAFETY`, `IMAGE_PROHIBITED_CONTENT`) → map to `AiraStrings.get(R.string.airachat_blocked)`.
  * Check `finishReason == "MAX_TOKENS"` when text is empty → map to `"The answer was too long. Please try asking for a summary."`.
  * Map HTTP `401` / `403` → clear "Invalid or unauthorized API key" message.
  * Map HTTP `429` → rate-limit / quota exceeded message (from the user's own Gemini key).
  * For `visualizeScene`: extract `inlineData.data` (`imageBase64`) and `inlineData.mimeType`; if missing without a block reason, emit the "not enough visual detail" message (`airachat_image_no_detail`).

### Refactor the 5 Services in `:aira`
Update each service to call `GeminiApiClient` instead of `FirebaseFunctions`:
1. [IntentDetectionService.kt](../aira/src/main/java/com/yugentech/quill/aira/intent/service/IntentDetectionService.kt)
2. [BookChatService.kt](../aira/src/main/java/com/yugentech/quill/aira/chat/bookChat/service/BookChatService.kt)
3. [GeneralChatService.kt](../aira/src/main/java/com/yugentech/quill/aira/chat/generalChat/service/GeneralChatService.kt)
4. [QuickChatService.kt](../aira/src/main/java/com/yugentech/quill/aira/chat/quickChat/service/QuickChatService.kt)
5. [VisualizeService.kt](../aira/src/main/java/com/yugentech/quill/aira/chat/quickChat/service/VisualizeService.kt)

Update [QuickChatRepositoryImpl.kt](../aira/src/main/java/com/yugentech/quill/aira/chat/quickChat/repository/QuickChatRepositoryImpl.kt) to remove `FirebaseFunctionsException` and catch the new typed `GeminiApiException` instead.

*(Optional Enhancement):* Once basic `generateContent` works, `BookChatService` / `GeneralChatService` can optionally switch to `:streamGenerateContent?alt=sse` via Ktor for real token-by-token streaming in `AiraChatScreen` and `AiraPeekBar`.

---

## Step 2.5 — Final Cleanup & End-to-End Verification

1. **Delete Legacy Firebase Backend**:
   * Remove `functions/`, `firebase.json`, and `.firebaserc` once all prompts and behaviors are verified in-app.
2. **Automated Verification**:
   * `./gradlew assembleDebug`
   * `./gradlew testDebugUnitTest`
   * Add unit tests in `:aira` covering:
     * `AiraPrompts` (`spoilerRule`, `trimClosingQuestion`, `cleanHistory`)
     * `IntentDetectionRepository` JSON parsing
     * `GeminiApiClient` error mapping (`401`/`403`, `429`, safety blocks, missing `inlineData`) using Ktor `MockEngine` (or mocked responses).
3. **Manual E2E Checklist**:
   * Fresh install → Onboarding → Main (no login screen).
   * Download or import an EPUB → verify `BookEmbeddingWorker` runs and completes without any account.
   * Open Aira without an API key → verify clean "Add API key in Settings" prompt.
   * Add Gemini API key in Settings → verify `AiraChatScreen` (Book + General), Reader `AiraPeekBar` chips, and `VisualizeThis` image generation all succeed and persist locally.
