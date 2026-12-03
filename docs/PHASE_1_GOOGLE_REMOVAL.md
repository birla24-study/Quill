# Phase 1: Remove Accounts & Google Services Dependencies

**Status:** Completed (Steps 1.1 → 1.6 verified with `./gradlew assembleDebug testDebugUnitTest` and zero-match grep gate).

**Goal:** Systematically strip all Google Play Services, Firebase SDKs, Play Billing, user accounts, Firestore Cloud Sync, and remote Quota dependencies so the app compiles, boots, and functions cleanly offline without `google-services.json` or Google Play.

**Execution Order:** Complete Steps 1.1 → 1.6 in order. Verify compilation after Step 1.5 and run full debug build + unit tests at Step 1.6.

---

## Step 1.1 — Gradle, Plugins, Manifest, ProGuard & Crashlytics

### Files to Modify / Delete
* [gradle/libs.versions.toml](../gradle/libs.versions.toml):
  * Remove version entries & library aliases for:
    * `firebaseBom`, `firebaseFunctionsKtx`, `firebaseAuthKtx`, `firebaseFirestoreKtx`, `firebaseCrashlytics`, `firebaseAnalytics`
    * `playServicesAuth` (`com.google.android.gms:play-services-auth`)
    * `billingKtx` (`com.android.billingclient:billing-ktx`)
  * Remove plugins: `google-services`, `firebase-crashlytics`.
* [build.gradle.kts](../build.gradle.kts):
  * Remove `alias(libs.plugins.google.services)` and `alias(libs.plugins.firebase.crashlytics)`.
* [app/build.gradle.kts](../app/build.gradle.kts):
  * Remove `google-services` and `firebase-crashlytics` plugins.
  * Remove `CrashlyticsExtension { mappingFileUploadEnabled = true }` block in `release`.
  * Remove `WEB_CLIENT_ID` `local.properties` lookup and `buildConfigField("String", "WEB_CLIENT_ID", ...)` (remove unused `FileInputStream`/`Properties` imports if no longer needed).
  * Remove dependencies: `firebase.functions.ktx`, `firebase.bom`, `firebase.auth.ktx`, `firebase.firestore.ktx`, `firebase.crashlytics`, `firebase.analytics`, `play.services.auth`, `billing.ktx`.
* [domain/build.gradle.kts](../domain/build.gradle.kts):
  * Remove `libs.firebase.auth.ktx` and `libs.billing.ktx`.
* [aira/build.gradle.kts](../aira/build.gradle.kts):
  * Remove `libs.firebase.functions.ktx` (replaced by Ktor in Phase 2; temporary stub or interface preparation allowed during Phase 1).
* [app/src/main/AndroidManifest.xml](../app/src/main/AndroidManifest.xml):
  * Remove `<uses-permission android:name="com.android.vending.BILLING" />`.
  * Remove `<uses-permission android:name="com.google.android.gms.permission.AD_ID" tools:node="remove" />`.
* [app/proguard-rules.pro](../app/proguard-rules.pro):
  * Remove `-keep class com.google.firebase.**` / `-dontwarn com.google.firebase.**` and `-keep class com.google.android.gms.**` / `-dontwarn com.google.android.gms.**`.
* [app/src/main/java/com/yugentech/quill/utils/ReleaseTree.kt](../app/src/main/java/com/yugentech/quill/utils/ReleaseTree.kt):
  * Remove `FirebaseCrashlytics`. Replace with a clean no-op (or local `android.util.Log` error-level tree).
* [app/src/main/res/xml/data_extraction_rules.xml](../app/src/main/res/xml/data_extraction_rules.xml):
  * Review/update comments and rules if Android Auto Backup / device transfer should be allowed now that cloud sync is gone.

---

## Step 1.2 — Replace Auth & Guest Mode with a Single Permanent Local Profile

Currently `AuthRepository` mixes Firebase Auth + Google One Tap + a temporary `GuestSession` (which wipes the local library when exited). Replace this with a single permanent local profile.

