# Security & Architecture Audit Report — IOS Keyboard

**Audit Date:** 2026-12-05  
**Target Package:** `com.laughing.ioskeyboard` (build namespace `com.example`)  
**Min SDK / Target SDK:** Android 8.0 (API 26) / API 36 (`compileSdk = 36.1`)  

---

## 1. Audit Scope
- `AndroidManifest.xml`, permissions (`VIBRATE`, runtime `RECORD_AUDIO`, no `INTERNET` permission), `<queries>` intent visibility for Google Translate (`com.google.android.apps.translate` & `https`), backup exclusions, and IME service registration (`method.xml`).
- `IosInputMethodService.kt` lifecycle, `InputConnection` safety, composing-span cleanup (`finishComposingText()`), `EditorInfo` password-field isolation, atomic `beginBatchEdit()` composing/backspace restoration, `setSelection()` trackpad movement, Return/Action neutral vs. blue accent handling, Voice `SpeechRecognizer` cleanup, idle vs. typing toolbar transitions, and Floating IME container.
- `StatefulVietnameseEngine.kt` (OpenKey-modeled pure Kotlin Telex/VNI rules, `VALID_BASE_VOWEL_CLUSTERS`, `uơ`/`ươ` compound distinction, deferred coda modifiers, modern/traditional tones, English collision guard), `LocalSuggestionEngine.kt`, `MathEvaluator.kt`, `GeometricSwipeDecoder.kt`, and `TextTokenizer.kt`.
- `IosKeyboardView.kt`, `EmojiPickerView.kt`, `TopToolbarView.kt`, and `LivePreviewBarView.kt` (`~36–40.dp` Gboard customizable icon toolbar + `[⊞]` Quick Tools icon grid + `[🎤]` Voice bar + landscape-only compact Live Typing Preview bar + squircle phone & landscape-scaled grid + downward Key Flicks + 3 clean themes).
- `KeyboardDatabase.kt` (Room v2 + `MIGRATION_1_2`), `PreferencesRepository` (DataStore including `pinnedToolbarTools` & legacy preference fallback), `SettingsViewModel.kt`, `HomeAndAppearanceScreens.kt` (including `ToolbarCustomizerScreen`), and `TranslationManager.kt`.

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
| AUD-09 | **Low** | Legacy Preference & Portrait Preview Guard | Legacy users upgrading from removed `LIQUID` theme or `ALWAYS` live-preview settings could encounter stale state, and portrait mode must never display the live preview bar. | **Fixed**: `PreferencesRepository` safely maps legacy `LIQUID` → `SYSTEM` and `ALWAYS` → `AUTO_LANDSCAPE`; `IosInputMethodService.shouldShowLivePreview()` strictly requires `isLandscapeOrientation()`. |
| AUD-10 | **Informational** | Voice Permission & Android 10+ Clipboard Limits | IME `InputMethodService` cannot show runtime permission dialogs directly; Android 10+ limits background clipboard reads. | **Documented & Handled**: Missing `RECORD_AUDIO` prompts 1-tap grant via `MainActivity` or system Voice IME picker; clipboard reads occur only when IME opens on non-sensitive fields. |

---

## 3. Acceptance Criteria Verification Matrix

