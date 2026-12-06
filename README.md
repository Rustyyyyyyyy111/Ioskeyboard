# IOS Keyboard

A privacy-first Android system keyboard (`InputMethodService`) combining a **Gboard-style 3-row QWERTY layout, 7-key bottom row, customizable icon toolbar & quick-tools grid** with **authentic iOS key styling** (`1.dp` keycap drop-shadow, `#D1D3D9`/`#1C1C1E` decks), three clean persisted themes (**Hệ thống**, **Sáng**, **Tối**), 100% Vietnamese UI localization, **Voice Input**, an **OpenKey-modeled pure Kotlin Vietnamese Telex/VNI engine**, downward **Key Flicks**, landscape-only **Live Typing Preview**, and **ML Kit On-Device Live Translation**.

---

## 1. Project Overview
**IOS Keyboard** (`com.laughing.ioskeyboard`, build namespace `com.example`) is an Android Input Method Editor built in Kotlin with a custom `Canvas` keyboard surface, a Gboard-inspired adaptive launcher icon, and a Jetpack Compose Material 3 companion app for setup, toolbar icon customization, appearance/typing preferences, ML Kit translation model management, and privacy controls.

All user-facing UI across both the IME keyboard and the Companion Settings app is localized into natural Vietnamese.

## 2. Feature List
- **Gboard-Style Customizable Icon Toolbar (`~36–40.dp`) & Quick-Tools Grid**:
  - **Left `[⊞]`**: Expands/collapses an icon-first Quick Tools drawer (**Bảng nhớ tạm**, **Dịch**, **Chỉnh sửa**, **Văn bản nhanh**, **Ngôn ngữ**, **Giao diện**, **Hàng số**, **Nổi**, **Xem trước gõ**) rendered as circular vector icon badges (`4` columns in portrait, `5` columns in landscape) with a clean `✕` close button.
  - **Center (Idle vs. Typing)**: Displays up to **4 user-selected custom vector icons** when idle (default: **Bảng nhớ tạm**, **Dịch**, **Ngôn ngữ**, **Giao diện**), and automatically switches to up to 3 word-suggestion / spell-check / live arithmetic evaluation (`25*4` → `= 100`) chips while actively typing.
  - **Right `[🎤]`**: Dedicated Vietnamese **Giọng nói** button opening a live listening bar (`Đang nghe…`, partial transcript, `Hủy`, `Xong`) with Companion mic permission prompt or Voice IME picker fallback.
- **100% Vietnamese Settings Icon Customizer (`Thanh công cụ & Tùy chỉnh icon`)**:
  - Built directly into Companion Settings (accessible from both the Home menu and **Giao diện & Bố cục**):
    - **Gắn icon**: Attach available feature icons into the 4-slot top bar.
    - **Xóa icon**: Remove pinned icons back to the available list.
    - **Đổi vị trí**: Reorder active icons up/down (**Lên / Xuống**) or reset to the 4 default icons (**Đặt lại mặc định**).
    - All changes persist immediately in DataStore and update both the Compose live preview and active IME toolbar.
- **Gboard Android Key Layout with Authentic iOS Visual Styling**:
  - **3-Row QWERTY Default**: Dedicated top number row defaults to **OFF** (toggleable in Settings or Quick Tools), while `Q–P` show superscript digits `1–0` in the top-right corner and open **digit-first + accent** long-press popups.
  - **Gboard 7-Key Bottom Row**: Arranged left-to-right as `?123` (`~1.3x`), `,`, `Emoji`, `Globe`, centered `Space` (`Tiếng Việt` / `English`), `.` (quick punctuation long-press `? ! , ' - : …`), and `Enter` / Action (`~1.4x`, iOS blue `#007AFF`/`#0A84FF` for explicit actions).
  - **Authentic iOS Surface**: Light `#D1D3D9` / Dark `#1C1C1E` deck, `#FFFFFF` / `#3A3A3C` letter keys, `#AEB3BE` / `#2C2C2E` modifier keys, subtle `1.dp` keycap drop-shadow, and floating key popups—keeping portrait heights unchanged and landscape compact (`42–54%` viewport height).
  - **Responsive Landscape Keyboard Proportions (`FIX-LANDSCAPE-UI-01`)**: Disables Android's fullscreen extract takeover (`onEvaluateFullscreenMode() = false`) and adapts dynamically to landscape phone, foldable, and tablet dimensions:
    - Caps total keyboard + toolbar budget at `42–54%` of landscape viewport height while guaranteeing usable minimum key heights (`>= 26.5.dp` phone, `>= 34.dp` tablet), proportionally scaled corner radii (`minOf(pref, keyHeight * 0.24)`), and unobstructed `A–L` / `Z–M` alignment.
    - Centers key grids ergonomically (`<= 680.dp` on wide phones, `<= 760.dp` on tablets, `<= 440.dp` for `NUMERIC_PHONE`) to eliminate wide edge-to-edge "pancake" keys.
    - Applies horizontal `navigationBars` + `displayCutout` safe insets in `InputMethodService` and `WindowInsets.safeDrawing` in Companion Settings.
  - **Compact Landscape Toolbar & Live Preview**: Scales the top toolbar to `34.dp` (`28.dp` uniform icons, centered idle icon strip, compact `26.dp` suggestion chips) aligned horizontally with the `28.dp` landscape live typing preview bar and key grid, plus `10`-column phone / `12`-column tablet landscape Emoji Picker and `5`-column Quick Tools.
  - **Responsive Companion Compose Settings**: Switches `Home`, `Appearance`, and `Toolbar Customizer` cleanly to a two-pane side-by-side preview + settings layout on wide landscape screens (`>= 680.dp`), while keeping single-column portrait screens unchanged.
  - **Landscape-Only Live Typing Preview Box (`Khung xem trước gõ trực tiếp`)**: Auto-shown in **landscape** mode (`Tự động khi ngang` / `Tắt` in Settings or toggled per session via Quick Tools `[⊞]`) and strictly hidden in **portrait** mode, displaying live composing/committed text with **Xóa**, **Chép**, and **Ẩn** actions and automatic masking on password fields.
  - **Key Flicks (`Vuốt xuống phím`)**: Toggleable downward flick inside any key with a corner hint emits its secondary digit/symbol without interfering with horizontal/multi-key Swipe Typing.
  - **Return / Action Semantics**: Centered minimalist `>` icon on neutral modifier color for multiline newline entry, and iOS blue (`#0A84FF` / `#007AFF`) for explicit actions (`GO`, `SEARCH`, `SEND`, `NEXT`, `DONE`).
