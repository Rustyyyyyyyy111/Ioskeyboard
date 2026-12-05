# Security & Architecture Audit Report — IOS Keyboard

**Audit Date:** 2026-12-05  
**Target Package:** `com.laughing.ioskeyboard` (build namespace `com.example`)  
**Min SDK / Target SDK:** Android 8.0 (API 26) / API 36 (`compileSdk = 36.1`)  

---

## 1. Audit Scope
- `AndroidManifest.xml`, permissions (`VIBRATE`, runtime `RECORD_AUDIO`, no `INTERNET` permission), `<queries>` intent visibility for Google Translate (`com.google.android.apps.translate` & `https`), backup exclusions, and IME service registration (`method.xml`).
- `IosInputMethodService.kt` lifecycle, `InputConnection` safety, composing-span cleanup (`finishComposingText()`), `EditorInfo` password-field isolation, atomic `beginBatchEdit()` composing/backspace restoration, `setSelection()` trackpad movement, Return/Action neutral vs. blue accent handling, Voice `SpeechRecognizer` cleanup, One-Handed dock, and Floating IME container.
- `StatefulVietnameseEngine.kt` (OpenKey-modeled pure Kotlin Telex/VNI rules, `VALID_BASE_VOWEL_CLUSTERS`, `uơ`/`ươ` compound distinction, deferred coda modifiers, modern/traditional tones, English collision guard), `LocalSuggestionEngine.kt`, `MathEvaluator.kt`, `GeometricSwipeDecoder.kt`, and `TextTokenizer.kt`.
- `IosKeyboardView.kt`, `EmojiPickerView.kt`, `TopToolbarView.kt`, and `LivePreviewBarView.kt` (`~36–40.dp` Gboard bar + `[⊞]` Quick Tools drawer + `[🎤]` Voice bar + compact Live Typing Preview bar + squircle phone & landscape-scaled grid + downward Key Flicks + 4 themes).
- `KeyboardDatabase.kt` (Room v2 + `MIGRATION_1_2`), `PreferencesRepository` (DataStore), `SettingsViewModel.kt`, and `TranslationManager.kt` (`TranslateLaunchResult`: app launch + web fallback).

---

## 2. Findings & Resolutions

| ID | Severity | Area | Finding | Status & Fix Applied |
|---|---|---|---|---|
| AUD-01 | **High** | IME Input Routing (`EmojiPickerView`) | Child `EditText` inside an `InputMethodService` window cannot receive soft key taps without breaking host `InputConnection`. | **Fixed**: Inline search targets (`EMOJI_SEARCH`, `CLIPBOARD_SEARCH`, `TRANSLATE_SOURCE`, `QUICK_TEXT_SEARCH`) route keyboard input directly inside `IosInputMethodService`. |
| AUD-02 | **High** | Clipboard Purge Policy | Disabling Clipboard History needed complete deletion of all stored items. | **Fixed**: `SettingsViewModel.setClipboardHistoryEnabled(false)` runs `dataRepo.clearAllClipboard()` on `Dispatchers.IO`, immediately deleting **all** clipboard rows including pinned items. |
| AUD-03 | **High** | Trackpad, Underlines & Stale `InputConnection` | Trackpad must never mutate text via `commitText()`; active composing underlines must not linger after Space/punctuation/Enter. | **Fixed**: `moveCursorTrackpad()` reads `getTextBeforeCursor`/`getTextAfterCursor` and moves via `setSelection()`; `commitComposingWord()` and Space/Enter/punctuation call `finishComposingText()` cleanly. |
| AUD-04 | **High** | Vietnamese `uơ`/`ươ` & English Vowel Pairs | Vowel diphthongs (`Tôi`, `với`) and compound `uơ`/`ươ` (`huơ`/`thuở` vs. `thương`/`nước`/`người`/`rượu`) vs. English `ea` words (`dead`, `read`, `head`) caused transform collisions. | **Fixed**: Added `VALID_BASE_VOWEL_CLUSTERS` + OpenKey-modeled `upgradeCompoundUoIfNeeded()` / `applyCompoundUoLogic()` in pure Kotlin inside `StatefulVietnameseEngine.kt`, keeping `did -> đi` while leaving `dead`/`read`/`book`/`good` intact. |
| AUD-05 | **Medium** | Offline ML Kit Footprint & Unused `INTERNET` | Bundled ML Kit model downloads added `INTERNET` permission and heavy model state complexity when Google Translate handoff was requested. | **Fixed**: Removed `mlkit-translate` dependency and `INTERNET` permission; rewrote `TranslationManager` to launch `com.google.android.apps.translate` or `https://translate.google.com` via `<queries>`, preserving user text on `Unavailable`. |
| AUD-06 | **Medium** | Low-Confidence Swipe & Flick Coexistence | Downward key flicks needed to work cleanly without breaking multi-key Swipe Typing, and low-confidence swipes must not auto-commit. | **Fixed**: Bounded downward flick (`dy > 16dp` inside key column/vertical band) emits `secondaryHint` on `ACTION_UP`, while horizontal/multi-key drag triggers `GeometricSwipeDecoder`; `< 0.72f` shows top 3 manual chips without committing. |
| AUD-07 | **Medium** | Return Key Visual Semantics | Multiline newline fields should keep Return neutral, while explicit `IME_ACTION_*` (`NEXT`, `GO`, `SEARCH`, `SEND`, `DONE`) should highlight in iOS blue. | **Fixed**: `resolveActionLabelAndTint()` applies blue accent only for explicit actions (including `IME_ACTION_NEXT`) and neutral modifier fill for newline/unspecified fields (`IME_FLAG_NO_ENTER_ACTION`). |
| AUD-08 | **Medium** | Floating Mode Overlay & Backup Exposure | Floating keyboard must not request `SYSTEM_ALERT_WINDOW`; Room/DataStore must not leak into cloud backups or logs. | **Fixed**: Floating Mode stays inside the `InputMethodService` window; `android:allowBackup="false"` + backup exclusions set; zero `Log.*` / `println` calls in `app/src/main`. |
| AUD-09 | **Informational** | Voice Permission & Android 10+ Clipboard Limits | IME `InputMethodService` cannot show runtime permission dialogs directly; Android 10+ limits background clipboard reads. | **Documented & Handled**: Missing `RECORD_AUDIO` prompts 1-tap grant via `MainActivity` or system Voice IME picker; clipboard reads occur only when IME opens on non-sensitive fields. |