### `:domain` Changes
* Delete or replace:
  * `domain/src/main/java/com/yugentech/quill/domain/AuthRepository.kt` (imports `FirebaseUser`)
  * `domain/src/main/java/com/yugentech/quill/domain/AuthResult.kt`
  * `domain/src/main/java/com/yugentech/quill/domain/AuthUser.kt`
* Keep `SettingsConfiguration.kt` in `:domain`.

### `:app` Auth / User Changes
* **Delete** Firebase/Google Auth files:
  * `app/src/main/java/com/yugentech/quill/di/modules/core/FirebaseModule.kt`
  * `app/src/main/java/com/yugentech/quill/auth/service/AuthService.kt`
  * `app/src/main/java/com/yugentech/quill/auth/repository/AuthRepositoryImpl.kt`
  * `app/src/main/java/com/yugentech/quill/auth/mapper/AuthErrorMapper.kt`
  * `app/src/main/java/com/yugentech/quill/auth/state/AuthState.kt`
  * `app/src/main/java/com/yugentech/quill/auth/viewmodel/AuthViewModel.kt`
  * `app/src/main/java/com/yugentech/quill/auth/guest/GuestSession.kt`
  * `app/src/main/java/com/yugentech/quill/auth/guest/GuestDataManager.kt`
  * `app/src/main/java/com/yugentech/quill/user/service/UserService.kt`
  * `app/src/main/java/com/yugentech/quill/user/service/SyncDataStore.kt`
  * `app/src/main/java/com/yugentech/quill/user/result/UserResult.kt`
* **Delete** Auth UI & Nav screens:
  * `app/src/main/java/com/yugentech/quill/navigation/navgraph/AuthGraph.kt`
  * `app/src/main/java/com/yugentech/quill/ui/access/signIn/...`
  * `app/src/main/java/com/yugentech/quill/ui/access/signUp/...`
  * `app/src/main/java/com/yugentech/quill/ui/main/components/LogoutConfirmationDialog.kt`
  * `app/src/main/java/com/yugentech/quill/ui/tabs/settingsScreen/components/dialogs/GuestDialogs.kt` (split/keep `BackupResultDialog` for local backup, drop `ExitGuestDialog`)
  * `app/src/main/java/com/yugentech/quill/ui/access/common/components/` (remove sign-in/sign-up only widgets like `AuthLinks.kt`, `AuthOptionButtons.kt`, `AuthScaffold.kt`, `AppTextField.kt`, `AnimatedEyeIcon.kt`, `FormValidator.kt`; keep components shared by Onboarding / Meet Aira such as `OnboardingBackdrop.kt`, `AiraScene.kt`, `FeatureHighlights.kt`).
