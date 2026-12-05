# Contributing to IOS Keyboard

Thank you for helping improve IOS Keyboard!

## Development Guidelines
1. **Language & UI**: Use Kotlin, custom Canvas rendering (`IosKeyboardView`) for low-latency keyboard surfaces, and Jetpack Compose Material 3 for companion settings screens.
2. **Rust-Ready Interfaces**: Keep text processing behind the contracts in `com.example.engine.api` (`VietnameseComposer`, `SuggestionEngine`, `SwipeDecoder`) with immutable inputs so engines remain portable.
3. **Privacy First**: Never log typed text, clipboard contents, or user identifiers. Respect `isSensitiveField` across every input path.
4. **Database Safety**: Always increment Room database version and supply an explicit `Migration` object; never use `fallbackToDestructiveMigration()` in production.

## Workflow
1. Fork and create a feature branch.
2. Add or update unit/Robolectric tests in `app/src/test/`.
3. Verify compilation, tests, and lint locally:
   ```bash
   gradle :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
   ```
4. Submit a clear pull request describing changes and test evidence.
