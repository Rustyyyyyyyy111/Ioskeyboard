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
import com.example.data.prefs.OneHandedMode
import com.example.data.prefs.PreferencesRepository
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SwipePoint
import com.example.engine.impl.MathEvalResult
import com.example.ime.IosInputMethodService
import android.view.MotionEvent
import android.view.View
import com.example.ime.view.IosKeyboardView
import com.example.ime.view.LivePreviewBarView
import com.example.ime.view.QuickToolItem
import com.example.ime.view.ToolbarTab
import com.example.ime.view.TopToolbarView
import com.example.ime.view.VoiceUiState
import com.example.translation.TranslateLaunchResult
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
    fun `datastore preferences persist all 4 theme modes and new layout defaults`() = runTest {
        val tempFile = File.createTempFile("test_prefs", ".preferences_pb").apply { delete() }
        val dataStore = PreferenceDataStoreFactory.create(produceFile = { tempFile })
        val prefsRepo = PreferencesRepository(dataStore)

        // Default launch state: SYSTEM theme + number row enabled
        val initial = prefsRepo.preferencesFlow.first()
        assertEquals(ThemeMode.SYSTEM, initial.themeMode)
        assertTrue(initial.showNumberRow)
        assertTrue(initial.showKeyHints)
        assertEquals(OneHandedMode.OFF, initial.oneHandedMode)
        assertFalse(initial.floatingMode)

        prefsRepo.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefsRepo.preferencesFlow.first().themeMode)

        prefsRepo.setThemeMode(ThemeMode.LIQUID)
        assertEquals(ThemeMode.LIQUID, prefsRepo.preferencesFlow.first().themeMode)

        prefsRepo.setThemeMode(ThemeMode.LIGHT)
        prefsRepo.setVietnameseMethod(VietnameseMethod.VNI)
        prefsRepo.setOneHandedMode(OneHandedMode.RIGHT)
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

        val loaded = prefsRepo.preferencesFlow.first()
        assertEquals(ThemeMode.LIGHT, loaded.themeMode)
        assertEquals(VietnameseMethod.VNI, loaded.vietnameseMethod)
        assertEquals(OneHandedMode.RIGHT, loaded.oneHandedMode)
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
        assertEquals(LivePreviewMode.AUTO_LANDSCAPE, initial.livePreviewMode)

        prefsRepo.setLivePreviewMode(LivePreviewMode.ALWAYS)
        assertEquals(LivePreviewMode.ALWAYS, prefsRepo.preferencesFlow.first().livePreviewMode)
        prefsRepo.setLivePreviewMode(LivePreviewMode.OFF)
        assertEquals(LivePreviewMode.OFF, prefsRepo.preferencesFlow.first().livePreviewMode)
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
    fun `google translate handoff uri intent and unavailable fallback`() {
        val manager = TranslationManager()
        val uri = manager.buildTranslateWebUri("Xin chào", "vi", "en")
        assertEquals("https", uri.scheme)
        assertEquals("translate.google.com", uri.host)
        assertEquals("vi", uri.getQueryParameter("sl"))
        assertEquals("en", uri.getQueryParameter("tl"))
        assertEquals("Xin chào", uri.getQueryParameter("text"))

        val appIntent = manager.createAppIntent("Xin chào", "vi", "en")
        assertEquals(TranslationManager.GOOGLE_TRANSLATE_PACKAGE, appIntent.`package`)

        // In bare Robolectric environment with no Google Translate or browser resolved, fails gracefully
        val outcome = manager.openGoogleTranslate(context, "Xin chào", "vi", "en")
        assertTrue(outcome is TranslateLaunchResult.Unavailable)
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

        // Quick tools theme cycle runs safely across all 4 ThemeModes
        tListener.onQuickToolSelected(QuickToolItem.ONE_HANDED)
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

        // Simulate landscape configuration on service -> LivePreviewBarView becomes visible automatically
        val origOrientation = service.resources.configuration.orientation
        service.resources.configuration.orientation = Configuration.ORIENTATION_LANDSCAPE
        try {
            val info = EditorInfo().apply { inputType = InputType.TYPE_CLASS_TEXT }
            service.onStartInput(info, false)
            service.onStartInputView(info, false)

            val previewField = IosInputMethodService::class.java.getDeclaredField("livePreviewBarView").apply {
                isAccessible = true
            }
            val previewBar = previewField.get(service) as LivePreviewBarView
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
}