* **Keep & Simplify Local Profile (`UserRepositoryImpl`, `UserViewModel`)**:
  * Use a fixed local profile ID (e.g., `LOCAL_USER_ID = "local_user"` — or adopt any existing single row in `users` table on first run so existing users upgrading don't lose their name/avatar).
  * `UserRepositoryImpl` reads/writes solely to `UserDao` (Room). Ensure a default `UserData(userId = LOCAL_USER_ID, name = null, email = null, avatarId = (1..27).random())` is created if the `users` table is empty.
* **Keep Local Backup (`GuestBackupManager` & `GuestBackupViewModel`)**:
  * Rename or refactor to remove `authRepository` / `cloudSyncRepository` / `isGuest` parameters. Export and import directly against the local Room database and `LOCAL_USER_ID`.

---

## Step 1.3 — Remove Firestore Cloud Sync

* **Delete**:
  * `app/src/main/java/com/yugentech/quill/di/modules/core/CloudModule.kt`
  * `app/src/main/java/com/yugentech/quill/cloud/service/CloudSyncService.kt`
  * `app/src/main/java/com/yugentech/quill/cloud/repository/CloudSyncRepository.kt`
  * `app/src/main/java/com/yugentech/quill/cloud/repository/CloudSyncRepositoryImpl.kt`
  * `app/src/main/java/com/yugentech/quill/cloud/worker/SyncWorker.kt`
* **Update Call Sites & DI**:
  * [WorkerModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/WorkerModule.kt): remove `SyncWorker` registration.
  * [BookDetailsModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/shared/BookDetailsModule.kt) & [BookDetailsRepositoryImpl.kt](../app/src/main/java/com/yugentech/quill/bookDetails/repository/BookDetailsRepositoryImpl.kt): remove `cloudSyncRepository` parameter and all `scheduleBackgroundSync()` / `deleteBookFromCloud()` calls.
  * [CategoryModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/config/CategoryModule.kt) & [CategoryRepositoryImpl.kt](../app/src/main/java/com/yugentech/quill/category/repository/CategoryRepositoryImpl.kt): remove `cloudSyncRepository` parameter and all `scheduleBackgroundSync()` / `deleteCategoryFromCloud()` calls.
  * [DatastoreModule.kt](../app/src/main/java/com/yugentech/quill/di/modules/core/DatastoreModule.kt): remove `syncDataStore` provider.
  * [QuillApp.kt](../app/src/main/java/com/yugentech/quill/di/QuillApp.kt): remove `firebaseModule`, `cloudModule`, `authModule` (or slimmed `userModule`).

---

## Step 1.4 — Remove Google Play Billing, Pro Gating & Remote Quota

### `:domain`
* Delete `BillingRepository.kt`, `BillingEvent.kt`, and `QuotaRepository.kt`.

### `:app` & `:reader`
* **Delete Billing & Quota packages**:
  * `app/src/main/java/com/yugentech/quill/di/modules/access/BillingModule.kt`
  * `app/src/main/java/com/yugentech/quill/billing/...` (`Offers`, `ProductIds`, `BillingService`, `BillingRepositoryImpl`, `SubscriptionViewModel`)
  * `app/src/main/java/com/yugentech/quill/quota/...` (`QuotaService`, `QuotaRepositoryImpl`, `QuotaLimits`, `QuotaData`, `QuotaFields`, `QuotaClock`, `GlobalSyncManager`)
  * `app/src/main/java/com/yugentech/quill/ui/access/subscriptions/...`
  * `app/src/main/java/com/yugentech/quill/ui/access/guestAira/...`
  * `app/src/main/java/com/yugentech/quill/ui/book/airaChat/components/QuotaLimitBar.kt`
  * `reader/src/main/java/com/yugentech/quill/reader/ui/components/aira/components/QuotaLimitBar.kt`
* **Update Remaining Components**:
  * [MainActivity.kt](../app/src/main/java/com/yugentech/quill/MainActivity.kt): remove `BillingRepository` import and `onResume()` `refreshPurchases()` call.
  * [AboutViewModel.kt](../app/src/main/java/com/yugentech/quill/ui/about/about/viewmodel/AboutViewModel.kt), [AboutScreen.kt](../app/src/main/java/com/yugentech/quill/ui/about/about/parent/AboutScreen.kt), [DonationDialog.kt](../app/src/main/java/com/yugentech/quill/ui/about/about/components/DonationDialog.kt), [AboutGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/AboutGraph.kt):
    * Remove Play Billing coffee/lunch tip flows (`BillingEvent`, `buyCoffee`, `buyLunch`) while keeping the external Ko-fi donation option (`AppConstants.KOFI_URL`).
  * [AiraViewModel.kt](../app/src/main/java/com/yugentech/quill/ui/book/airaChat/viewmodel/AiraViewModel.kt), [AiraUiState.kt](../app/src/main/java/com/yugentech/quill/ui/book/airaChat/state/AiraUiState.kt), [AiraChatScreen.kt](../app/src/main/java/com/yugentech/quill/ui/book/airaChat/parent/AiraChatScreen.kt):
    * Remove `QuotaRepository`, `BillingRepository`, `AuthRepository`, `isPro`, `canSendQuery`, `remainingQueries`, `showPaywall`, and `QuotaLimitBar`.
  * [QuickViewModel.kt](../reader/src/main/java/com/yugentech/quill/reader/viewmodel/quick/QuickViewModel.kt), [QuickUiState.kt](../reader/src/main/java/com/yugentech/quill/reader/viewmodel/quick/QuickUiState.kt), [ReaderScreen.kt](../reader/src/main/java/com/yugentech/quill/reader/ui/parent/ReaderScreen.kt), `AiraPeekBar.kt`, `ReadiumEngine.kt`, `ReadiumWrapperView.kt`, `ReadiumFragmentHost.kt`, `ReadiumActionMode.kt`, `ReaderMenuOverlay.kt`:
    * Remove `quotaRepository`, `billingRepository`, `authRepository`, `isPro`, `canSendQuery`, `showPaywall`, and `QuotaLimitBar`.
  * **Replace `GlobalSyncManager` startup indexing**:
    * Create a lightweight startup initializer (e.g., `BookIndexingInitializer` or call `bookDetailsRepository.indexUnfinishedBooks()` in a background scope from `QuillApp.onCreate()`).

---

## Step 1.5 — Navigation, Settings & Ungating Local Features

* [MainActivity.kt](../app/src/main/java/com/yugentech/quill/MainActivity.kt):
  * Splash condition only waits for `animationReady.value` and `showOnboarding.value == null` (read from `UserDataStore`).
  * Pass `showOnboarding` and `onOnboardingComplete` to `AppNavHost` without `webClientId` or `authViewModel`.
* [AppNavHost.kt](../app/src/main/java/com/yugentech/quill/navigation/host/AppNavHost.kt):
  * Remove `ActivityResultContracts.StartIntentSenderForResult` Google Sign-In launcher and `authGraph(...)`.
  * `startDestination` is simply `if (showOnboarding) AppScreen.Onboarding.route else AppScreen.Main.route`.
  * Remove `sign_in` and `sign_up` from `AppScreen.kt` and `AuraRoutes` in `OnboardingBackdrop.kt`.
* [AccountGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/AccountGraph.kt):
  * Remove `Subscriptions` route and `GuestAiraScreen`. Keep `Insights` route with `showAira = true`.
* [BookFeatureGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/BookFeatureGraph.kt):
  * Remove `AuthRepository`; pass `airaEnabled = true` unconditionally to `BookDetailsScreen`.
  * Remove `navigateToSubscriptions` callback from `AiraChatScreen` (will point to AI Settings in Phase 2).
* [MainGraph.kt](../app/src/main/java/com/yugentech/quill/navigation/navgraph/MainGraph.kt) & [MainScreen.kt](../app/src/main/java/com/yugentech/quill/ui/main/parent/MainScreen.kt):
  * Remove `isGuest`, `onSignOut`, `onSubscriptions`, `LogoutConfirmationDialog`.
* [SettingsScreen.kt](../app/src/main/java/com/yugentech/quill/ui/tabs/settingsScreen/parent/SettingsScreen.kt):
  * Remove `isGuest`, `onSignOut`, `onExitGuest`, `onSubscriptions`, `ExitGuestDialog`.
  * Keep AI section (`Meet Aira`, `Indexing Queue` when active; Phase 2 adds `Aira API Key` settings here).
  * Keep Backup section (local JSON Export / Import) and Session section (`Exit App` only).
* [LicensesContent.kt](../app/src/main/java/com/yugentech/quill/ui/about/attributions/components/LicensesContent.kt):
  * Remove `Google Play Billing` and `Firebase` attribution entries.

---

## Step 1.6 — Database, Backend Cleanup & Verification

* **Database (`:database`)**:
  * Keep `UserEntity` / `UserDao` for the local profile (name + avatar).
  * `QuotaEntity` / `QuotaDao` and `BookEntity.isSynced` / `CategoryEntity.isSynced` can either be removed cleanly with a `MIGRATION_4_5` in `:database` or cleaned up right after Phase 1 builds cleanly (keep `MIGRATION_1_2`, `MIGRATION_2_3`, `MIGRATION_3_4` intact for existing upgraders).
* **Repo Cleanup**:
  * Archive or remove `firebase.json`, `.firebaserc`, and `functions/` **only after** Phase 2 finishes porting the prompts from `functions/src/`.
* **Verification Gate**:
  * Confirm `grep -rn -E "(com\.google\.firebase|com\.google\.android\.gms|com\.android\.billingclient)" app/ aira/ reader/ domain/ database/` returns zero matches.
  * Run `./gradlew assembleDebug` and `./gradlew testDebugUnitTest` and verify both pass.
