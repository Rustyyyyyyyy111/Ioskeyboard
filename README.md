# IOS Keyboard

A privacy-first Android system keyboard (`InputMethodService`) combining a **Gboard-style compact top bar & quick-tools drawer** with **iOS/iPadOS squircle key styling**, four persisted themes (**Hệ thống**, **Sáng**, **Tối**, **Liquid**), 100% Vietnamese UI localization, **Voice Input**, an **OpenKey-modeled pure Kotlin Vietnamese Telex/VNI engine**, downward **Key Flicks**, and fast **Google Translate** handoff.

---

## 1. Project Overview
**IOS Keyboard** (`com.laughing.ioskeyboard`, build namespace `com.example`) is an Android Input Method Editor built in Kotlin with a custom `Canvas` keyboard surface, a Gboard-inspired adaptive launcher icon, and a Jetpack Compose Material 3 companion app for setup, appearance/typing preferences, Google Translate pairing, and privacy controls.

All user-facing UI across both the IME keyboard and the Companion Settings app is localized into natural Vietnamese.

## 2. Feature List
- **Gboard Compact Top Bar (`~40.dp`) & Quick-Tools Drawer**:
  - **Left `[⊞]`**: Expands/collapses a 3×3 quick-action grid (**Một tay**, **Chỉnh sửa**, **Dịch**, **Nổi**, **Ngôn ngữ**, **Bảng nhớ tạm**, **Văn bản nhanh**, **Giao diện**, **Hàng số**) with a clean `✕` close button.
  - **Center**: 3 suggestion / spell-check / live arithmetic evaluation (`25*4` → `= 100`) chips; Clipboard, Google Translate handoff bar, Edit Tools, and Quick Text panels stay collapsed until tapped.
  - **Right `[🎤]`**: Dedicated Vietnamese **Giọng nói** button opening a live listening bar (`Đang nghe…`, partial transcript, `Hủy`, `Xong`) with Companion mic permission prompt or Voice IME picker fallback.
- **Phone & Landscape Layout with iOS / iPadOS Visual Polish**:
  - Preserves familiar phone row positions (`1–0` toggleable number row, `Q–P`, indented `A–L`, `Z–M`, bottom row) with `24.dp` top outer corners, `11.dp` squircle letter keys, `4.5.dp` / `8.dp` gaps, and no heavy key shadows.
  - **Balanced Landscape Proportions**: Disables Android's fullscreen extract takeover (`onEvaluateFullscreenMode() = false`) and caps keyboard + toolbar height around `45–50%` of landscape viewport height with proportionally scaled rows, icons, corner hints, Quick Tools (`5×2` grid), and Emoji Picker.
  - **Compact Live Typing Preview Box (`Khung xem trước gõ trực tiếp`)**: Auto-shown in landscape (and toggleable via Quick Tools `[⊞]` or Companion Settings: `Tự động ngang`, `Luôn bật`, `Tắt`) right above the top bar, displaying live composing/committed text with **Xóa**, **Chép**, and **Ẩn** actions and automatic masking on password fields.
  - **Key Flicks (`Vuốt xuống phím`)**: Toggleable downward flick inside any key with a corner hint emits its secondary digit/symbol without interfering with horizontal/multi-key Swipe Typing.
  - **Return / Action Semantics**: Centered minimalist `>` icon on neutral modifier color for multiline newline entry, and iOS blue (`#0A84FF` / `#007AFF`) for explicit actions (`GO`, `SEARCH`, `SEND`, `NEXT`, `DONE`).
- **Four Persisted Themes**: **Hệ thống** (`SYSTEM`, default on first launch), **Sáng** (`LIGHT`), **Tối** (`DARK`), and **Liquid** (frosted translucent surface with optional Android 12+ background blur, `1.dp` top-left specular rim highlight, and spring/glow press feedback).
- **One-Handed & Floating Modes**:
  - **Một tay**: Right-docked by default (`~78%` width) with a side handle rail (`←`/`→` swap, `⤢` expand).
  - **Bàn phím nổi**: Rounded movable card inside the IME window with drag handle bar and recenter control (no `SYSTEM_ALERT_WINDOW` permission required).
- **OpenKey-Modeled Kotlin Vietnamese Telex/VNI Engine**:
  - Pure Kotlin phonotactic engine (`Onset + VowelCluster + Coda`) supporting `uơ`/`ươ` compound distinction (`huơ`, `thuở`, `quơ` vs. `thương`, `nước`, `người`, `rượu`), immediate and deferred coda modifiers (`toans` / `toasn` → `toán`, `tienge` + `s` → `tiếng`), modern/traditional tone placement (`hoà/hòa`), NFC normalization, repeated-key escapes, English collision guard (`dead`, `read`, `head`, `book`, `good`, `work`, `dark`), clean `finishComposingText()` underline removal, and atomic Backspace composing restoration.