- **Three Persisted Themes & Floating Mode**:
  - **Hệ thống** (`SYSTEM`, default on first launch), **Sáng** (`LIGHT`), and **Tối** (`DARK`).
  - **Bàn phím nổi**: Rounded movable card inside the IME window with drag handle bar and recenter control (no `SYSTEM_ALERT_WINDOW` permission required).
- **OpenKey-Modeled Kotlin Vietnamese Telex/VNI Engine**:
  - Pure Kotlin phonotactic engine (`Onset + VowelCluster + Coda`) supporting `uơ`/`ươ` compound distinction (`huơ`, `thuở`, `quơ` vs. `thương`, `nước`, `người`, `rượu`), immediate and deferred coda modifiers (`toans` / `toasn` → `toán`, `tienge` + `s` → `tiếng`), modern/traditional tone placement (`hoà/hòa`), NFC normalization, repeated-key escapes, English collision guard (`dead`, `read`, `head`, `book`, `good`, `work`, `dark`), clean `finishComposingText()` underline removal, and atomic Backspace composing restoration.
- **Inline On-Device ML Kit Live Translation**:
  - Tapping **Dịch** opens an inline translation bar directly inside the keyboard (`Auto` / `Tiếng Việt` ⇄ `English` + 10 languages), translates on-device via `com.google.mlkit:translate` with automatic offline model download and ~400 ms typing debounce, syncs translated text live into the host app's `InputConnection`, and includes a **`Chèn`** button to finalize without leaving the current app.
- **Zero-Telemetry Privacy**: No Firebase, no analytics, no ads, `android:allowBackup="false"`, zero `Log.*` / `println` calls in `app/src/main`, and automatic restriction of suggestions/math/spell-check/learning/clipboard on password fields.

## 3. Screenshots
> *Placeholder section — capture screenshots from a physical Android device or emulator after enabling IOS Keyboard.*
- `[Placeholder: Thanh công cụ icon Gboard (chế độ chờ) & Dải gợi ý khi gõ]`
- `[Placeholder: Bảng Công cụ nhanh [⊞] dạng icon tròn & Hàng số 1–0]`
- `[Placeholder: Chế độ xoay ngang (45–50% chiều cao) & Khung xem trước gõ trực tiếp]`
- `[Placeholder: Tùy chỉnh thanh công cụ — Gắn, Xóa, Đổi vị trí icon (Tiếng Việt 100%)]`
- `[Placeholder: Giao diện Hệ thống / Sáng / Tối & Thanh chuyển nhanh Google Dịch]`

## 4. Technology Stack
- **Language**: Kotlin
- **Minimum Android Version**: Android 8.0 (API 26)
- **Target / Compile SDK**: API 36 (`compileSdk = 36.1`)
- **Keyboard Surface**: Custom Android `View` + `Canvas` + `PopupWindow`
- **Companion UI**: Jetpack Compose + Material Design 3 + Navigation Compose
- **Local Persistence**: Room Database (`version = 2`, explicit `MIGRATION_1_2`) + DataStore Preferences
- **Feedback & Speech**: Android `Vibrator` (`VibrationEffect`), `SoundPool`, `SpeechRecognizer`
- **Translation Integration**: Google ML Kit On-Device Translation (`com.google.mlkit:translate:17.0.3`) with on-demand offline language model downloads and live `InputConnection` span syncing
- **Testing**: JUnit 4, Robolectric, Kotlin Coroutines Test