---

## 3. Acceptance Criteria Verification Matrix

| # | Acceptance Criterion | Verification Method | Result | Evidence / Notes |
|---|---|---|---|---|
| 1 | `InputConnection` safety, `onFinishInput` reset, underline cleanup, & `setSelection()` trackpad | Robolectric IME lifecycle & `EditText` `InputConnection` tests | **PASS** | `KeyboardPersistenceAndImeTest`: lifecycle, password isolation, `finishComposingText()` span clear (`-1`), and trackpad `setSelection` verified. |
| 2 | OpenKey-modeled Kotlin Telex/VNI corpus (30+), `uơ`/`ươ` distinction, deferred codas, English guard, & Backspace restore | JVM unit suite + Robolectric IME Backspace test | **PASS** | `VietnameseEngineAndSmartTest` (14 tests covering `huơ`/`thuở` vs. `thương`/`nước`/`rượu`, `dead`/`read`/`book`/`good`, deferred `toans`/`tienges`/`truowfng`, NFC) & `KeyboardPersistenceAndImeTest` (`xin chào ` → Backspace restores `chào`). |
| 3 | Rapid typing & continuous Backspace throughput benchmark | JVM micro-benchmark (`System.nanoTime()` + heap delta) | **PASS (JVM only)** | Measured **`203.99 ms`** for 2,000 compose+backspace cycles (`heapDelta = 12,800 KB`). Physical-device `FrameMetrics` touch-to-render latency is **NOT VERIFIED**. |
| 4 | Clipboard security: restricted fields & complete purge (incl. pinned) when disabled | Robolectric Room + DataStore + `SettingsViewModel` test | **PASS** | Password fields block capture/viewing; `setClipboardHistoryEnabled(false)` deletes all rows including pinned items. |
| 5 | Key Flicks vs. Swipe Typing separation, `< 0.72f` 3-chip fallback, & whole-word delete | JVM swipe scorer + Robolectric touch-event tests | **PASS** | Downward flick on `'q'` outputs `"1"` (`swipeCount = 0`), horizontal multi-key drag triggers `onSwipeCompleted`; noisy path `< 0.72f` shows manual chips. |
| 6 | Google Translate app launch & web URI handoff (no ML Kit / no `INTERNET` permission) | Robolectric `TranslationManager` & `Manifest` inspection | **PASS (intent/URI)** | Verified `buildTranslateWebUri()`, `createAppIntent()`, `createWebFallbackIntent()`, and `Unavailable` fallback; live browser/app launch on device is **NOT VERIFIED**. |
| 7 | Phone & landscape layout preserved (`~36–40.dp` Gboard bar, `[⊞]` drawer, `[🎤]` voice, number row, neutral vs. blue Return, compact 45–50% landscape height, & Live Typing Preview bar) | `assembleDebug` + Robolectric view/orientation measurement, preview bar Clear/Copy/Hide & password masking test | **PASS (inflation & logic)** | `IosKeyboardView`, `TopToolbarView`, `EmojiPickerView`, and `LivePreviewBarView` measure compactly in landscape (`onEvaluateFullscreenMode() = false`); live device pixel inspection is **NOT VERIFIED**. |
| 8 | Four persisted themes (`Hệ thống`, `Sáng`, `Tối`, `Liquid`) with `SYSTEM` default on first launch | DataStore test + Compose/View build | **PASS** | `ThemeMode` defaults to `SYSTEM` and persists all 4 values cleanly (plus `LivePreviewMode`). Live Android 12+ blur FPS rendering is **NOT VERIFIED**. |
| 9 | 100% Vietnamese localization across Keyboard UI & Companion Settings | Static inspection of `strings.xml`, IME views, & Compose screens | **PASS** | All user-facing strings, `[⊞]` quick tools, live preview actions (`Xóa`/`Chép`/`Ẩn`), Google Dịch screen, voice controls, emoji categories, and Companion Settings are in Vietnamese. |
| 10 | Live typing, landscape viewport fit, Voice `SpeechRecognizer` dictation, & Google Translate app switching on real Android hardware | Physical device or interactive Android emulator with ADB | **NOT VERIFIED** | Headless build environment has no emulator/ADB/microphone hardware; requires manual device verification after installing `app-debug.apk`. |

---

## 4. Verification Evidence Summary
- **Static Log Scan**: `grep -rnE "android\.util\.Log|Log\.[diewv]|println\(" app/src/main/` → **0 matches**.
- **Unit & Robolectric Suite**: `gradle :app:testDebugUnitTest` → **32 tests completed, 0 failures, 0 errors, 0 skipped** (includes UAX #29 emoji grapheme cluster deletion, landscape measurement, and live preview bar tests).
- **Android Lint**: `gradle :app:lintDebug` → **BUILD SUCCESSFUL**.
- **Debug APK Build**: `gradle :app:assembleDebug` → **BUILD SUCCESSFUL** (`app/build/outputs/apk/debug/app-debug.apk`).