- **Fast Google Translate Handoff**:
  - Compact `[⊞] -> Dịch` bar + Companion **Dịch nhanh** settings let you choose default source/target languages and tap **`Mở Google Dịch`** to launch the Google Translate app (`com.google.android.apps.translate`) or `translate.google.com` directly—with **no `INTERNET` permission** or heavy offline model packs inside the keyboard.
- **Zero-Telemetry Privacy**: No Firebase, no analytics, no ads, `android:allowBackup="false"`, zero `Log.*` / `println` calls in `app/src/main`, and automatic restriction of suggestions/math/spell-check/learning/clipboard on password fields.

## 3. Screenshots
> *Placeholder section — capture screenshots from a physical Android device or emulator after enabling IOS Keyboard.*
- `[Placeholder: Chế độ Hệ thống / Sáng — Thanh Gboard & Hàng số 1–0]`
- `[Placeholder: Bảng Công cụ nhanh [⊞] — Một tay, Nổi, Dịch, Bảng nhớ tạm]`
- `[Placeholder: Chế độ Liquid — Bề mặt kính mờ & Viền sáng Specular]`
- `[Placeholder: Vuốt xuống phím (Key Flick) & Thanh chuyển nhanh Google Dịch]`
- `[Placeholder: Ứng dụng Cài đặt đồng hành (Tiếng Việt 100%)]`

## 4. Technology Stack
- **Language**: Kotlin
- **Minimum Android Version**: Android 8.0 (API 26)
- **Target / Compile SDK**: API 36 (`compileSdk = 36.1`)
- **Keyboard Surface**: Custom Android `View` + `Canvas` + `PopupWindow`
- **Companion UI**: Jetpack Compose + Material Design 3 + Navigation Compose
- **Local Persistence**: Room Database (`version = 2`, explicit `MIGRATION_1_2`) + DataStore Preferences
- **Feedback & Speech**: Android `Vibrator` (`VibrationEffect`), `SoundPool`, `SpeechRecognizer`
- **Translation Integration**: Native `Intent` handoff to Google Translate app / `https://translate.google.com` (`<queries>` package visibility)
- **Testing**: JUnit 4, Robolectric, Kotlin Coroutines Test

## 5. Build & Verification Commands
```bash
# Run all unit, migration, and Robolectric tests (32 tests)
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
- **Theme Switcher**: Switch across **Hệ thống**, **Sáng**, **Tối**, and **Liquid** from **Giao diện** inside the `[⊞]` Quick-Tools drawer or in **Giao diện & Bố cục** inside Companion Settings.

## 7. Clipboard, Swipe, Speech & Translation Limitations
- **Clipboard Access & Retention**: On Android 10+, background clipboard reads are restricted by the OS when the app lacks focus; IOS Keyboard captures copied text only when its IME window starts on a non-sensitive field. It does **not** claim universal OTP detection. Turning off **Lịch sử bảng nhớ tạm** in Settings immediately purges **all** stored clips, including pinned items.
- **Voice Recognition**: Uses Android's `SpeechRecognizer` (`vi-VN` / `en-US`) when `RECORD_AUDIO` permission is granted and an on-device/system speech service is installed; otherwise offers buttons to grant permission in Companion Settings or switch to a system Voice IME.
- **Swipe Typing Coverage & Confidence**: `GeometricSwipeDecoder` matches gestures against the bundled Vietnamese/English lexicon + locally learned words. Below confidence `0.72f`, text is never auto-committed; up to 3 top candidates appear in the suggestion bar for manual tap.
- **Google Translate Handoff**: Choosing **Dịch** opens an inline text box and **`Mở Google Dịch`** button; it opens the installed Google Translate app or falls back to `https://translate.google.com` in the user's browser without adding network code or permissions inside the IME.

## 8. Performance Benchmarks & Methodology
- **JVM Engine Throughput Benchmark** (`VietnameseEngineAndSmartTest.jvm benchmark rapid typing and continuous backspace throughput`):
  - **Measured**: `2,000` full Vietnamese compose (`nguoiiwf`) + Backspace teardown cycles completed in **`203.99 ms`** (`heapDelta = 12,800 KB` measured via `System.nanoTime()` and `Runtime.getRuntime()` delta after warmup and `System.gc()`).
- **Physical Device Touch-to-Render Latency**: **NOT VERIFIED** in this headless container (requires `FrameMetrics` / `Systrace` / high-speed touch instrumentation on physical Android hardware). No sub-frame latency claim is made without physical-device measurement.

## 9. Privacy, Permissions & Licenses
- See [PRIVACY.md](PRIVACY.md) and [AUDIT_REPORT.md](AUDIT_REPORT.md) for privacy details and the 10-point Acceptance Criteria Verification Matrix.
- `android.permission.VIBRATE`: Optional haptic keypress feedback.
- `android.permission.RECORD_AUDIO`: Requested dynamically when enabling/using **Nhập liệu bằng giọng nói** via Android `SpeechRecognizer`.
- Licensed under the **MIT License** — see [LICENSE](LICENSE).