## 5. Build & Verification Commands
```bash
# Run all unit, migration, and Robolectric tests (36 tests)
gradle :app:testDebugUnitTest

# Run Android Lint
gradle :app:lintDebug

# Assemble Debug APK
gradle :app:assembleDebug
```
Install `app/build/outputs/apk/debug/app-debug.apk` onto an Android 8.0+ device (`adb install -r app/build/outputs/apk/debug/app-debug.apk`), open **IOS Keyboard**, enable it in system keyboard settings, and select **IOS Keyboard** as the active input method.

## 6. Vietnamese Telex / VNI & Theme Guide
- **Telex (Default)**: `aa → â`, `aw → ă`, `ee → ê`, `oo → ô`, `ow → ơ`, `uw → ư`, `dd → đ`; tones: `s` (sắc), `f` (huyền), `r` (hỏi), `x` (ngã), `j` (nặng), `z` (remove tone). Supports both immediate vowel pairs and deferred modifiers after valid codas (`toans` / `toasn` → `toán`, `tienges` → `tiếng`, `nguoiiwf` → `người`). Repeat modifier key to escape (`aaa → aa`, `oww → ow`, `tiengee → tienge`).
- **VNI**: `1` (sắc), `2` (huyền), `3` (hỏi), `4` (ngã), `5` (nặng), `6` (`â/ê/ô`), `7` (`ơ/ư`), `8` (`ă`), `9` (`đ`), `0` (remove tone).
- **Theme Switcher**: Switch across **Hệ thống**, **Sáng**, and **Tối** from **Giao diện** inside the `[⊞]` Quick-Tools drawer, the pinned toolbar icon, or in **Giao diện & Bố cục** inside Companion Settings.

## 7. Clipboard, Swipe, Speech & Translation Limitations
- **Clipboard Access & Retention**: On Android 10+, background clipboard reads are restricted by the OS when the app lacks focus; IOS Keyboard captures copied text only when its IME window starts on a non-sensitive field. It does **not** claim universal OTP detection. Turning off **Lịch sử bảng nhớ tạm** in Settings immediately purges **all** stored clips, including pinned items.
- **Voice Recognition**: Uses Android's `SpeechRecognizer` (`vi-VN` / `en-US`) when `RECORD_AUDIO` permission is granted and an on-device/system speech service is installed; otherwise offers buttons to grant permission in Companion Settings or switch to a system Voice IME.
- **Swipe Typing Coverage & Confidence**: `GeometricSwipeDecoder` matches gestures against the bundled Vietnamese/English lexicon + locally learned words. Below confidence `0.72f`, text is never auto-committed; up to 3 top candidates appear in the suggestion bar for manual tap.
- **On-Device ML Kit Live Translation**: Choosing **Dịch** opens an inline translation bar inside the IME (`~400 ms` debounce) with live target-field syncing and an explicit **`Chèn`** button. First-time use of an uncached language pair downloads the ~30 MB ML Kit offline model over `INTERNET`; once downloaded, translations work completely offline on-device.

## 8. Performance Benchmarks & Methodology
- **JVM Engine Throughput Benchmark** (`VietnameseEngineAndSmartTest.jvm benchmark rapid typing and continuous backspace throughput`):
  - **Measured**: `2,000` full Vietnamese compose (`nguoiiwf`) + Backspace teardown cycles completed in **`203.99 ms`** (`heapDelta = 12,800 KB` measured via `System.nanoTime()` and `Runtime.getRuntime()` delta after warmup and `System.gc()`).
- **Physical Device Touch-to-Render Latency & Live Emulator Screenshots**: **NOT VERIFIED** in this headless container (requires `FrameMetrics` / `Systrace` / physical Android device capture for visual rendering verification). Landscape view sizing, centered grid bounds, and cutout/navigation inset handling are verified via Robolectric unit/layout tests.

## 9. Privacy, Permissions & Licenses
- See [PRIVACY.md](PRIVACY.md) and [AUDIT_REPORT.md](AUDIT_REPORT.md) for privacy details and the Acceptance Criteria Verification Matrix.
- `android.permission.VIBRATE`: Optional haptic keypress feedback.
- `android.permission.RECORD_AUDIO`: Requested dynamically when enabling/using **Nhập liệu bằng giọng nói** via Android `SpeechRecognizer`.
- `android.permission.INTERNET`: Used solely to download ML Kit on-device translation language models on first use.
- Licensed under the **MIT License** — see [LICENSE](LICENSE).
