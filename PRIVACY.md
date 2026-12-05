# Privacy Policy — IOS Keyboard

**Effective Date:** 2026-12-05

IOS Keyboard is designed from the ground up as an offline-first, privacy-respecting Android Input Method Editor (`InputMethodService`).

## 1. Data We Never Collect or Transmit
- We do **not** collect, log, sell, or transmit your keystrokes, typed messages, passwords, search queries, audio recordings, or clipboard entries.
- We do **not** include Firebase, analytics SDKs, crash telemetry reporters, or advertising SDKs.
- Zero runtime logging (`android.util.Log` / `println`) of user text or clipboard content exists in application source code.
- The keyboard does **not** hold the `android.permission.INTERNET` permission, so the IME process itself cannot make background network requests.
- Android cloud auto-backup is explicitly disabled (`android:allowBackup="false"`, `backup_rules.xml`, `data_extraction_rules.xml`) so local databases and preferences do not leave your device.

## 2. Data Stored Locally on Your Device
All stored data stays exclusively in your device's private app sandbox (`Room` SQLite database and `DataStore Preferences`):
- **Clipboard History** (*Lịch sử bảng nhớ tạm*, optional): Because Android 10+ restricts background clipboard access, IOS Keyboard reads the system clipboard **only** when the keyboard opens on a non-sensitive field. It does **not** claim universal OTP detection. Unpinned items auto-expire per your setting (`1 giờ`, `24 giờ`, `7 ngày`, `30 ngày`, or `Không bao giờ`). **Turning off Clipboard History in Settings immediately deletes ALL stored clips, including pinned items.**
- **Quick Text Snippets** (*Mẫu nhập nhanh*): User-authored phrases stored locally for quick insertion.
- **Learned Vocabulary** (*Học từ cá nhân*, optional): Word frequency counts used solely to improve local suggestions. Resettable in one tap from **Quyền riêng tư & Bảo mật**.
- **Emoji Usage**: Local recent/frequent emoji counts.
- **Preferences**: Selected theme (**Hệ thống**, **Sáng**, **Tối**, or **Liquid**), keyboard geometry, number row, corner hints, downward key flicks, one-handed/floating layout, Vietnamese input method, smart typing toggles, sound/haptics, and Google Translate language defaults.

## 3. Password & Sensitive Field Protection
Whenever an app specifies a password variation (`TYPE_TEXT_VARIATION_PASSWORD`, `TYPE_TEXT_VARIATION_WEB_PASSWORD`, `TYPE_TEXT_VARIATION_VISIBLE_PASSWORD`, `TYPE_NUMBER_VARIATION_PASSWORD`) or sets `IME_FLAG_NO_PERSONALIZED_LEARNING`:
- Word prediction, spell-check hints, live math evaluation, autocorrection, and swipe typing are disabled.
- Personalized word learning is disabled.
- Clipboard capture and clipboard viewing are blocked.
- Vietnamese Telex/VNI transforms are bypassed for literal entry.

## 4. Permissions & External Handoffs
- `android.permission.VIBRATE`: Used exclusively for optional haptic keypress feedback.
- `android.permission.RECORD_AUDIO`: Requested only when using **Nhập liệu bằng giọng nói** (Voice Input) via Android's `SpeechRecognizer`. Audio is never recorded in the background or stored locally by IOS Keyboard.
- **Google Translate Handoff** (*Mở Google Dịch*): Text entered into the Translate quick bar is sent only when you explicitly tap **`Mở Google Dịch`**, launching the Google Translate app or `https://translate.google.com` in your browser via a standard Android `Intent`.
