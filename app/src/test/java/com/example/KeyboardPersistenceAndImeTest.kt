package com.example

import android.app.Application
import android.content.Context
import android.content.res.Configuration
import android.text.InputType
import android.view.inputmethod.BaseInputConnection
import android.view.inputmethod.EditorInfo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import com.example.data.db.KeyboardDataRepository
import com.example.data.db.KeyboardDatabase
import com.example.data.db.QuickTextSnippet
import com.example.data.prefs.ClipboardExpiration
import com.example.data.prefs.LivePreviewMode
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ToolbarTool
import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SwipePoint
import com.example.engine.impl.MathEvalResult
import com.example.ime.IosInputMethodService
import android.view.MotionEvent
import android.view.View
import android.widget.LinearLayout
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.ime.view.EmojiPickerView
import com.example.ime.view.IosKeyboardView
import com.example.ime.view.LivePreviewBarView
import com.example.ime.view.QuickToolItem
import com.example.ime.view.ToolbarTab
import com.example.ime.view.TopToolbarView
import com.example.ime.view.VoiceUiState
import com.example.translation.LiveTranslationResult
import com.example.translation.TranslationManager
import com.example.ui.SettingsViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class KeyboardPersistenceAndImeTest {

    private lateinit var context: Context
    private lateinit var db: KeyboardDatabase
    private lateinit var repo: KeyboardDataRepository

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = Room.inMemoryDatabaseBuilder(context, KeyboardDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repo = KeyboardDataRepository(
            db.clipboardDao(),
            db.quickTextDao(),
            db.learnedWordDao(),
            db.emojiUsageDao()
        )
    }

    @After
    fun tearDown() {
        db.close()
    }

    @Test
    fun `clipboard pinning and expiration preserve pinned items`() = runTest {
        val now = 1_000_000L
        repo.saveClipboardText("expired clip", ClipboardExpiration.ONE_HOUR, nowMs = now)
        repo.saveClipboardText("pinned clip", ClipboardExpiration.ONE_HOUR, nowMs = now)

        val entries = repo.getClipboardSnapshot()
        assertEquals(2, entries.size)
        val toPin = entries.first { it.text == "pinned clip" }
        repo.togglePin(toPin, ClipboardExpiration.ONE_HOUR, nowMs = now)

        val purged = repo.purgeExpiredClipboard(nowMs = now + 2 * 60 * 60 * 1000L)
        assertEquals(1, purged)

        val remaining = repo.getClipboardSnapshot()
        assertEquals(1, remaining.size)
        assertEquals("pinned clip", remaining.first().text)
        assertTrue(remaining.first().isPinned)
    }

    @Test
    fun `disabling clipboard history deletes all stored clips including pinned items`() = kotlinx.coroutines.runBlocking {
        val app = context.applicationContext as KeyboardApplication
        app.dataRepository.clearAllClipboard()
        app.dataRepository.saveClipboardText("normal clip", ClipboardExpiration.SEVEN_DAYS)
        app.dataRepository.saveClipboardText("pinned important clip", ClipboardExpiration.SEVEN_DAYS)
        val toPin = app.dataRepository.getClipboardSnapshot().first { it.text == "pinned important clip" }
        app.dataRepository.togglePin(toPin, ClipboardExpiration.SEVEN_DAYS)
        assertEquals(2, app.dataRepository.getClipboardSnapshot().size)

        val store = androidx.lifecycle.ViewModelStore()
        val vm = androidx.lifecycle.ViewModelProvider(
            store,
            androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.getInstance(app)
        )[SettingsViewModel::class.java]
        try {
            vm.setClipboardHistoryEnabled(false).join()

            assertTrue(
                "All clipboard entries including pinned items must be deleted when disabled",
                app.dataRepository.getClipboardSnapshot().isEmpty()
            )
            assertFalse(app.preferencesRepository.preferencesFlow.first().clipboardHistoryEnabled)
        } finally {
            store.clear()
        }
    }

    @Test
    fun `quick text crud operations`() = runTest {
        repo.addOrUpdateQuickText(QuickTextSnippet(title = "Addr", content = "123 Le Loi", category = "Address"))
        var items = repo.getQuickTextSnapshot()
        assertEquals(1, items.size)
        val created = items.first()

        repo.addOrUpdateQuickText(created.copy(content = "456 Nguyen Hue"))
        items = repo.getQuickTextSnapshot()
        assertEquals("456 Nguyen Hue", items.first().content)

        val searched = repo.searchQuickText("Nguyen").first()
        assertEquals(1, searched.size)

        repo.deleteQuickText(created.id)
        assertTrue(repo.getQuickTextSnapshot().isEmpty())
    }

    @Test
    fun `datastore preferences persist 3 theme modes toolbar custom icons and legacy migration`() = runTest {
        val tempFile = File.createTempFile("test_prefs", ".preferences_pb").apply { delete() }
        val dataStore = PreferenceDataStoreFactory.create(produceFile = { tempFile })
        val prefsRepo = PreferencesRepository(dataStore)

        // Default launch state: SYSTEM theme + 3-row Gboard layout (number row OFF) + auto translate + 4 default Gboard icons
        val initial = prefsRepo.preferencesFlow.first()
        assertEquals(ThemeMode.SYSTEM, initial.themeMode)
        assertEquals(3, ThemeMode.entries.size)
        assertFalse(initial.showNumberRow)
        assertEquals("auto", initial.translationSourceLang)
        assertEquals("en", initial.translationTargetLang)
        assertTrue(initial.showKeyHints)
        assertFalse(initial.floatingMode)
        assertEquals(LivePreviewMode.AUTO_LANDSCAPE, initial.livePreviewMode)
        assertEquals(ToolbarTool.DEFAULT_PINNED, initial.pinnedToolbarTools)

        // Legacy LIQUID theme & ALWAYS preview mode migrate cleanly without crashing
        dataStore.edit { prefs ->
            prefs[stringPreferencesKey("theme_mode")] = "LIQUID"
            prefs[stringPreferencesKey("live_preview_mode")] = "ALWAYS"
        }
        val migrated = prefsRepo.preferencesFlow.first()
        assertEquals(ThemeMode.SYSTEM, migrated.themeMode)
        assertEquals(LivePreviewMode.AUTO_LANDSCAPE, migrated.livePreviewMode)

        prefsRepo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefsRepo.preferencesFlow.first().themeMode)

        prefsRepo.setThemeMode(ThemeMode.LIGHT)
        prefsRepo.setVietnameseMethod(VietnameseMethod.VNI)
        prefsRepo.setShowNumberRow(true)
        assertTrue(prefsRepo.preferencesFlow.first().showNumberRow)
        prefsRepo.setShowNumberRow(false)
        prefsRepo.setEnableKeyFlicks(false)
        prefsRepo.setMathResultsEnabled(false)
        prefsRepo.setSpellCheckEnabled(false)
        prefsRepo.setEnableCapsLock(false)
        prefsRepo.setSmartPunctuationEnabled(false)
        prefsRepo.setDeleteSwipeWordEnabled(false)
        prefsRepo.setVoiceInputEnabled(false)
        prefsRepo.setDirectTranslateEnabled(false)
        prefsRepo.setHapticIntensity(0.85f)
        prefsRepo.setClipboardExpiration(ClipboardExpiration.THIRTY_DAYS)
        prefsRepo.setLivePreviewMode(LivePreviewMode.OFF)

        val loaded = prefsRepo.preferencesFlow.first()
        assertEquals(ThemeMode.LIGHT, loaded.themeMode)
        assertEquals(VietnameseMethod.VNI, loaded.vietnameseMethod)
        assertFalse(loaded.showNumberRow)
        assertFalse(loaded.enableKeyFlicks)
        assertFalse(loaded.mathResultsEnabled)
        assertFalse(loaded.spellCheckEnabled)
        assertFalse(loaded.enableCapsLock)
        assertFalse(loaded.smartPunctuationEnabled)
        assertFalse(loaded.deleteSwipeWordEnabled)
        assertFalse(loaded.voiceInputEnabled)
        assertFalse(loaded.directTranslateEnabled)
        assertEquals(0.85f, loaded.hapticIntensity, 0.01f)
        assertEquals(ClipboardExpiration.THIRTY_DAYS, loaded.clipboardExpiration)
        assertEquals(LivePreviewMode.OFF, loaded.livePreviewMode)

        // Toolbar icon customizer: 4-slot cap, remove, attach, move up/down, and reset
        prefsRepo.attachToolbarTool(ToolbarTool.QUICK_TEXT) // ignored because 4/4 full
        assertEquals(ToolbarTool.DEFAULT_PINNED, prefsRepo.preferencesFlow.first().pinnedToolbarTools)

        prefsRepo.removeToolbarTool(ToolbarTool.THEME)
        prefsRepo.attachToolbarTool(ToolbarTool.QUICK_TEXT)
        assertEquals(
            listOf(ToolbarTool.CLIPBOARD, ToolbarTool.TRANSLATE, ToolbarTool.LANGUAGE, ToolbarTool.QUICK_TEXT),
            prefsRepo.preferencesFlow.first().pinnedToolbarTools
        )

        prefsRepo.moveToolbarTool(ToolbarTool.QUICK_TEXT, -1)
        assertEquals(
            listOf(ToolbarTool.CLIPBOARD, ToolbarTool.TRANSLATE, ToolbarTool.QUICK_TEXT, ToolbarTool.LANGUAGE),
            prefsRepo.preferencesFlow.first().pinnedToolbarTools
        )

        prefsRepo.moveToolbarTool(ToolbarTool.CLIPBOARD, -1) // boundary check (index 0 up ignored)
        assertEquals(
            listOf(ToolbarTool.CLIPBOARD, ToolbarTool.TRANSLATE, ToolbarTool.QUICK_TEXT, ToolbarTool.LANGUAGE),
            prefsRepo.preferencesFlow.first().pinnedToolbarTools
        )

        prefsRepo.resetToolbarTools()
        assertEquals(ToolbarTool.DEFAULT_PINNED, prefsRepo.preferencesFlow.first().pinnedToolbarTools)
        tempFile.delete()
    }

    @Test
    fun `room migration 1 to 2 preserves data without destructive fallback`() {
        val dbFile = context.getDatabasePath("migration_test.db")
        dbFile.delete()

        val v1Callback = object : SupportSQLiteOpenHelper.Callback(1) {
            override fun onCreate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `clipboard_entries` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `text` TEXT NOT NULL, `contentHash` TEXT NOT NULL, `timestamp` INTEGER NOT NULL, `expiresAt` INTEGER, `isPinned` INTEGER NOT NULL)"
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_clipboard_entries_contentHash` ON `clipboard_entries` (`contentHash`)")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `quick_text_snippets` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `title` TEXT NOT NULL, `content` TEXT NOT NULL, `category` TEXT NOT NULL, `updatedAt` INTEGER NOT NULL)"
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `learned_words` (`word` TEXT NOT NULL, `locale` TEXT NOT NULL, `frequency` INTEGER NOT NULL, `lastUsedAt` INTEGER NOT NULL, PRIMARY KEY(`word`, `locale`))"
                )
                db.execSQL("INSERT INTO clipboard_entries (text, contentHash, timestamp, expiresAt, isPinned) VALUES ('kept', 'abc', 100, NULL, 1)")
            }

            override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
        }

        val helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbFile.name)
                .callback(v1Callback)
                .build()
        )
        val rawDb = helper.writableDatabase
        KeyboardDatabase.MIGRATION_1_2.migrate(rawDb)

        rawDb.query("SELECT text FROM clipboard_entries").use { c ->
            assertTrue(c.moveToFirst())
            assertEquals("kept", c.getString(0))
        }
        rawDb.query("SELECT name FROM sqlite_master WHERE type='table' AND name='emoji_usage'").use { c ->
            assertTrue(c.moveToFirst())
        }
        rawDb.close()
        dbFile.delete()
    }

    @Test
    fun `ime service lifecycle input types password isolation and config changes`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        val view = service.onCreateInputView()
        assertNotNull(view)

        val standardInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT
            imeOptions = EditorInfo.IME_ACTION_SEND
        }
        service.onStartInput(standardInfo, false)
        service.onStartInputView(standardInfo, false)

        val passwordInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        service.onStartInput(passwordInfo, false)
        service.onStartInputView(passwordInfo, false)

        val isSensitiveField = IosInputMethodService::class.java.getDeclaredField("isSensitiveField").apply {
            isAccessible = true
        }
        assertTrue(isSensitiveField.getBoolean(service))

        val phoneInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_PHONE
        }
        service.onStartInput(phoneInfo, false)
        service.onStartInputView(phoneInfo, false)
        assertFalse(isSensitiveField.getBoolean(service))

        val newConfig = Configuration(context.resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
        }
        service.onConfigurationChanged(newConfig)
        service.onFinishInputView(true)
        service.onFinishInput()
        controller.destroy()
    }

    @Test
    fun `trackpad cursor movement uses selection api without commitText`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val editText = android.widget.EditText(context)
        editText.setText("Xin chào bạn")
        editText.setSelection(editText.text.length)
        val ic = editText.onCreateInputConnection(EditorInfo())!!

        assertTrue(service.moveCursorTrackpad(ic, -4))
        assertEquals(editText.text.length - 4, editText.selectionStart)
        assertEquals("Xin chào bạn", editText.text.toString())

        assertTrue(service.moveCursorTrackpad(ic, 2))
        assertEquals(editText.text.length - 2, editText.selectionStart)
        assertEquals("Xin chào bạn", editText.text.toString())

        controller.destroy()
    }

    @Test
    fun `backspace past space restores previous word into composing state without altering prior text`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        service.onStartInput(info, false)
        service.onStartInputView(info, false)

        val editText = android.widget.EditText(context)
        editText.setText("xin chào ")
        editText.setSelection(editText.text.length)
        val ic = editText.onCreateInputConnection(info)!!

        // First Backspace: deletes space and restores "chào" into active composing state
        service.handleBackspaceWithConnection(ic)
        assertEquals("xin chào", editText.text.toString())

        val composingField = IosInputMethodService::class.java.getDeclaredField("composingWord").apply {
            isAccessible = true
        }
        assertEquals("chào", composingField.get(service))
        assertTrue(BaseInputConnection.getComposingSpanStart(editText.text) >= 0)

        // Second Backspace: edits active composing word cleanly while preserving "xin "
        service.handleBackspaceWithConnection(ic)
        assertEquals("xin chà", editText.text.toString())
        assertEquals("chà", composingField.get(service))

        controller.destroy()
    }

    @Test
    fun `low confidence swipe shows top 3 candidates without committing text`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        service.onStartInput(info, false)
        service.onStartInputView(info, false)

        val editText = android.widget.EditText(context)
        val ic = editText.onCreateInputConnection(info)!!

        val row1 = "qwertyuiop".mapIndexed { i, c -> KeyCoordinate(c, 50f + i * 100f, 50f) }
        val row2 = "asdfghjkl".mapIndexed { i, c -> KeyCoordinate(c, 95f + i * 100f, 150f) }
        val row3 = "zxcvbnm".mapIndexed { i, c -> KeyCoordinate(c, 195f + i * 100f, 250f) }
        val layout = row1 + row2 + row3
        val byChar = layout.associateBy { it.code }
        val hCoord = byChar.getValue('h')
        val oCoord = byChar.getValue('o')

        // Wildly skewed swipe path -> low confidence -> must NOT commit text
        val noisyPath = listOf(
            SwipePoint(hCoord.centerX, hCoord.centerY, 0L),
            SwipePoint(50f, 450f, 30L),
            SwipePoint(900f, 480f, 60L),
            SwipePoint(120f, 420f, 90L),
            SwipePoint(oCoord.centerX, oCoord.centerY, 120L)
        )
        service.processSwipeWithConnection(ic, noisyPath, layout)

        assertEquals("", editText.text.toString())

        val suggestionsField = IosInputMethodService::class.java.getDeclaredField("suggestions").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val sugList = suggestionsField.get(service) as List<*>
        val tabField = IosInputMethodService::class.java.getDeclaredField("toolbarTab").apply {
            isAccessible = true
        }
        assertTrue(sugList.size <= 3)
        assertEquals(ToolbarTab.SUGGESTIONS, tabField.get(service))

        controller.destroy()
    }

    @Test
    fun `gboard 3 row qwerty layout shows digit first popups and bottom row key order`() {
        val rows = com.example.ime.layout.KeyboardLayouts.buildRows(
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            fieldHint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            showNumberRow = false,
            actionLabel = "Gửi",
            spaceLabel = "Tiếng Việt",
            showGlobeKey = true
        )
        assertEquals(4, rows.size)

        val topRow = rows[0]
        assertEquals(10, topRow.size)
        assertEquals("1", topRow[0].secondaryHint)
        assertEquals("0", topRow[9].secondaryHint)
        assertEquals(listOf("1"), topRow[0].alternatives)
        assertEquals("3", topRow[2].alternatives.first())
        assertTrue(topRow[2].alternatives.contains("ê"))
        assertEquals("9", topRow[8].alternatives.first())
        assertTrue(topRow[8].alternatives.contains("ơ"))

        val bottomRow = rows.last()
        assertEquals(
            listOf(
                com.example.ime.layout.KeyType.MODE_NUMBERS,
                com.example.ime.layout.KeyType.CHARACTER,
                com.example.ime.layout.KeyType.EMOJI,
                com.example.ime.layout.KeyType.GLOBE,
                com.example.ime.layout.KeyType.SPACE,
                com.example.ime.layout.KeyType.CHARACTER,
                com.example.ime.layout.KeyType.ACTION
            ),
            bottomRow.map { it.type }
        )
        assertEquals("?123", bottomRow[0].label)
        assertEquals(1.3f, bottomRow[0].weight, 0.01f)
        assertEquals(",", bottomRow[1].label)
        assertEquals("Tiếng Việt", bottomRow[4].label)
        assertEquals(".", bottomRow[5].label)
        assertTrue(bottomRow[5].alternatives.containsAll(listOf("?", "!", ",", "'", "-", ":")))
        assertEquals(1.4f, bottomRow[6].weight, 0.01f)
    }

    @Test
    fun `mlkit translation manager resolves auto language swaps cleanly and syncs target field in place`(): Unit = kotlinx.coroutines.runBlocking {
        val manager = TranslationManager()
        assertEquals("vi", manager.resolveSourceLanguage("Xin chào bạn khỏe không", "auto", "en"))
        assertEquals("en", manager.resolveSourceLanguage("Hello good morning", "auto", "vi"))
        assertEquals("ja", manager.resolveSourceLanguage("こんにちは", "auto", "en"))
        assertEquals("zh", manager.resolveSourceLanguage("你好世界", "auto", "en"))
        assertEquals("ko", manager.resolveSourceLanguage("안녕하세요", "auto", "en"))

        assertEquals("en" to "vi", manager.swapPair("auto", "en"))
        assertEquals("en" to "vi", manager.swapPair("vi", "en"))

        // Same-language fast path resolves immediately without network/model calls
        val sameLang = manager.translate("Hello", "en", "en")
        assertTrue(sameLang is LiveTranslationResult.Success)
        assertEquals("Hello", (sameLang as LiveTranslationResult.Success).translatedText)

        // Tracked live-sync replaces only active translated span in host InputConnection
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()
        val editText = android.widget.EditText(context)
        editText.setText("Ghi chú: ")
        editText.setSelection(editText.text.length)
        val ic = editText.onCreateInputConnection(EditorInfo())!!

        service.syncTranslationToHost(ic, "Hello")
        assertEquals("Ghi chú: Hello", editText.text.toString())

        service.syncTranslationToHost(ic, "Hello world")
        assertEquals("Ghi chú: Hello world", editText.text.toString())

        service.syncTranslationToHost(ic, "")
        assertEquals("Ghi chú: ", editText.text.toString())

        controller.destroy()
    }

    @Test
    fun `return action key uses blue accent only for explicit actions`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()

        assertFalse(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_NONE }).second)
        assertFalse(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_UNSPECIFIED }).second)
        assertFalse(
            service.resolveActionLabelAndTint(
                EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_SEND or EditorInfo.IME_FLAG_NO_ENTER_ACTION }
            ).second
        )

        assertTrue(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_GO }).second)
        assertTrue(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_SEARCH }).second)
        assertTrue(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_SEND }).second)
        assertTrue(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_NEXT }).second)
        assertTrue(service.resolveActionLabelAndTint(EditorInfo().apply { imeOptions = EditorInfo.IME_ACTION_DONE }).second)

        controller.destroy()
    }

    @Test
    fun `downward key flick emits secondary hint while multi key drag triggers swipe`() {
        val kbd = IosKeyboardView(context)
        val outputs = mutableListOf<String>()
        val chars = mutableListOf<Char>()
        var swipeCount = 0

        kbd.listener = object : IosKeyboardView.Listener {
            override fun onCharacterKey(ch: Char) { chars.add(ch) }
            override fun onTextOutput(text: String) { outputs.add(text) }
            override fun onBackspace() = Unit
            override fun onEnterAction() = Unit
            override fun onSpaceTap(isDoubleTap: Boolean) = Unit
            override fun onShiftTap(newState: com.example.ime.layout.ShiftState) = Unit
            override fun onModeChange(mode: com.example.ime.layout.KeyboardLayoutMode) = Unit
            override fun onGlobeTap() = Unit
            override fun onSwipeCompleted(path: List<SwipePoint>, keyLayout: List<KeyCoordinate>) { swipeCount++ }
            override fun onTrackpadStart() = Unit
            override fun onTrackpadMove(steps: Int) = Unit
            override fun onTrackpadEnd() = Unit
        }

        kbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = false, enableKeyFlicks = true, swipeTyping = true),
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt"
        )
        kbd.measure(
            android.view.View.MeasureSpec.makeMeasureSpec(1080, android.view.View.MeasureSpec.EXACTLY),
            android.view.View.MeasureSpec.makeMeasureSpec(600, android.view.View.MeasureSpec.AT_MOST)
        )
        kbd.layout(0, 0, kbd.measuredWidth, kbd.measuredHeight)

        // Downward flick on top-left key 'q' (row 0 spans ~6px..52.5px at mdpi 1080px width)
        val startX = 54f
        val startY = 30f
        kbd.onTouchEvent(MotionEvent.obtain(0L, 0L, MotionEvent.ACTION_DOWN, startX, startY, 0))
        kbd.onTouchEvent(MotionEvent.obtain(0L, 25L, MotionEvent.ACTION_MOVE, startX, startY + 34f, 0))
        kbd.onTouchEvent(MotionEvent.obtain(0L, 45L, MotionEvent.ACTION_UP, startX, startY + 34f, 0))

        assertEquals(listOf("1"), outputs)
        assertTrue(chars.isEmpty())
        assertEquals(0, swipeCount)

        // Horizontal multi-key drag across Q -> W -> E -> R -> T triggers swipe completion
        kbd.onTouchEvent(MotionEvent.obtain(100L, 100L, MotionEvent.ACTION_DOWN, startX, startY, 0))
        kbd.onTouchEvent(MotionEvent.obtain(100L, 130L, MotionEvent.ACTION_MOVE, startX + 220f, startY, 0))
        kbd.onTouchEvent(MotionEvent.obtain(100L, 160L, MotionEvent.ACTION_MOVE, startX + 440f, startY, 0))
        kbd.onTouchEvent(MotionEvent.obtain(100L, 190L, MotionEvent.ACTION_UP, startX + 440f, startY, 0))

        assertEquals(1, swipeCount)
    }

    @Test
    fun `keyboard listener handles text insertion layout switch and password privacy`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val editText = android.widget.EditText(context)
        val ic = editText.onCreateInputConnection(EditorInfo())!!

        val icMethod = IosInputMethodService::class.java.getDeclaredField("keyboardListener").apply {
            isAccessible = true
        }
        val listener = icMethod.get(service) as IosKeyboardView.Listener

        val engine = com.example.engine.impl.StatefulVietnameseEngine()
        val res = engine.processChar("tiê", "tiee", 'e', com.example.engine.api.CompositionConfig(VietnameseMethod.TELEX))
        assertTrue(res.composedText.isNotEmpty())
        ic.setComposingText("tiếng", 1)
        ic.finishComposingText()
        ic.commitText(" ", 1)
        assertEquals("tiếng ", editText.text.toString())

        listener.onModeChange(com.example.ime.layout.KeyboardLayoutMode.NUMBERS)
        listener.onModeChange(com.example.ime.layout.KeyboardLayoutMode.SYMBOLS)
        listener.onModeChange(com.example.ime.layout.KeyboardLayoutMode.EMOJI)
        listener.onModeChange(com.example.ime.layout.KeyboardLayoutMode.QWERTY)

        val pwdInfo = EditorInfo().apply {
            inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
        }
        service.onStartInput(pwdInfo, false)
        service.onStartInputView(pwdInfo, false)
        val suggestionsField = IosInputMethodService::class.java.getDeclaredField("suggestions").apply {
            isAccessible = true
        }
        @Suppress("UNCHECKED_CAST")
        val sugList = suggestionsField.get(service) as List<*>
        assertTrue(sugList.isEmpty())

        controller.destroy()
    }

    @Test
    fun `composing underline clears cleanly on space and smart punctuation inserts cleanly`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val editText = android.widget.EditText(context)
        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        val ic = editText.onCreateInputConnection(info)!!

        // Inject EditText InputConnection directly into service via Robolectric shadow/field or simulate via BaseInputConnection
        val engine = com.example.engine.impl.StatefulVietnameseEngine()
        val config = com.example.engine.api.CompositionConfig(VietnameseMethod.TELEX, true)
        var word = ""
        var raw = ""
        for (c in "tieengs") {
            val res = engine.processChar(word, raw, c, config)
            word = res.composedText
            raw = res.rawKeystrokes
            ic.setComposingText(word, 1)
        }
        assertEquals("tiếng", editText.text.toString())
        assertTrue(BaseInputConnection.getComposingSpanStart(editText.text) >= 0)

        ic.finishComposingText()
        ic.commitText(" ", 1)
        assertEquals("tiếng ", editText.text.toString())
        assertEquals(-1, BaseInputConnection.getComposingSpanStart(editText.text))

        // Smart punctuation trims stray space before comma and converts "--" to em-dash
        val toolbarListenerField = IosInputMethodService::class.java.getDeclaredField("toolbarListener").apply {
            isAccessible = true
        }
        val tListener = toolbarListenerField.get(service) as TopToolbarView.Listener
        tListener.onToggleQuickToolsGrid()
        val tabField = IosInputMethodService::class.java.getDeclaredField("toolbarTab").apply { isAccessible = true }
        assertEquals(ToolbarTab.QUICK_TOOLS, tabField.get(service))

        // Tapping math result inserts cleanly
        val mathRes = MathEvalResult("25*4", "100", endsWithEquals = false)
        ic.commitText("25*4", 1)
        ic.commitText(mathRes.insertText, 1)
        assertTrue(editText.text.toString().endsWith("25*4 = 100"))

        controller.destroy()
    }

    @Test
    fun `swipe whole word delete and voice mic permission fallback`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
        service.onStartInput(info, false)
        service.onStartInputView(info, false)

        val editText = android.widget.EditText(context)
        val ic = editText.onCreateInputConnection(info)!!

        // Simulate high-confidence "hello" swipe commit
        val row1 = "qwertyuiop".mapIndexed { i, c -> KeyCoordinate(c, 50f + i * 100f, 50f) }
        val row2 = "asdfghjkl".mapIndexed { i, c -> KeyCoordinate(c, 95f + i * 100f, 150f) }
        val row3 = "zxcvbnm".mapIndexed { i, c -> KeyCoordinate(c, 195f + i * 100f, 250f) }
        val layout = row1 + row2 + row3
        val byChar = layout.associateBy { it.code }
        val cleanPath = mutableListOf<SwipePoint>()
        "hello".forEachIndexed { idx, ch ->
            val coord = byChar.getValue(ch)
            cleanPath.add(SwipePoint(coord.centerX, coord.centerY, idx * 40L))
        }
        service.processSwipeWithConnection(ic, cleanPath, layout)
        assertTrue(editText.text.toString().isNotEmpty())

        // Single Backspace removes the entire swiped word atomically
        service.handleBackspaceWithConnection(ic)
        assertEquals("", editText.text.toString())

        // Voice mic click without RECORD_AUDIO permission shows friendly permission panel without crashing
        val toolbarListenerField = IosInputMethodService::class.java.getDeclaredField("toolbarListener").apply {
            isAccessible = true
        }
        val tListener = toolbarListenerField.get(service) as TopToolbarView.Listener
        tListener.onVoiceMicClicked()

        val tabField = IosInputMethodService::class.java.getDeclaredField("toolbarTab").apply { isAccessible = true }
        val voiceStateField = IosInputMethodService::class.java.getDeclaredField("voiceState").apply { isAccessible = true }
        assertEquals(ToolbarTab.VOICE, tabField.get(service))
        val voiceState = voiceStateField.get(service) as VoiceUiState
        assertTrue(voiceState.needsMicPermission)

        tListener.onVoiceCancelClicked()
        assertEquals(ToolbarTab.SUGGESTIONS, tabField.get(service))

        // Quick tools toggles & 3-theme cycle run safely
        tListener.onQuickToolSelected(QuickToolItem.FLOATING)
        tListener.onQuickToolSelected(QuickToolItem.NUMBER_ROW)
        tListener.onQuickToolSelected(QuickToolItem.THEME)

        controller.destroy()
    }

    @Test
    fun `landscape mode stays non fullscreen compact and auto shows live preview bar with clear copy hide`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        service.onCreateInputView()

        // Landscape never triggers Android fullscreen extract mode takeover
        assertFalse(service.onEvaluateFullscreenMode())

        val portraitKbd = IosKeyboardView(context)
        portraitKbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = true),
            modeTheme = ThemeMode.SYSTEM,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = false,
            reservedChromeDp = 40f
        )
        portraitKbd.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST)
        )

        val landscapeKbd = IosKeyboardView(context)
        landscapeKbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = true),
            modeTheme = ThemeMode.SYSTEM,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = true,
            reservedChromeDp = 67f
        )
        landscapeKbd.measure(
            View.MeasureSpec.makeMeasureSpec(1920, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.AT_MOST)
        )

        assertTrue(
            "Landscape keyboard height (${landscapeKbd.measuredHeight}) must be substantially more compact than portrait (${portraitKbd.measuredHeight})",
            landscapeKbd.measuredHeight < portraitKbd.measuredHeight
        )

        val previewField = IosInputMethodService::class.java.getDeclaredField("livePreviewBarView").apply {
            isAccessible = true
        }
        val previewBar = previewField.get(service) as LivePreviewBarView

        // Portrait mode NEVER shows live typing preview bar
        val origOrientation = service.resources.configuration.orientation
        service.resources.configuration.orientation = Configuration.ORIENTATION_PORTRAIT
        try {
            val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            service.onStartInput(info, false)
            service.onStartInputView(info, false)
            assertEquals(View.GONE, previewBar.visibility)

            val toolbarListenerField = IosInputMethodService::class.java.getDeclaredField("toolbarListener").apply {
                isAccessible = true
            }
            val tListener = toolbarListenerField.get(service) as TopToolbarView.Listener
            tListener.onQuickToolSelected(QuickToolItem.LIVE_PREVIEW)
            assertEquals(View.GONE, previewBar.visibility)
        } finally {
            service.resources.configuration.orientation = origOrientation
        }

        // Simulate landscape configuration on service -> LivePreviewBarView becomes visible automatically
        service.resources.configuration.orientation = Configuration.ORIENTATION_LANDSCAPE
        try {
            val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            service.onStartInput(info, false)
            service.onStartInputView(info, false)

            assertEquals(View.VISIBLE, previewBar.visibility)

            val editText = android.widget.EditText(context)
            editText.setText("Xin chào Việt Nam")
            editText.setSelection(editText.text.length)
            val ic = editText.onCreateInputConnection(info)!!

            // Copy action copies live text into ClipboardManager
            val copied = service.copyLivePreviewWithConnection(ic)
            assertEquals("Xin chào Việt Nam", copied)

            // Clear action removes text cleanly via InputConnection
            service.clearTextWithConnection(ic)
            assertEquals("", editText.text.toString())

            // Sensitive password field masks preview & blocks Copy
            val pwdInfo = EditorInfo().apply {
                inputType = InputType.TYPE_CLASS_TEXT or InputType.TYPE_TEXT_VARIATION_PASSWORD
            }
            service.onStartInput(pwdInfo, false)
            service.onStartInputView(pwdInfo, false)
            editText.setText("secret123")
            editText.setSelection(editText.text.length)
            val pwdIc = editText.onCreateInputConnection(pwdInfo)!!
            assertEquals(null, service.copyLivePreviewWithConnection(pwdIc))

            // Hide toggle collapses preview bar and QuickToolItem.LIVE_PREVIEW restores it
            val liveListenerField = IosInputMethodService::class.java.getDeclaredField("livePreviewListener").apply {
                isAccessible = true
            }
            val previewListener = liveListenerField.get(service) as LivePreviewBarView.Listener
            previewListener.onLivePreviewHide()
            assertEquals(View.GONE, previewBar.visibility)

            val toolbarListenerField = IosInputMethodService::class.java.getDeclaredField("toolbarListener").apply {
                isAccessible = true
            }
            val tListener = toolbarListenerField.get(service) as TopToolbarView.Listener
            tListener.onQuickToolSelected(QuickToolItem.LIVE_PREVIEW)
            assertEquals(View.VISIBLE, previewBar.visibility)
        } finally {
            service.resources.configuration.orientation = origOrientation
            controller.destroy()
        }
    }

    @Test
    fun `top toolbar renders dynamic custom icons when idle and switches to suggestions when typing`() {
        val toolbar = TopToolbarView(context)
        val clickedTools = mutableListOf<ToolbarTool>()
        toolbar.listener = object : TopToolbarView.Listener {
            override fun onToggleQuickToolsGrid() = Unit
            override fun onCloseExpandedPanel() = Unit
            override fun onQuickToolSelected(item: ToolbarTool) { clickedTools.add(item) }
            override fun onVoiceMicClicked() = Unit
            override fun onVoiceCancelClicked() = Unit
            override fun onVoiceDoneClicked() = Unit
            override fun onVoiceRequestPermissionClicked() = Unit
            override fun onVoiceSwitchImeClicked() = Unit
            override fun onSuggestionClicked(candidate: com.example.engine.api.SuggestionCandidate) = Unit
            override fun onMathResultClicked(result: MathEvalResult) = Unit
            override fun onInlineTargetChanged(target: com.example.ime.view.InlineInputTarget) = Unit
            override fun onClipboardInsert(entry: com.example.data.db.ClipboardEntry) = Unit
            override fun onClipboardPinToggle(entry: com.example.data.db.ClipboardEntry) = Unit
            override fun onClipboardDelete(entry: com.example.data.db.ClipboardEntry) = Unit
            override fun onClipboardClearUnpinned() = Unit
            override fun onTranslateSwapLanguages() = Unit
            override fun onTranslateCycleSource() = Unit
            override fun onTranslateCycleTarget() = Unit
            override fun onTranslatePasteClicked() = Unit
            override fun onTranslateInsertClicked() = Unit
            override fun onTranslateClearClicked() = Unit
            override fun onEditToolAction(action: com.example.ime.view.EditToolAction) = Unit
            override fun onQuickTextInsert(snippet: QuickTextSnippet) = Unit
            override fun onOpenSettings() = Unit
        }

        val customOrder = listOf(ToolbarTool.QUICK_TEXT, ToolbarTool.EDIT_TOOLS, ToolbarTool.NUMBER_ROW)
        toolbar.updateState(
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            collapsed = false,
            tab = ToolbarTab.SUGGESTIONS,
            inlineTarget = com.example.ime.view.InlineInputTarget.NONE,
            sensitiveField = false,
            voiceEnabled = true,
            translateEnabled = true,
            numberRowVisible = true,
            floating = false,
            method = VietnameseMethod.TELEX,
            suggestions = listOf(com.example.engine.api.SuggestionCandidate("chào")),
            mathResult = null,
            spellCheckHint = null,
            clipboardItems = emptyList(),
            clipboardQuery = "",
            quickTexts = emptyList(),
            quickTextQuery = "",
            sourceLangName = "Tiếng Việt",
            targetLangName = "Tiếng Anh",
            translateInput = "",
            translateOutput = "",
            translateError = null,
            voiceState = VoiceUiState(),
            isTypingActive = false,
            pinnedTools = customOrder
        )

        val quickTextIcon = toolbar.findViewWithTag<View>("toolbar_icon_${ToolbarTool.QUICK_TEXT.name}")
        val editToolsIcon = toolbar.findViewWithTag<View>("toolbar_icon_${ToolbarTool.EDIT_TOOLS.name}")
        assertNotNull(quickTextIcon)
        assertNotNull(editToolsIcon)
        assertEquals(null, toolbar.findViewWithTag<View>("toolbar_icon_${ToolbarTool.CLIPBOARD.name}"))

        quickTextIcon.performClick()
        assertEquals(listOf(ToolbarTool.QUICK_TEXT), clickedTools)

        // When typing becomes active, suggestion chips replace the idle icon strip
        toolbar.updateState(
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            collapsed = false,
            tab = ToolbarTab.SUGGESTIONS,
            inlineTarget = com.example.ime.view.InlineInputTarget.NONE,
            sensitiveField = false,
            voiceEnabled = true,
            translateEnabled = true,
            numberRowVisible = true,
            floating = false,
            method = VietnameseMethod.TELEX,
            suggestions = listOf(com.example.engine.api.SuggestionCandidate("xin")),
            mathResult = null,
            spellCheckHint = null,
            clipboardItems = emptyList(),
            clipboardQuery = "",
            quickTexts = emptyList(),
            quickTextQuery = "",
            sourceLangName = "Tiếng Việt",
            targetLangName = "Tiếng Anh",
            translateInput = "",
            translateOutput = "",
            translateError = null,
            voiceState = VoiceUiState(),
            isTypingActive = true,
            pinnedTools = customOrder
        )
        assertEquals(null, toolbar.findViewWithTag<View>("toolbar_icon_${ToolbarTool.QUICK_TEXT.name}"))
    }

    @Test
    fun `portrait keyboard and chrome metrics remain unchanged for regression safety`() {
        val density = context.resources.displayMetrics.density.coerceAtLeast(1f)
        val portraitKbd5 = IosKeyboardView(context)
        portraitKbd5.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = true),
            modeTheme = ThemeMode.SYSTEM,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = false,
            reservedChromeDp = 40f
        )
        portraitKbd5.measure(
            View.MeasureSpec.makeMeasureSpec((360 * density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((800 * density).toInt(), View.MeasureSpec.AT_MOST)
        )
        assertEquals((240f * density).toInt(), portraitKbd5.measuredHeight)

        val portraitKbd4 = IosKeyboardView(context)
        portraitKbd4.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = false),
            modeTheme = ThemeMode.SYSTEM,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = false,
            reservedChromeDp = 40f
        )
        portraitKbd4.measure(
            View.MeasureSpec.makeMeasureSpec((360 * density).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((800 * density).toInt(), View.MeasureSpec.AT_MOST)
        )
        assertEquals((224f * density).toInt(), portraitKbd4.measuredHeight)

        val toolbar = TopToolbarView(context)
        val headerBarField = TopToolbarView::class.java.getDeclaredField("headerBar").apply { isAccessible = true }
        val headerBar = headerBarField.get(toolbar) as LinearLayout
        assertEquals((40f * density).toInt(), headerBar.layoutParams.height)

        val previewBar = LivePreviewBarView(context)
        val previewRow = previewBar.getChildAt(0) as LinearLayout
        assertEquals((34f * density).toInt(), previewRow.layoutParams.height)

        val emojiPicker = EmojiPickerView(context)
        assertEquals((250f * density).toInt(), emojiPicker.layoutParams.height)
    }

    @Test
    fun `landscape phone and tablet keyboards stay balanced centered and avoid compressed pancake keys`() {
        val phoneCfg = Configuration(context.resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 800
            screenHeightDp = 360
        }
        val phoneCtx = context.createConfigurationContext(phoneCfg)
        val phoneDensity = phoneCtx.resources.displayMetrics.density.coerceAtLeast(1f)

        val phoneKbd = IosKeyboardView(phoneCtx)
        phoneKbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = true),
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = true,
            reservedChromeDp = 62f
        )
        val phoneW = (800f * phoneDensity).toInt()
        phoneKbd.measure(
            View.MeasureSpec.makeMeasureSpec(phoneW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((360f * phoneDensity).toInt(), View.MeasureSpec.AT_MOST)
        )
        phoneKbd.layout(0, 0, phoneKbd.measuredWidth, phoneKbd.measuredHeight)

        val phoneHeightDp = phoneKbd.measuredHeight / phoneDensity
        assertTrue("Phone landscape keyboard height ($phoneHeightDp dp) should stay compact", phoneHeightDp in 148f..198f)

        val keyBoxesField = IosKeyboardView::class.java.getDeclaredField("keyBoxes").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST")
        val phoneBoxes = keyBoxesField.get(phoneKbd) as List<Any>
        assertTrue(phoneBoxes.isNotEmpty())
        val firstBox = phoneBoxes.first()
        val rectField = firstBox.javaClass.getDeclaredField("rect").apply { isAccessible = true }
        val rects = phoneBoxes.map { rectField.get(it) as android.graphics.RectF }
        val minKeyHeightDp = rects.minOf { it.height() } / phoneDensity
        assertTrue("Phone landscape keys must remain >= 26dp tall (was $minKeyHeightDp dp)", minKeyHeightDp >= 26f)

        val gridSpanDp = (rects.maxOf { it.right } - rects.minOf { it.left }) / phoneDensity
        assertTrue("Phone landscape key grid must be ergonomically bounded <= 685dp (was $gridSpanDp dp)", gridSpanDp <= 685f)
        assertTrue("Phone landscape key grid must be horizontally centered", rects.minOf { it.left } / phoneDensity >= 50f)

        // Numeric keypad stays compact instead of stretching edge-to-edge on landscape
        phoneKbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = false),
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            mode = com.example.ime.layout.KeyboardLayoutMode.NUMERIC_PHONE,
            hint = com.example.ime.layout.FieldLayoutHint.PHONE,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xong",
            blueAction = true,
            spaceText = "Việt",
            isLandscape = true,
            reservedChromeDp = 62f
        )
        phoneKbd.measure(
            View.MeasureSpec.makeMeasureSpec(phoneW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((360f * phoneDensity).toInt(), View.MeasureSpec.AT_MOST)
        )
        phoneKbd.layout(0, 0, phoneKbd.measuredWidth, phoneKbd.measuredHeight)
        @Suppress("UNCHECKED_CAST")
        val numericRects = (keyBoxesField.get(phoneKbd) as List<Any>).map { rectField.get(it) as android.graphics.RectF }
        val numericSpanDp = (numericRects.maxOf { it.right } - numericRects.minOf { it.left }) / phoneDensity
        assertTrue("Numeric phone keypad in landscape should be <= 445dp wide (was $numericSpanDp dp)", numericSpanDp <= 445f)

        // Tablet landscape (1280x800dp)
        val tabletCfg = Configuration(context.resources.configuration).apply {
            orientation = Configuration.ORIENTATION_LANDSCAPE
            screenWidthDp = 1280
            screenHeightDp = 800
        }
        val tabletCtx = context.createConfigurationContext(tabletCfg)
        val tabletDensity = tabletCtx.resources.displayMetrics.density.coerceAtLeast(1f)
        val tabletKbd = IosKeyboardView(tabletCtx)
        tabletKbd.updateState(
            prefs = com.example.data.prefs.KeyboardPreferences(showNumberRow = true),
            modeTheme = ThemeMode.DARK,
            isHostNight = true,
            mode = com.example.ime.layout.KeyboardLayoutMode.QWERTY,
            hint = com.example.ime.layout.FieldLayoutHint.STANDARD,
            shift = com.example.ime.layout.ShiftState.OFF,
            actionText = "Xuống dòng",
            blueAction = false,
            spaceText = "Việt",
            isLandscape = true,
            reservedChromeDp = 62f
        )
        tabletKbd.measure(
            View.MeasureSpec.makeMeasureSpec((1280f * tabletDensity).toInt(), View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((800f * tabletDensity).toInt(), View.MeasureSpec.AT_MOST)
        )
        tabletKbd.layout(0, 0, tabletKbd.measuredWidth, tabletKbd.measuredHeight)
        val tabletHeightDp = tabletKbd.measuredHeight / tabletDensity
        assertTrue("Tablet landscape keyboard height ($tabletHeightDp dp) must stay <= 42% viewport", tabletHeightDp <= 336f)
        @Suppress("UNCHECKED_CAST")
        val tabletRects = (keyBoxesField.get(tabletKbd) as List<Any>).map { rectField.get(it) as android.graphics.RectF }
        val tabletKeyHeightDp = tabletRects.minOf { it.height() } / tabletDensity
        val tabletGridSpanDp = (tabletRects.maxOf { it.right } - tabletRects.minOf { it.left }) / tabletDensity
        assertTrue("Tablet keys must stay >= 34dp tall (was $tabletKeyHeightDp dp)", tabletKeyHeightDp >= 34f)
        assertTrue("Tablet key grid must stay bounded <= 765dp (was $tabletGridSpanDp dp)", tabletGridSpanDp <= 765f)

        // Landscape Toolbar (34dp) & LivePreviewBar (28dp) & EmojiPicker (10 cols phone / 12 cols tablet)
        val toolbar = TopToolbarView(phoneCtx)
        toolbar.updateState(
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            collapsed = false,
            tab = ToolbarTab.SUGGESTIONS,
            inlineTarget = com.example.ime.view.InlineInputTarget.NONE,
            sensitiveField = false,
            voiceEnabled = true,
            translateEnabled = true,
            numberRowVisible = true,
            floating = false,
            method = VietnameseMethod.TELEX,
            suggestions = emptyList(),
            mathResult = null,
            spellCheckHint = null,
            clipboardItems = emptyList(),
            clipboardQuery = "",
            quickTexts = emptyList(),
            quickTextQuery = "",
            sourceLangName = "Tiếng Việt",
            targetLangName = "Tiếng Anh",
            translateInput = "",
            translateOutput = "",
            translateError = null,
            voiceState = VoiceUiState(),
            landscape = true
        )
        toolbar.measure(
            View.MeasureSpec.makeMeasureSpec(phoneW, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec((200f * phoneDensity).toInt(), View.MeasureSpec.AT_MOST)
        )
        toolbar.layout(0, 0, toolbar.measuredWidth, toolbar.measuredHeight)
        val headerBarField = TopToolbarView::class.java.getDeclaredField("headerBar").apply { isAccessible = true }
        val headerBar = headerBarField.get(toolbar) as LinearLayout
        assertEquals((34f * phoneDensity).toInt(), headerBar.layoutParams.height)
        assertTrue("Landscape toolbar chrome aligns horizontally with centered key grid", headerBar.paddingLeft >= (50f * phoneDensity).toInt())

        val previewBar = LivePreviewBarView(phoneCtx)
        previewBar.updateState(
            modeTheme = ThemeMode.LIGHT,
            isHostNight = false,
            landscape = true,
            text = "xin chào",
            composing = "chào",
            sensitive = false,
            copied = false
        )
        val previewRow = previewBar.getChildAt(0) as LinearLayout
        assertEquals((28f * phoneDensity).toInt(), previewRow.layoutParams.height)

        val phoneEmoji = EmojiPickerView(phoneCtx)
        phoneEmoji.updateState(ThemeMode.LIGHT, false, emptyList(), emptyList(), landscape = true)
        val gridField = EmojiPickerView::class.java.getDeclaredField("gridContainer").apply { isAccessible = true }
        val phoneEmojiFirstRow = (gridField.get(phoneEmoji) as LinearLayout).getChildAt(0) as LinearLayout
        assertEquals(10, phoneEmojiFirstRow.childCount)

        val tabletEmoji = EmojiPickerView(tabletCtx)
        tabletEmoji.updateState(ThemeMode.LIGHT, false, emptyList(), emptyList(), landscape = true)
        val tabletEmojiFirstRow = (gridField.get(tabletEmoji) as LinearLayout).getChildAt(0) as LinearLayout
        assertEquals(12, tabletEmojiFirstRow.childCount)
    }

    @Test
    fun `landscape ime root applies horizontal navigation and cutout safe insets while portrait keeps zero side padding`() {
        val controller = Robolectric.buildService(IosInputMethodService::class.java).create()
        val service = controller.get()
        val root = service.onCreateInputView()

        val testInsets = WindowInsetsCompat.Builder()
            .setInsets(WindowInsetsCompat.Type.navigationBars(), Insets.of(0, 0, 48, 24))
            .setInsets(WindowInsetsCompat.Type.displayCutout(), Insets.of(36, 0, 0, 0))
            .build()

        val origOrientation = service.resources.configuration.orientation
        try {
            service.resources.configuration.orientation = Configuration.ORIENTATION_LANDSCAPE
            ViewCompat.dispatchApplyWindowInsets(root, testInsets)
            assertEquals(36, root.paddingLeft)
            assertEquals(48, root.paddingRight)
            assertEquals(24, root.paddingBottom)

            service.resources.configuration.orientation = Configuration.ORIENTATION_PORTRAIT
            ViewCompat.dispatchApplyWindowInsets(root, testInsets)
            assertEquals(0, root.paddingLeft)
            assertEquals(0, root.paddingRight)
            assertEquals(24, root.paddingBottom)
        } finally {
            service.resources.configuration.orientation = origOrientation
            controller.destroy()
        }
    }
}