| # | Acceptance Criterion | Verification Method | Result | Evidence / Notes |
|---|---|---|---|---|
| 1 | `InputConnection` safety, `onFinishInput` reset, underline cleanup, & `setSelection()` trackpad | Robolectric IME lifecycle & `EditText` `InputConnection` tests | **PASS** | `KeyboardPersistenceAndImeTest`: lifecycle, password isolation, `finishComposingText()` span clear (`-1`), and trackpad `setSelection` verified. |
| 2 | OpenKey-modeled Kotlin Telex/VNI corpus, `uơ`/`ươ` distinction, deferred codas, English guard, & Backspace restore | JVM unit suite + Robolectric IME Backspace test | **PASS** | `VietnameseEngineAndSmartTest` (14 tests covering `huơ`/`thuở` vs. `thương`/`nước`/`rượu`, `dead`/`read`/`book`/`good`, deferred `toans`/`tienges`/`truowfng`, NFC, and UAX #29 grapheme emoji deletion) & `KeyboardPersistenceAndImeTest` (`xin chào ` → Backspace restores `chào`). |
| 3 | Rapid typing & continuous Backspace throughput benchmark | JVM micro-benchmark (`System.nanoTime()` + heap delta) | **PASS (JVM only)** | Measured **`203.99 ms`** for 2,000 compose+backspace cycles (`heapDelta = 12,800 KB`). Physical-device `FrameMetrics` touch-to-render latency is **NOT VERIFIED**. |
| 4 | Clipboard security: restricted fields & complete purge (incl. pinned) when disabled | Robolectric Room + DataStore + `SettingsViewModel` test | **PASS** | Password fields block capture/viewing; `setClipboardHistoryEnabled(false)` deletes all rows including pinned items. |
| 5 | Key Flicks vs. Swipe Typing separation, `< 0.72f` 3-chip fallback, & whole-word delete | JVM swipe scorer + Robolectric touch-event tests | **PASS** | Downward flick on `'q'` outputs `"1"` (`swipeCount = 0`), horizontal multi-key drag triggers `onSwipeCompleted`; noisy path `< 0.72f` shows manual chips. |
| 6 | Google Translate app launch & web URI handoff (no ML Kit / no `INTERNET` permission) | Robolectric `TranslationManager` & `Manifest` inspection | **PASS (intent/URI)** | Verified `buildTranslateWebUri()`, `createAppIntent()`, `createWebFallbackIntent()`, and `Unavailable` fallback; live browser/app launch on device is **NOT VERIFIED**. |
| 7 | Gboard icon-first toolbar (`[⊞]`, up to 4 custom icons idle / 3 suggestions typing, `[🎤]`), landscape 45–50% proportions, & landscape-only Live Preview bar | Robolectric `TopToolbarView`, `IosKeyboardView`, & `IosInputMethodService` tests | **PASS (inflation & logic)** | `TopToolbarView` dynamically renders pinned icons when idle and suggestions when typing; `LivePreviewBarView` stays `GONE` in portrait and auto-shows in landscape (`Clear`/`Copy`/`Hide` + password mask). Live device pixel inspection is **NOT VERIFIED**. |
| 8 | Three persisted themes (`Hệ thống`, `Sáng`, `Tối`) + Settings Icon Customizer (`Gắn`, `Xóa`, `Đổi vị trí`, `Đặt lại mặc định`) | DataStore + `PreferencesRepository` unit test | **PASS** | `ThemeMode` defaults to `SYSTEM` (legacy `LIQUID` maps cleanly), and `pinnedToolbarTools` enforces max 4 icons, move up/down, attach/remove, and reset. |
| 9 | 100% Vietnamese localization across Keyboard UI, Settings Customizer, & Preview | Static inspection of `strings.xml`, IME views, & Compose screens + Android Lint | **PASS** | All user-facing strings, `[⊞]` icon grid labels, Settings icon customizer (`Gắn`/`Xóa`/`Đổi vị trí`), live preview actions (`Xóa`/`Chép`/`Ẩn`), Google Dịch screen, and voice controls are in Vietnamese. |
| 10 | Live typing, landscape viewport fit, Voice `SpeechRecognizer` dictation, & Google Translate app switching on real Android hardware | Physical device or interactive Android emulator with ADB | **NOT VERIFIED** | Headless build environment has no emulator/ADB/microphone hardware; requires manual device verification after installing `app-debug.apk`. |

---

## 4. Verification Evidence Summary
- **Static Log Scan**: `grep -rnE "android\.util\.Log|Log\.[diewv]|println\(" app/src/main/` → **0 matches**.
- **Unit & Robolectric Suite**: `gradle :app:testDebugUnitTest` → **33 tests completed, 0 failures, 0 errors, 0 skipped**.
- **Android Lint**: `gradle :app:lintDebug` → **BUILD SUCCESSFUL**.
- **Debug APK Build**: `gradle :app:assembleDebug` → **BUILD SUCCESSFUL** (`app/build/outputs/apk/debug/app-debug.apk`).
