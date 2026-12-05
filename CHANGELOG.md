# Changelog

## [1.3.0] - 2026-12-05
### Added
- **Gboard-Style Adaptive App Icon**: Custom keyboard tile foreground paired with crisp `#0F5FBE` adaptive background and rounded launcher icons across `mdpi`–`xxxhdpi`.
- **iPadOS-Inspired Key Flicks (`Vuốt xuống phím`)**: Toggleable downward key flicks inside any key with a corner hint to emit digits/symbols without interfering with horizontal/multi-key Swipe Typing.
- **Google Translate Quick Handoff**: Replaced bundled ML Kit translation packs and `INTERNET` permission with an instant `[⊞] -> Dịch` bar + Companion **Dịch nhanh** language-pair & test launcher for `com.google.android.apps.translate` / `https://translate.google.com`.

### Changed & Fixed
- **OpenKey-Modeled Kotlin Telex/VNI Engine**: Refined `StatefulVietnameseEngine` with `VALID_BASE_VOWEL_CLUSTERS` and `uơ`/`ươ` compound distinction (`huơ`, `thuở`, `quơ` vs. `thương`, `nước`, `người`, `rượu`) while keeping English `ea`/`oo`/`ee` words (`dead`, `read`, `head`, `book`, `good`) intact.
- **Return Key Visual Semantics**: Centered minimalist `>` icon on neutral modifier color for multiline newline entry (`IME_ACTION_NONE` / `IME_FLAG_NO_ENTER_ACTION`) and iOS blue accent for explicit actions (`GO`, `SEARCH`, `SEND`, `NEXT`, `DONE`).
- Expanded automated unit & Robolectric test suite to **31 passing tests**.

## [1.2.0] - 2026-12-05
### Added
- Combined Gboard-style compact `~40.dp` top bar (`[⊞]` quick-tools drawer toggle, 3 live suggestion/math/spell-check chips, and `[🎤]` Voice Input button) with modern iOS/iPadOS squircle key geometry.
- Enabled-by-default toggleable top number row (`1–0`) plus subtle non-overlapping secondary corner key hints (`showKeyHints`).
- Four persisted theme modes with **Hệ thống** (`SYSTEM`) active by default alongside **Sáng** (`LIGHT`), **Tối** (`DARK`), and **Liquid** (`LIQUID`).
- **Chế độ một tay** (right-docked default with `←`/`→`/`⤢` handle rail) and **Bàn phím nổi** (movable card inside the IME window without `SYSTEM_ALERT_WINDOW`).
- **Nhập liệu bằng giọng nói** using Android `SpeechRecognizer` (`vi-VN`/`en-US`), plus Companion `RECORD_AUDIO` permission launcher and system Voice IME picker fallback.
- Local **MathEvaluator** (`25*4` → `= 100`), local spell-check suggestion highlights, **Bật Caps Lock**, **Dấu câu thông minh**, **Xóa cả từ khi trượt để nhập**, and **Dịch trực tiếp** toggles in 100% Vietnamese Companion Settings.

### Fixed & Hardened
- Extended `StatefulVietnameseEngine` to support deferred Telex circumflex/horn/tone modifiers after valid codas (`toans`/`toasn` → `toán`, `tienges` → `tiếng`, `truowfng` → `trường`) while guarding vowel-extension diphthongs (`Tôi`, `với`, `rượu`) and English words (`data`, `photo`, `book`, `good`, `work`, `dark`, `cool`).
- Guaranteed `finishComposingText()` cleanup across Space, punctuation, Enter, suggestion/math/voice/emoji insertion so composing underlines never persist onto committed words.

## [1.1.0] - 2026-12-05
### Changed
- Redesigned keyboard canvas (`IosKeyboardView`) to modern iOS squircle proportions (`24.dp` outer top radius, `11.dp` key radius, `4.5.dp`/`8.dp` gaps, `0.5`-key side indent on `A–L`) and localized 100% of UI strings into Vietnamese.
- Hardened `IosInputMethodService` (`onFinishInput()` reset, `setSelection()` trackpad, atomic Backspace word restoration), calibrated `GeometricSwipeDecoder` (`0.72f` threshold), and added complete clipboard purge when disabled.

## [1.0.0] - 2026-12-05
### Added
- Initial Android `InputMethodService` (`IosInputMethodService`), `StatefulVietnameseEngine` (Telex & VNI), `LocalSuggestionEngine`, `GeometricSwipeDecoder`, `EmojiPickerView`, `TopToolbarView`, Room v2 + DataStore persistence, and Jetpack Compose Material 3 Companion App.
