package com.example.ime

import android.Manifest
import android.annotation.SuppressLint
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.inputmethodservice.InputMethodService
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer
import android.text.InputType
import android.view.Gravity
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.view.inputmethod.ExtractedTextRequest
import android.view.inputmethod.InputConnection
import android.view.inputmethod.InputMethodManager
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.graphics.toColorInt
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.example.KeyboardApplication
import com.example.MainActivity
import com.example.R
import com.example.data.db.ClipboardEntry
import com.example.data.db.QuickTextSnippet
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.LivePreviewMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.ToolbarTool
import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.CompositionConfig
import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SuggestionCandidate
import com.example.engine.api.SwipePoint
import com.example.engine.api.TextTokenizer
import com.example.engine.impl.GeometricSwipeDecoder
import com.example.engine.impl.LocalDictionary
import com.example.engine.impl.LocalSuggestionEngine
import com.example.engine.impl.MathEvalResult
import com.example.engine.impl.MathEvaluator
import com.example.engine.impl.StatefulVietnameseEngine
import com.example.ime.feedback.FeedbackController
import com.example.ime.layout.FieldLayoutHint
import com.example.ime.layout.KeyboardLayoutMode
import com.example.ime.layout.ShiftState
import com.example.ime.view.EditToolAction
import com.example.ime.view.EmojiPickerView
import com.example.ime.view.InlineInputTarget
import com.example.ime.view.IosKeyboardView
import com.example.ime.view.LivePreviewBarView
import com.example.ime.view.QuickToolItem
import com.example.ime.view.ToolbarTab
import com.example.ime.view.TopToolbarView
import com.example.ime.view.VoiceUiState
import com.example.translation.LiveTranslationResult
import com.example.translation.TranslationStatus
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

class IosInputMethodService : InputMethodService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val vietnameseEngine = StatefulVietnameseEngine()
    private val suggestionEngine = LocalSuggestionEngine()
    private val swipeDecoder = GeometricSwipeDecoder()

    private lateinit var feedbackController: FeedbackController
    private var rootContainer: LinearLayout? = null
    private var dockRow: LinearLayout? = null
    private var keyboardCardContainer: LinearLayout? = null
    private var floatingDragBar: LinearLayout? = null
    private var floatingTitleText: TextView? = null
    private var floatingRecenterBtn: TextView? = null
    private var floatingCloseBtn: TextView? = null

    private var livePreviewBarView: LivePreviewBarView? = null
    private var topToolbarView: TopToolbarView? = null
    private var keyboardView: IosKeyboardView? = null
    private var emojiPickerView: EmojiPickerView? = null

    private var sessionPreviewHidden: Boolean = false
    private var sessionPreviewForceShow: Boolean = false
    private var previewCopiedBanner: Boolean = false
    private val previewHandler = Handler(Looper.getMainLooper())
    private val resetCopiedBannerRunnable = Runnable {
        previewCopiedBanner = false
        refreshLivePreviewBar()
    }

    private var preferences = KeyboardPreferences()
    private var currentEditorInfo: EditorInfo? = null
    private var fieldHint: FieldLayoutHint = FieldLayoutHint.STANDARD
    private var isSensitiveField: Boolean = false
    private var layoutMode: KeyboardLayoutMode = KeyboardLayoutMode.QWERTY
    private var shiftState: ShiftState = ShiftState.OFF

    // Composing & swipe buffer state (no text ever logged)
    private var composingWord: String = ""
    private var composingRawHistory: String = ""
    private var previousWord: String? = null
    private var lastSwipeCommittedLength: Int = 0
    private var isTypingActive: Boolean = false

    // Toolbar & panel state (secondary panels collapsed by default)
    private var toolbarTab: ToolbarTab = ToolbarTab.SUGGESTIONS
    private var toolbarCollapsed: Boolean = false
    private var inlineInputTarget: InlineInputTarget = InlineInputTarget.NONE

    private var suggestions: List<SuggestionCandidate> = emptyList()
    private var mathResult: MathEvalResult? = null
    private var spellCheckHint: String? = null
    private var allClipboardEntries: List<ClipboardEntry> = emptyList()
    private var clipboardQuery: String = ""
    private var allQuickTexts: List<QuickTextSnippet> = emptyList()
    private var quickTextQuery: String = ""
    private var emojiQuery: String = ""
    private var learnedWordsMap: Map<String, Int> = emptyMap()
    private var recentEmojis: List<String> = emptyList()
    private var frequentEmojis: List<String> = emptyList()

    // Inline ML Kit live translation state
    private var translateJob: Job? = null
    private var translateInput: String = ""
    private var translateOutput: String = ""
    private var translateStatus: String? = null
    private var translateError: String? = null
    private var lastSyncedTranslation: String = ""

    // Voice recognition state
    private var speechRecognizer: SpeechRecognizer? = null
    private var voiceState: VoiceUiState = VoiceUiState()

    private val app: KeyboardApplication
        get() = application as KeyboardApplication

    override fun onCreate() {
        super.onCreate()
        feedbackController = FeedbackController(this)

        serviceScope.launch {
            app.preferencesRepository.preferencesFlow.collectLatest { prefs ->
                preferences = prefs
                if (!prefs.showToolbar && toolbarTab == ToolbarTab.SUGGESTIONS) {
                    toolbarCollapsed = true
                }
                if (!prefs.directTranslateEnabled && toolbarTab == ToolbarTab.TRANSLATE) {
                    toolbarTab = ToolbarTab.SUGGESTIONS
                }
                if (!prefs.voiceInputEnabled && toolbarTab == ToolbarTab.VOICE) {
                    stopVoiceRecognition()
                    toolbarTab = ToolbarTab.SUGGESTIONS
                }
                refreshUi()
            }
        }
        serviceScope.launch {
            app.dataRepository.clipboardEntries.collectLatest { entries ->
                allClipboardEntries = entries
                refreshToolbar()
            }
        }
        serviceScope.launch {
            app.dataRepository.quickTextSnippets.collectLatest { snippets ->
                allQuickTexts = snippets
                refreshToolbar()
            }
        }
        serviceScope.launch {
            app.dataRepository.learnedWords.collectLatest { list ->
                learnedWordsMap = list.associate { it.word to it.frequency }
            }
        }
        serviceScope.launch {
            app.dataRepository.recentEmojis.collectLatest { list ->
                recentEmojis = list.map { it.emoji }
                refreshEmojiPicker()
            }
        }
        serviceScope.launch {
            app.dataRepository.frequentEmojis.collectLatest { list ->
                frequentEmojis = list.map { it.emoji }
                refreshEmojiPicker()
            }
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    override fun onCreateInputView(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipChildren = false
            clipToPadding = false
        }

        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_HORIZONTAL or Gravity.BOTTOM
            clipChildren = false
            clipToPadding = false
        }

        val card = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            clipToOutline = true
        }

        val dragBar = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(12), dp(4), dp(8), dp(4))
            visibility = View.GONE
        }

        val dragTitle = TextView(this).apply {
            text = getString(R.string.floating_keyboard_title)
            textSize = 11.5f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            gravity = Gravity.CENTER_VERTICAL
        }
        val recenterBtn = TextView(this).apply {
            text = "⌖"
            textSize = 15f
            contentDescription = "Căn giữa bàn phím nổi"
            setPadding(dp(10), dp(2), dp(10), dp(2))
            setOnClickListener {
                serviceScope.launch { app.preferencesRepository.setFloatingOffsets(0f, 0f) }
            }
        }
        val closeFloatBtn = TextView(this).apply {
            text = "✕"
            textSize = 13f
            contentDescription = "Tắt bàn phím nổi"
            setPadding(dp(10), dp(2), dp(10), dp(2))
            setOnClickListener {
                serviceScope.launch { app.preferencesRepository.setFloatingMode(false) }
            }
        }
        dragBar.addView(dragTitle, LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f))
        dragBar.addView(recenterBtn)
        dragBar.addView(closeFloatBtn)

        var dragStartRawX = 0f
        var dragStartRawY = 0f
        var baseTransX = 0f
        var baseTransY = 0f
        dragBar.setOnTouchListener { v, event ->
            val targetCard = keyboardCardContainer ?: return@setOnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    dragStartRawX = event.rawX
                    dragStartRawY = event.rawY
                    baseTransX = targetCard.translationX
                    baseTransY = targetCard.translationY
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    val maxX = dpF(80f)
                    val maxY = dpF(60f)
                    targetCard.translationX = (baseTransX + (event.rawX - dragStartRawX)).coerceIn(-maxX, maxX)
                    targetCard.translationY = (baseTransY + (event.rawY - dragStartRawY)).coerceIn(-maxY, 0f)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    val density = resources.displayMetrics.density.coerceAtLeast(1f)
                    val dxDp = targetCard.translationX / density
                    val dyDp = targetCard.translationY / density
                    serviceScope.launch {
                        app.preferencesRepository.setFloatingOffsets(dxDp, dyDp)
                    }
                    v.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }

        val previewBar = LivePreviewBarView(this).apply {
            listener = livePreviewListener
            visibility = View.GONE
        }
        val toolbar = TopToolbarView(this).apply {
            listener = toolbarListener
        }
        val kbd = IosKeyboardView(this).apply {
            listener = keyboardListener
        }
        val emoji = EmojiPickerView(this).apply {
            listener = emojiListener
            visibility = View.GONE
        }

        card.addView(dragBar)
        card.addView(previewBar)
        card.addView(toolbar)
        card.addView(kbd)
        card.addView(emoji)

        row.addView(card, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))
        root.addView(row, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT))

        ViewCompat.setOnApplyWindowInsetsListener(root) { v, insets ->
            val navInsets = insets.getInsets(WindowInsetsCompat.Type.navigationBars())
            val cutoutInsets = insets.getInsets(WindowInsetsCompat.Type.displayCutout())
            if (isLandscapeOrientation()) {
                val leftSafe = maxOf(navInsets.left, cutoutInsets.left)
                val rightSafe = maxOf(navInsets.right, cutoutInsets.right)
                v.setPadding(leftSafe, 0, rightSafe, navInsets.bottom)
            } else {
                v.setPadding(0, 0, 0, navInsets.bottom)
            }
            insets
        }

        rootContainer = root
        dockRow = row
        keyboardCardContainer = card
        floatingDragBar = dragBar
        floatingTitleText = dragTitle
        floatingRecenterBtn = recenterBtn
        floatingCloseBtn = closeFloatBtn
        livePreviewBarView = previewBar
        topToolbarView = toolbar
        keyboardView = kbd
        emojiPickerView = emoji

        refreshUi()
        return root
    }

    override fun onEvaluateFullscreenMode(): Boolean = false

    override fun onStartInput(attribute: EditorInfo?, restarting: Boolean) {
        super.onStartInput(attribute, restarting)
        currentEditorInfo = attribute
        resetComposingState()
        inlineInputTarget = InlineInputTarget.NONE
        sessionPreviewHidden = false
        sessionPreviewForceShow = false
        previewCopiedBanner = false
        classifyEditorInfo(attribute)
    }

    override fun onStartInputView(info: EditorInfo?, restarting: Boolean) {
        super.onStartInputView(info, restarting)
        currentEditorInfo = info
        inlineInputTarget = InlineInputTarget.NONE
        sessionPreviewHidden = false
        isTypingActive = false
        classifyEditorInfo(info)
        toolbarTab = ToolbarTab.SUGGESTIONS
        toolbarCollapsed = !preferences.showToolbar
        updateAutoCapState()
        updateSuggestions()
        refreshUi()
    }

    override fun onWindowShown() {
        super.onWindowShown()
        syncClipboardOnActivation()
    }

    override fun onFinishInputView(finishingInput: Boolean) {
        stopVoiceRecognition()
        resetTranslateSession(clearDraft = false)
        commitComposingWord(learnWord = !isSensitiveField)
        keyboardView?.dismissPreview()
        inlineInputTarget = InlineInputTarget.NONE
        super.onFinishInputView(finishingInput)
    }

    override fun onFinishInput() {
        stopVoiceRecognition()
        resetTranslateSession(clearDraft = true)
        resetComposingState()
        currentEditorInfo = null
        inlineInputTarget = InlineInputTarget.NONE
        super.onFinishInput()
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        keyboardView?.dismissPreview()
        rootContainer?.let { root ->
            if (root.isAttachedToWindow) {
                ViewCompat.requestApplyInsets(root)
            }
        }
        keyboardView?.requestLayout()
        refreshUi()
    }

    override fun onUpdateSelection(
        oldSelStart: Int,
        oldSelEnd: Int,
        newSelStart: Int,
        newSelEnd: Int,
        candidatesStart: Int,
        candidatesEnd: Int
    ) {
        super.onUpdateSelection(oldSelStart, oldSelEnd, newSelStart, newSelEnd, candidatesStart, candidatesEnd)
        if (newSelStart != oldSelStart || newSelEnd != oldSelEnd) {
            lastSwipeCommittedLength = 0
        }
        // Revalidate composing state cleanly if host cursor moved outside active composing span
        if (composingWord.isNotEmpty() && (newSelStart != candidatesEnd || newSelEnd != candidatesEnd)) {
            if (candidatesStart == -1 && candidatesEnd == -1) {
                composingWord = ""
                composingRawHistory = ""
                updateAutoCapState()
                updateSuggestions()
                refreshToolbar()
            }
        }
        refreshLivePreviewBar()
    }

    override fun onDestroy() {
        previewHandler.removeCallbacksAndMessages(null)
        translateJob?.cancel()
        translateJob = null
        keyboardView?.dismissPreview()
        stopVoiceRecognition()
        serviceScope.cancel()
        app.translationManager.release()
        if (::feedbackController.isInitialized) {
            feedbackController.release()
        }
        rootContainer = null
        dockRow = null
        keyboardCardContainer = null
        floatingDragBar = null
        floatingTitleText = null
        floatingRecenterBtn = null
        floatingCloseBtn = null
        livePreviewBarView = null
        topToolbarView = null
        keyboardView = null
        emojiPickerView = null
        super.onDestroy()
    }

    private fun classifyEditorInfo(info: EditorInfo?) {
        if (info == null) {
            fieldHint = FieldLayoutHint.STANDARD
            isSensitiveField = false
            layoutMode = KeyboardLayoutMode.QWERTY
            return
        }

        val inputType = info.inputType
        val klass = inputType and InputType.TYPE_MASK_CLASS
        val variation = inputType and InputType.TYPE_MASK_VARIATION
        val noPersonalized = (info.imeOptions and EditorInfo.IME_FLAG_NO_PERSONALIZED_LEARNING) != 0

        val isTextPassword = klass == InputType.TYPE_CLASS_TEXT && (
            variation == InputType.TYPE_TEXT_VARIATION_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_WEB_PASSWORD ||
                variation == InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD
            )
        val isNumberPassword = klass == InputType.TYPE_CLASS_NUMBER &&
            variation == InputType.TYPE_NUMBER_VARIATION_PASSWORD

        isSensitiveField = isTextPassword || isNumberPassword || noPersonalized

        fieldHint = when {
            isSensitiveField -> FieldLayoutHint.PASSWORD
            klass == InputType.TYPE_CLASS_PHONE -> FieldLayoutHint.PHONE
            klass == InputType.TYPE_CLASS_NUMBER -> FieldLayoutHint.NUMBER
            klass == InputType.TYPE_CLASS_TEXT && variation == InputType.TYPE_TEXT_VARIATION_EMAIL_ADDRESS -> FieldLayoutHint.EMAIL
            klass == InputType.TYPE_CLASS_TEXT && variation == InputType.TYPE_TEXT_VARIATION_WEB_EMAIL_ADDRESS -> FieldLayoutHint.EMAIL
            klass == InputType.TYPE_CLASS_TEXT && variation == InputType.TYPE_TEXT_VARIATION_URI -> FieldLayoutHint.URL
            (info.imeOptions and EditorInfo.IME_MASK_ACTION) == EditorInfo.IME_ACTION_SEARCH -> FieldLayoutHint.SEARCH
            else -> FieldLayoutHint.STANDARD
        }

        layoutMode = when (fieldHint) {
            FieldLayoutHint.NUMBER, FieldLayoutHint.PHONE -> KeyboardLayoutMode.NUMERIC_PHONE
            else -> KeyboardLayoutMode.QWERTY
        }
    }

    internal fun resolveActionLabelAndTint(info: EditorInfo? = currentEditorInfo): Pair<String, Boolean> {
        val editorInfo = info ?: return getString(R.string.action_return) to false
        if ((editorInfo.imeOptions and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0) {
            return getString(R.string.action_return) to false
        }
        return when (editorInfo.imeOptions and EditorInfo.IME_MASK_ACTION) {
            EditorInfo.IME_ACTION_GO -> getString(R.string.action_go) to true
            EditorInfo.IME_ACTION_SEARCH -> getString(R.string.action_search) to true
            EditorInfo.IME_ACTION_SEND -> getString(R.string.action_send) to true
            EditorInfo.IME_ACTION_NEXT -> getString(R.string.action_next) to true
            EditorInfo.IME_ACTION_DONE -> getString(R.string.action_done) to true
            else -> getString(R.string.action_return) to false
        }
    }

    private fun activeCompositionConfig(): CompositionConfig {
        val method = if (isSensitiveField) VietnameseMethod.OFF else preferences.vietnameseMethod
        return CompositionConfig(
            method = method,
            modernTonePlacement = preferences.modernTonePlacement
        )
    }

    private fun isHostNightMode(): Boolean {
        val nightFlags = resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK
        return nightFlags == Configuration.UI_MODE_NIGHT_YES
    }

    private fun isEffectiveDark(): Boolean =
        preferences.themeMode == ThemeMode.DARK || (preferences.themeMode == ThemeMode.SYSTEM && isHostNightMode())

    private fun spaceKeyIndicator(): String = when (activeCompositionConfig().method) {
        VietnameseMethod.TELEX, VietnameseMethod.VNI -> getString(R.string.key_space_vi)
        VietnameseMethod.OFF -> getString(R.string.key_space_en)
    }

    private fun updateDockAndContainerStyle() {
        val card = keyboardCardContainer ?: return
        val darkEffective = isEffectiveDark()
        val isFloating = preferences.floatingMode

        val bgColor = when (preferences.themeMode) {
            ThemeMode.DARK -> "#1C1C1E".toColorInt()
            ThemeMode.LIGHT -> "#D1D3D9".toColorInt()
            ThemeMode.SYSTEM -> if (darkEffective) "#1C1C1E".toColorInt() else "#D1D3D9".toColorInt()
        }
        val fgColor = if (darkEffective) "#FFFFFF".toColorInt() else "#111111".toColorInt()

        val radiusPx = dpF(24f)
        card.background = GradientDrawable().apply {
            setColor(bgColor)
            cornerRadii = if (isFloating) {
                floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx, radiusPx)
            } else {
                floatArrayOf(radiusPx, radiusPx, radiusPx, radiusPx, 0f, 0f, 0f, 0f)
            }
            if (isFloating) {
                val rim = if (darkEffective) "#4DFFFFFF".toColorInt() else "#99FFFFFF".toColorInt()
                setStroke(dp(1), rim)
            }
        }

        floatingDragBar?.visibility = if (isFloating) View.VISIBLE else View.GONE
        floatingTitleText?.setTextColor(fgColor)
        floatingRecenterBtn?.setTextColor(fgColor)
        floatingCloseBtn?.setTextColor(fgColor)

        if (isFloating) {
            val screenW = resources.displayMetrics.widthPixels
            val landscape = isLandscapeOrientation()
            val maxFloatW = dp(if (landscape) 500 else 390)
            val widthRatio = if (landscape) 0.72f else 0.88f
            val floatW = (screenW * widthRatio).roundToInt().coerceAtMost(maxFloatW).coerceAtLeast(dp(260))
            card.layoutParams = LinearLayout.LayoutParams(floatW, LinearLayout.LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(8)
                topMargin = dp(8)
            }
            card.elevation = dpF(10f)
            card.translationX = dpF(preferences.floatingOffsetX)
            card.translationY = dpF(preferences.floatingOffsetY)
        } else {
            card.elevation = 0f
            card.translationX = 0f
            card.translationY = 0f

            val cardLp = card.layoutParams as? LinearLayout.LayoutParams
                ?: LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
            cardLp.width = LinearLayout.LayoutParams.MATCH_PARENT
            cardLp.weight = 0f
            cardLp.topMargin = 0
            cardLp.bottomMargin = 0
            card.layoutParams = cardLp
        }
    }

    internal fun isLandscapeOrientation(): Boolean =
        resources.configuration.orientation == Configuration.ORIENTATION_LANDSCAPE

    internal fun shouldShowLivePreview(): Boolean {
        if (!isLandscapeOrientation()) return false
        return when (preferences.livePreviewMode) {
            LivePreviewMode.AUTO_LANDSCAPE -> !sessionPreviewHidden
            LivePreviewMode.OFF -> sessionPreviewForceShow && !sessionPreviewHidden
        }
    }

    private fun refreshUi() {
        updateDockAndContainerStyle()
        val hostNight = isHostNightMode()
        val landscape = isLandscapeOrientation()
        val showPreview = shouldShowLivePreview()
        val toolbarHeightDp = if (landscape) 34f else 40f
        val previewHeightDp = if (showPreview) (if (landscape) 28f else 35f) else 0f
        val (actionText, blueAction) = resolveActionLabelAndTint()
        val emojiSearchOpen = layoutMode == KeyboardLayoutMode.EMOJI && inlineInputTarget == InlineInputTarget.EMOJI_SEARCH
        keyboardView?.visibility = if (layoutMode == KeyboardLayoutMode.EMOJI && !emojiSearchOpen) View.GONE else View.VISIBLE
        emojiPickerView?.visibility = if (layoutMode == KeyboardLayoutMode.EMOJI) View.VISIBLE else View.GONE

        keyboardView?.updateState(
            prefs = preferences,
            modeTheme = preferences.themeMode,
            isHostNight = hostNight,
            mode = if (emojiSearchOpen) KeyboardLayoutMode.QWERTY else layoutMode,
            hint = fieldHint,
            shift = shiftState,
            actionText = actionText,
            blueAction = blueAction,
            spaceText = spaceKeyIndicator(),
            isLandscape = landscape,
            reservedChromeDp = toolbarHeightDp + previewHeightDp
        )
        refreshLivePreviewBar()
        refreshEmojiPicker()
        refreshToolbar()
    }

    internal fun refreshLivePreviewBar(icOverride: InputConnection? = null) {
        val bar = livePreviewBarView ?: return
        val show = shouldShowLivePreview()
        bar.visibility = if (show) View.VISIBLE else View.GONE
        if (!show) return

        val ic = icOverride ?: currentInputConnection
        val rawBefore = ic?.getTextBeforeCursor(80, 0)?.toString().orEmpty()
        val display = when {
            rawBefore.isEmpty() -> composingWord
            composingWord.isNotEmpty() && !rawBefore.endsWith(composingWord) -> rawBefore + composingWord
            else -> rawBefore
        }
        bar.updateState(
            modeTheme = preferences.themeMode,
            isHostNight = isHostNightMode(),
            landscape = isLandscapeOrientation(),
            text = display,
            composing = composingWord,
            sensitive = isSensitiveField,
            copied = previewCopiedBanner
        )
    }

    private fun refreshEmojiPicker() {
        emojiPickerView?.updateState(
            modeTheme = preferences.themeMode,
            isHostNight = isHostNightMode(),
            recents = recentEmojis,
            frequents = frequentEmojis,
            query = emojiQuery,
            searchActive = inlineInputTarget == InlineInputTarget.EMOJI_SEARCH,
            landscape = isLandscapeOrientation()
        )
    }

    private fun refreshToolbar() {
        val filteredClipboard = if (clipboardQuery.isBlank()) {
            allClipboardEntries
        } else {
            val q = clipboardQuery.trim().lowercase()
            allClipboardEntries.filter { it.text.lowercase().contains(q) }
        }
        val filteredQuickText = if (quickTextQuery.isBlank()) {
            allQuickTexts
        } else {
            val q = quickTextQuery.trim().lowercase()
            allQuickTexts.filter {
                it.title.lowercase().contains(q) ||
                    it.content.lowercase().contains(q) ||
                    it.category.lowercase().contains(q)
            }
        }
        topToolbarView?.updateState(
            modeTheme = preferences.themeMode,
            isHostNight = isHostNightMode(),
            collapsed = toolbarCollapsed,
            tab = toolbarTab,
            inlineTarget = inlineInputTarget,
            sensitiveField = isSensitiveField,
            voiceEnabled = preferences.voiceInputEnabled,
            translateEnabled = preferences.directTranslateEnabled,
            numberRowVisible = preferences.showNumberRow,
            floating = preferences.floatingMode,
            method = preferences.vietnameseMethod,
            suggestions = suggestions,
            mathResult = mathResult,
            spellCheckHint = spellCheckHint,
            clipboardItems = filteredClipboard,
            clipboardQuery = clipboardQuery,
            quickTexts = filteredQuickText,
            quickTextQuery = quickTextQuery,
            sourceLangName = app.translationManager.displayNameFor(preferences.translationSourceLang),
            targetLangName = app.translationManager.displayNameFor(preferences.translationTargetLang),
            translateInput = translateInput,
            translateOutput = translateOutput,
            translateStatus = translateStatus,
            translateError = translateError,
            voiceState = voiceState,
            landscape = isLandscapeOrientation(),
            livePreviewVisible = shouldShowLivePreview(),
            isTypingActive = isTypingActive,
            pinnedTools = preferences.pinnedToolbarTools
        )
        refreshLivePreviewBar()
    }

    private fun resetComposingState() {
        composingWord = ""
        composingRawHistory = ""
        previousWord = null
        lastSwipeCommittedLength = 0
        isTypingActive = false
        mathResult = null
        spellCheckHint = null
    }

    private fun commitComposingWord(learnWord: Boolean) {
        val ic = currentInputConnection
        if (composingWord.isNotEmpty()) {
            val committed = composingWord
            ic?.finishComposingText()
            if (learnWord && preferences.personalizedLearningEnabled && !isSensitiveField) {
                val locale = if (preferences.vietnameseMethod == VietnameseMethod.OFF) "en" else "vi"
                serviceScope.launch(Dispatchers.IO) {
                    app.dataRepository.recordLearnedWord(committed, locale)
                }
            }
            previousWord = committed
            composingWord = ""
            composingRawHistory = ""
            spellCheckHint = null
        } else {
            ic?.finishComposingText()
        }
    }

    private fun updateAutoCapState() {
        if (shiftState == ShiftState.CAPS_LOCK && preferences.enableCapsLock) return
        if (!preferences.autoCapitalization || isSensitiveField || fieldHint == FieldLayoutHint.EMAIL || fieldHint == FieldLayoutHint.URL) {
            shiftState = ShiftState.OFF
            keyboardView?.setShiftState(shiftState)
            return
        }
        val ic = currentInputConnection
        val capsMode = ic?.getCursorCapsMode(currentEditorInfo?.inputType ?: 0) ?: 0
        shiftState = if (capsMode != 0) ShiftState.SHIFTED else ShiftState.OFF
        keyboardView?.setShiftState(shiftState)
    }

    private fun updateSuggestions() {
        if (isSensitiveField) {
            suggestions = emptyList()
            mathResult = null
            spellCheckHint = null
            return
        }

        mathResult = if (preferences.mathResultsEnabled && inlineInputTarget == InlineInputTarget.NONE) {
            val before = currentInputConnection?.getTextBeforeCursor(64, 0)?.toString().orEmpty()
            MathEvaluator.evaluateTrailing(before)
        } else {
            null
        }

        if (!preferences.predictiveText) {
            suggestions = emptyList()
            spellCheckHint = null
            return
        }

        val baseList = suggestionEngine.suggest(
            composingWord = composingWord,
            previousWord = previousWord,
            learnedWords = learnedWordsMap,
            maxSuggestions = 3
        )

        val spellFix = if (preferences.spellCheckEnabled && composingWord.length >= 3) {
            suggestionEngine.spellCheckSuggestion(composingWord, learnedWordsMap.keys)
        } else {
            null
        }
        spellCheckHint = spellFix

        suggestions = if (spellFix != null && baseList.none { it.text.equals(spellFix, ignoreCase = true) }) {
            (listOf(SuggestionCandidate(spellFix, isAutocorrect = true, score = 3000.0)) + baseList).take(3)
        } else {
            baseList
        }
    }

    private fun syncClipboardOnActivation() {
        if (!preferences.clipboardHistoryEnabled || isSensitiveField) return
        serviceScope.launch(Dispatchers.IO) {
            app.dataRepository.purgeExpiredClipboard()
        }
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
        runCatching {
            if (!cm.hasPrimaryClip()) return
            val clip = cm.primaryClip ?: return
            if (clip.itemCount <= 0) return
            val text = clip.getItemAt(0)?.coerceToText(this)?.toString() ?: return
            if (text.isBlank()) return
            serviceScope.launch(Dispatchers.IO) {
                app.dataRepository.saveClipboardText(text, preferences.clipboardExpiration)
            }
        }
    }

    /**
     * Moves the cursor safely via getTextBeforeCursor(), getTextAfterCursor(), and setSelection()
     * (with ExtractedText fallback). Never uses commitText() as a cursor movement mechanism.
     */
    internal fun moveCursorTrackpad(ic: InputConnection, steps: Int): Boolean {
        if (steps == 0) return false
        val before = ic.getTextBeforeCursor(1000, 0)
        val after = ic.getTextAfterCursor(1000, 0)
        val extracted = ic.getExtractedText(ExtractedTextRequest(), 0)

        if (extracted != null && extracted.text != null) {
            val len = extracted.text.length
            val cur = extracted.selectionEnd.coerceIn(0, len)
            val target = (cur + steps).coerceIn(0, len)
            return ic.setSelection(target, target)
        }

        if (before != null && before.length < 1000) {
            val cur = before.length
            val total = cur + (after?.length ?: 0)
            val target = (cur + steps).coerceIn(0, total)
            return ic.setSelection(target, target)
        }

        val beforeLen = before?.length ?: 0
        val afterLen = after?.length ?: 0
        val maxPossible = if (steps < 0) beforeLen else afterLen
        val count = kotlin.math.abs(steps).coerceAtMost(maxPossible).coerceAtMost(6)
        if (count <= 0) return false
        val keyCode = if (steps > 0) KeyEvent.KEYCODE_DPAD_RIGHT else KeyEvent.KEYCODE_DPAD_LEFT
        repeat(count) {
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, keyCode))
            ic.sendKeyEvent(KeyEvent(KeyEvent.ACTION_UP, keyCode))
        }
        return true
    }

    /**
     * Handles Backspace on a given InputConnection:
     * - Active composing word -> engine backspace
     * - Active selection -> clear selection
     * - Just-committed swipe word (when deleteSwipeWordEnabled) -> delete entire swiped word
     * - Space after word -> delete space and restore previous word into composing state
     */
    internal fun handleBackspaceWithConnection(ic: InputConnection) {
        if (composingWord.isNotEmpty()) {
            lastSwipeCommittedLength = 0
            val result = vietnameseEngine.processBackspace(
                currentWord = composingWord,
                rawHistory = composingRawHistory,
                config = activeCompositionConfig()
            )
            composingWord = result.composedText
            composingRawHistory = result.rawKeystrokes
            if (composingWord.isEmpty()) {
                ic.commitText("", 1)
            } else {
                ic.setComposingText(composingWord, 1)
            }
            updateSuggestions()
            refreshToolbar()
            return
        }

        val selected = ic.getSelectedText(0)
        if (!selected.isNullOrEmpty()) {
            lastSwipeCommittedLength = 0
            ic.commitText("", 1)
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
            return
        }

        if (preferences.deleteSwipeWordEnabled && lastSwipeCommittedLength > 0) {
            val len = lastSwipeCommittedLength
            lastSwipeCommittedLength = 0
            val trailing = ic.getTextBeforeCursor(len, 0)?.toString().orEmpty()
            if (trailing.length == len) {
                ic.deleteSurroundingText(len, 0)
                updateAutoCapState()
                updateSuggestions()
                refreshToolbar()
                return
            }
        }

        val before = ic.getTextBeforeCursor(64, 0)?.toString().orEmpty()
        if (before.endsWith(" ") &&
            before.length >= 2 &&
            before[before.length - 2].isLetter() &&
            !isSensitiveField &&
            activeCompositionConfig().method != VietnameseMethod.OFF
        ) {
            // Delete the space and restore the preceding word into composing state atomically
            val wordWithoutSpace = before.dropLast(1)
            val restored = wordWithoutSpace.takeLastWhile { it.isLetter() }
            if (restored.isNotEmpty()) {
                ic.beginBatchEdit()
                ic.deleteSurroundingText(1 + restored.length, 0)
                ic.setComposingText(restored, 1)
                ic.endBatchEdit()
                composingWord = restored
                composingRawHistory = restored
                previousWord = null
            } else {
                ic.deleteSurroundingText(1, 0)
            }
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
            return
        }

        if (before.isNotEmpty()) {
            val count = TextTokenizer.lastGraphemeCharCount(before)
            ic.deleteSurroundingText(count, 0)
            if (before.length <= count && composingWord.isEmpty()) {
                isTypingActive = false
            }
        } else {
            ic.deleteSurroundingText(1, 0)
            if (composingWord.isEmpty()) {
                isTypingActive = false
            }
        }
        updateAutoCapState()
        updateSuggestions()
        refreshToolbar()
    }

    internal fun processSwipeWithConnection(
        ic: InputConnection,
        path: List<SwipePoint>,
        keyLayout: List<KeyCoordinate>
    ) {
        if (!preferences.swipeTyping || isSensitiveField || inlineInputTarget != InlineInputTarget.NONE) return
        val candidates = swipeDecoder.decode(path, keyLayout, maxCandidates = 3)
        val top = candidates.firstOrNull() ?: return

        feedbackController.performKeyFeedback(preferences, isSpecialKey = false)

        val second = candidates.getOrNull(1)
        val sameBaseAsSecond = second != null &&
            LocalDictionary.stripVietnameseDiacritics(top.text).equals(
                LocalDictionary.stripVietnameseDiacritics(second.text),
                ignoreCase = true
            )
        val highConfidence = top.confidence >= GeometricSwipeDecoder.AUTO_COMMIT_CONFIDENCE_THRESHOLD &&
            (second == null || sameBaseAsSecond || (top.confidence - second.confidence) >= 0.08f)

        if (!highConfidence) {
            // Low-confidence swipe: show top 3 candidates for manual tap without auto-committing
            lastSwipeCommittedLength = 0
            isTypingActive = true
            suggestions = candidates.take(3)
            toolbarTab = ToolbarTab.SUGGESTIONS
            toolbarCollapsed = false
            refreshToolbar()
            return
        }

        commitComposingWord(learnWord = false)
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val prefixSpace = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        val wordOut = if (shiftState != ShiftState.OFF) {
            top.text.replaceFirstChar { it.uppercaseChar() }
        } else {
            top.text
        }
        val committedText = prefixSpace + wordOut
        ic.commitText(committedText, 1)
        lastSwipeCommittedLength = committedText.length
        previousWord = wordOut
        isTypingActive = true
        if (shiftState == ShiftState.SHIFTED) {
            shiftState = ShiftState.OFF
            keyboardView?.setShiftState(shiftState)
        }
        suggestions = candidates
        refreshToolbar()
    }

    private fun startVoiceRecognition() {
        if (!preferences.voiceInputEnabled) return
        toolbarTab = ToolbarTab.VOICE
        toolbarCollapsed = false
        inlineInputTarget = InlineInputTarget.NONE

        val hasPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO
        ) == PackageManager.PERMISSION_GRANTED
        if (!hasPermission) {
            voiceState = VoiceUiState(
                isListening = false,
                needsMicPermission = true,
                statusMessage = getString(R.string.voice_permission_needed)
            )
            refreshToolbar()
            return
        }

        if (!SpeechRecognizer.isRecognitionAvailable(this)) {
            voiceState = VoiceUiState(
                isListening = false,
                recognizerUnavailable = true,
                statusMessage = "Không tìm thấy dịch vụ nhận diện giọng nói"
            )
            refreshToolbar()
            return
        }

        stopVoiceRecognition(keepPanel = true)
        voiceState = VoiceUiState(
            isListening = true,
            partialText = "",
            statusMessage = getString(R.string.voice_listening)
        )
        refreshToolbar()

        runCatching {
            val recognizer = SpeechRecognizer.createSpeechRecognizer(this)
            speechRecognizer = recognizer
            recognizer.setRecognitionListener(object : RecognitionListener {
                override fun onReadyForSpeech(params: Bundle?) {
                    voiceState = voiceState.copy(isListening = true, statusMessage = getString(R.string.voice_listening))
                    refreshToolbar()
                }
                override fun onBeginningOfSpeech() = Unit
                override fun onRmsChanged(rmsdB: Float) = Unit
                override fun onBufferReceived(buffer: ByteArray?) = Unit
                override fun onEndOfSpeech() {
                    voiceState = voiceState.copy(statusMessage = "Đang xử lý giọng nói…")
                    refreshToolbar()
                }
                override fun onError(error: Int) {
                    val msg = when (error) {
                        SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> getString(R.string.voice_permission_needed)
                        SpeechRecognizer.ERROR_NO_MATCH,
                        SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> "Chưa nghe rõ giọng nói. Vui lòng thử lại."
                        else -> "Không thể nhận diện giọng nói (mã $error)"
                    }
                    voiceState = VoiceUiState(
                        isListening = false,
                        partialText = voiceState.partialText,
                        statusMessage = msg,
                        needsMicPermission = error == SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS
                    )
                    refreshToolbar()
                }
                override fun onResults(results: Bundle?) {
                    val spoken = results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty().trim()
                    if (spoken.isNotEmpty()) {
                        commitVoiceTranscript(spoken)
                    } else if (voiceState.partialText.isNotBlank()) {
                        commitVoiceTranscript(voiceState.partialText.trim())
                    }
                    closeVoicePanel()
                }
                override fun onPartialResults(partialResults: Bundle?) {
                    val partial = partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull().orEmpty()
                    if (partial.isNotEmpty()) {
                        voiceState = voiceState.copy(partialText = partial)
                        refreshToolbar()
                    }
                }
                override fun onEvent(eventType: Int, params: Bundle?) = Unit
            })

            val localeTag = if (preferences.vietnameseMethod == VietnameseMethod.OFF) "en-US" else "vi-VN"
            val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH).apply {
                putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                putExtra(RecognizerIntent.EXTRA_LANGUAGE, localeTag)
                putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 1)
            }
            recognizer.startListening(intent)
        }.onFailure {
            voiceState = VoiceUiState(
                isListening = false,
                recognizerUnavailable = true,
                statusMessage = "Không thể khởi chạy bộ nhận diện giọng nói"
            )
            refreshToolbar()
        }
    }

    private fun commitVoiceTranscript(text: String) {
        val clean = text.trim()
        if (clean.isEmpty()) return
        val ic = currentInputConnection ?: return
        commitComposingWord(learnWord = !isSensitiveField)
        val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
        val prefix = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
        ic.commitText("$prefix$clean ", 1)
        lastSwipeCommittedLength = 0
        previousWord = clean.substringAfterLast(' ')
        updateAutoCapState()
        updateSuggestions()
    }

    private fun stopVoiceRecognition(keepPanel: Boolean = false) {
        runCatching {
            speechRecognizer?.cancel()
            speechRecognizer?.destroy()
        }
        speechRecognizer = null
        if (!keepPanel) {
            voiceState = VoiceUiState()
        }
    }

    private fun closeVoicePanel() {
        stopVoiceRecognition()
        toolbarTab = ToolbarTab.SUGGESTIONS
        toolbarCollapsed = !preferences.showToolbar
        refreshToolbar()
    }

    private val keyboardListener = object : IosKeyboardView.Listener {
        override fun onCharacterKey(ch: Char) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            if (inlineInputTarget != InlineInputTarget.NONE) {
                handleInlineCharInput(ch)
                return
            }

            val ic = currentInputConnection ?: return
            val config = activeCompositionConfig()
            val result = vietnameseEngine.processChar(
                currentWord = composingWord,
                rawHistory = composingRawHistory,
                ch = ch,
                config = config
            )
            composingWord = result.composedText
            composingRawHistory = result.rawKeystrokes
            isTypingActive = true
            ic.setComposingText(composingWord, 1)

            if (shiftState == ShiftState.SHIFTED) {
                shiftState = ShiftState.OFF
                keyboardView?.setShiftState(shiftState)
            }
            updateSuggestions()
            refreshToolbar()
        }

        override fun onTextOutput(text: String) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            if (inlineInputTarget != InlineInputTarget.NONE) {
                handleInlineTextInput(text)
                return
            }

            val ic = currentInputConnection ?: return
            if (text.length == 1 && text[0].isDigit() && activeCompositionConfig().method == VietnameseMethod.VNI && composingWord.isNotEmpty()) {
                val result = vietnameseEngine.processChar(
                    currentWord = composingWord,
                    rawHistory = composingRawHistory,
                    ch = text[0],
                    config = activeCompositionConfig()
                )
                if (result.consumedKey) {
                    composingWord = result.composedText
                    composingRawHistory = result.rawKeystrokes
                    isTypingActive = true
                    ic.setComposingText(composingWord, 1)
                    updateSuggestions()
                    refreshToolbar()
                    return
                }
            }

            commitComposingWord(learnWord = !isSensitiveField)

            var outText = text
            if (preferences.smartPunctuationEnabled &&
                (fieldHint == FieldLayoutHint.STANDARD || fieldHint == FieldLayoutHint.SEARCH)
            ) {
                val before = ic.getTextBeforeCursor(2, 0)?.toString().orEmpty()
                if (text in SMART_PUNCTUATIONS) {
                    if (before.endsWith(" ") && before.length >= 2 && !before[before.length - 2].isWhitespace()) {
                        ic.deleteSurroundingText(1, 0)
                    }
                } else if (text == "-" && before.endsWith("-")) {
                    ic.deleteSurroundingText(1, 0)
                    outText = "—"
                }
            }

            ic.commitText(outText, 1)
            isTypingActive = outText.any { it.isLetterOrDigit() || "+-*/=()".contains(it) }
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }

        override fun onBackspace() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            if (inlineInputTarget != InlineInputTarget.NONE) {
                handleInlineBackspace()
                return
            }

            val ic = currentInputConnection ?: return
            handleBackspaceWithConnection(ic)
        }

        override fun onSpaceTap(isDoubleTap: Boolean) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            if (inlineInputTarget != InlineInputTarget.NONE) {
                handleInlineTextInput(" ")
                return
            }

            val ic = currentInputConnection ?: return
            if (isDoubleTap && composingWord.isEmpty()) {
                val before = ic.getTextBeforeCursor(3, 0)?.toString().orEmpty()
                if (before.endsWith(" ") && before.length >= 2 && before[before.length - 2].isLetterOrDigit()) {
                    ic.finishComposingText()
                    ic.deleteSurroundingText(1, 0)
                    ic.commitText(". ", 1)
                    updateAutoCapState()
                    updateSuggestions()
                    refreshToolbar()
                    return
                }
            }

            if (composingWord.isNotEmpty()) {
                var finalWord = composingWord
                if (preferences.autoCorrection && !isSensitiveField) {
                    val ac = suggestionEngine.checkAutocorrect(finalWord, learnedWordsMap.keys)
                    if (ac.replacement != null) {
                        finalWord = ac.replacement
                        ic.setComposingText(finalWord, 1)
                    }
                }
                composingWord = finalWord
                commitComposingWord(learnWord = !isSensitiveField)
            } else {
                ic.finishComposingText()
            }

            ic.commitText(" ", 1)
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }

        override fun onEnterAction() {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            if (inlineInputTarget == InlineInputTarget.TRANSLATE_SOURCE) {
                insertAndFinalizeTranslation()
                return
            }
            if (inlineInputTarget != InlineInputTarget.NONE) {
                inlineInputTarget = InlineInputTarget.NONE
                refreshToolbar()
                return
            }

            commitComposingWord(learnWord = !isSensitiveField)
            val ic = currentInputConnection ?: return
            val info = currentEditorInfo
            val action = (info?.imeOptions ?: 0) and EditorInfo.IME_MASK_ACTION
            val noEnter = ((info?.imeOptions ?: 0) and EditorInfo.IME_FLAG_NO_ENTER_ACTION) != 0

            if (!noEnter && action != EditorInfo.IME_ACTION_NONE && action != EditorInfo.IME_ACTION_UNSPECIFIED) {
                if (!ic.performEditorAction(action)) {
                    ic.commitText("\n", 1)
                }
            } else {
                ic.commitText("\n", 1)
            }
            isTypingActive = false
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }

        override fun onShiftTap(newState: ShiftState) {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            shiftState = if (!preferences.enableCapsLock && newState == ShiftState.CAPS_LOCK) {
                ShiftState.OFF
            } else {
                newState
            }
        }

        override fun onModeChange(mode: KeyboardLayoutMode) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            commitComposingWord(learnWord = !isSensitiveField)
            layoutMode = mode
            refreshUi()
        }

        override fun onGlobeTap() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            cycleLanguageMethod()
        }

        override fun onSwipeCompleted(path: List<SwipePoint>, keyLayout: List<KeyCoordinate>) {
            val ic = currentInputConnection ?: return
            processSwipeWithConnection(ic, path, keyLayout)
        }

        override fun onTrackpadStart() {
            lastSwipeCommittedLength = 0
            feedbackController.performTrackpadTick(preferences)
            commitComposingWord(learnWord = !isSensitiveField)
        }

        override fun onTrackpadMove(steps: Int) {
            val ic = currentInputConnection ?: return
            if (steps == 0) return
            feedbackController.performTrackpadTick(preferences)
            moveCursorTrackpad(ic, steps)
        }

        override fun onTrackpadEnd() {
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }
    }

    private fun cycleLanguageMethod() {
        val next = when (preferences.vietnameseMethod) {
            VietnameseMethod.TELEX -> VietnameseMethod.VNI
            VietnameseMethod.VNI -> VietnameseMethod.OFF
            VietnameseMethod.OFF -> VietnameseMethod.TELEX
        }
        serviceScope.launch {
            app.preferencesRepository.setVietnameseMethod(next)
        }
    }

    private fun handleInlineCharInput(ch: Char) {
        val config = activeCompositionConfig()
        when (inlineInputTarget) {
            InlineInputTarget.CLIPBOARD_SEARCH -> {
                val lastWord = clipboardQuery.substringAfterLast(' ')
                val prefix = clipboardQuery.dropLast(lastWord.length)
                clipboardQuery = prefix + vietnameseEngine.processChar(lastWord, lastWord, ch, config).composedText
            }
            InlineInputTarget.QUICK_TEXT_SEARCH -> {
                val lastWord = quickTextQuery.substringAfterLast(' ')
                val prefix = quickTextQuery.dropLast(lastWord.length)
                quickTextQuery = prefix + vietnameseEngine.processChar(lastWord, lastWord, ch, config).composedText
            }
            InlineInputTarget.TRANSLATE_SOURCE -> {
                val lastWord = translateInput.substringAfterLast(' ')
                val prefix = translateInput.dropLast(lastWord.length)
                translateInput = prefix + vietnameseEngine.processChar(lastWord, lastWord, ch, config).composedText
                scheduleLiveTranslation(immediate = false)
            }
            InlineInputTarget.EMOJI_SEARCH -> {
                emojiQuery += ch
                refreshEmojiPicker()
            }
            InlineInputTarget.NONE -> Unit
        }
        if (shiftState == ShiftState.SHIFTED) {
            shiftState = ShiftState.OFF
            keyboardView?.setShiftState(shiftState)
        }
        refreshToolbar()
    }

    private fun handleInlineTextInput(text: String) {
        when (inlineInputTarget) {
            InlineInputTarget.CLIPBOARD_SEARCH -> clipboardQuery += text
            InlineInputTarget.QUICK_TEXT_SEARCH -> quickTextQuery += text
            InlineInputTarget.TRANSLATE_SOURCE -> {
                translateInput += text
                scheduleLiveTranslation(immediate = false)
            }
            InlineInputTarget.EMOJI_SEARCH -> {
                emojiQuery += text
                refreshEmojiPicker()
            }
            InlineInputTarget.NONE -> Unit
        }
        refreshToolbar()
    }

    private fun handleInlineBackspace() {
        when (inlineInputTarget) {
            InlineInputTarget.CLIPBOARD_SEARCH -> clipboardQuery = TextTokenizer.dropLastGrapheme(clipboardQuery)
            InlineInputTarget.QUICK_TEXT_SEARCH -> quickTextQuery = TextTokenizer.dropLastGrapheme(quickTextQuery)
            InlineInputTarget.TRANSLATE_SOURCE -> {
                translateInput = TextTokenizer.dropLastGrapheme(translateInput)
                scheduleLiveTranslation(immediate = false)
            }
            InlineInputTarget.EMOJI_SEARCH -> {
                emojiQuery = TextTokenizer.dropLastGrapheme(emojiQuery)
                refreshEmojiPicker()
            }
            InlineInputTarget.NONE -> Unit
        }
        refreshToolbar()
    }

    private val emojiListener = object : EmojiPickerView.Listener {
        override fun onEmojiSelected(emoji: String) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            commitComposingWord(learnWord = !isSensitiveField)
            currentInputConnection?.commitText(emoji, 1)
            if (!isSensitiveField) {
                serviceScope.launch(Dispatchers.IO) {
                    app.dataRepository.recordEmojiUsage(emoji)
                }
            }
        }

        override fun onBackspace() {
            keyboardListener.onBackspace()
        }

        override fun onCloseEmoji() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            inlineInputTarget = InlineInputTarget.NONE
            emojiQuery = ""
            layoutMode = KeyboardLayoutMode.QWERTY
            refreshUi()
        }

        override fun onSearchToggle(active: Boolean) {
            inlineInputTarget = if (active) InlineInputTarget.EMOJI_SEARCH else InlineInputTarget.NONE
            if (!active) emojiQuery = ""
            refreshUi()
        }
    }

    private val toolbarListener = object : TopToolbarView.Listener {
        override fun onToggleQuickToolsGrid() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            if (toolbarTab == ToolbarTab.QUICK_TOOLS && !toolbarCollapsed) {
                toolbarTab = ToolbarTab.SUGGESTIONS
                toolbarCollapsed = !preferences.showToolbar
                inlineInputTarget = InlineInputTarget.NONE
            } else {
                stopVoiceRecognition()
                toolbarTab = ToolbarTab.QUICK_TOOLS
                toolbarCollapsed = false
                inlineInputTarget = InlineInputTarget.NONE
            }
            refreshToolbar()
        }

        override fun onCloseExpandedPanel() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            stopVoiceRecognition()
            if (toolbarTab == ToolbarTab.TRANSLATE) {
                closeTranslatePanel(finalize = true)
                return
            }
            toolbarTab = ToolbarTab.SUGGESTIONS
            toolbarCollapsed = !preferences.showToolbar
            inlineInputTarget = InlineInputTarget.NONE
            refreshToolbar()
        }

        override fun onQuickToolSelected(item: ToolbarTool) {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            when (item) {
                ToolbarTool.EDIT_TOOLS -> {
                    toolbarTab = ToolbarTab.TOOLS
                    toolbarCollapsed = false
                    inlineInputTarget = InlineInputTarget.NONE
                    refreshToolbar()
                }
                ToolbarTool.TRANSLATE -> {
                    if (preferences.directTranslateEnabled) {
                        if (toolbarTab == ToolbarTab.TRANSLATE && !toolbarCollapsed) {
                            closeTranslatePanel(finalize = true)
                        } else {
                            openTranslatePanel()
                        }
                    }
                }
                ToolbarTool.FLOATING -> {
                    val next = !preferences.floatingMode
                    serviceScope.launch { app.preferencesRepository.setFloatingMode(next) }
                }
                ToolbarTool.LANGUAGE -> {
                    cycleLanguageMethod()
                }
                ToolbarTool.CLIPBOARD -> {
                    toolbarTab = ToolbarTab.CLIPBOARD
                    toolbarCollapsed = false
                    inlineInputTarget = InlineInputTarget.NONE
                    syncClipboardOnActivation()
                    refreshToolbar()
                }
                ToolbarTool.QUICK_TEXT -> {
                    toolbarTab = ToolbarTab.TOOLS
                    toolbarCollapsed = false
                    inlineInputTarget = InlineInputTarget.QUICK_TEXT_SEARCH
                    refreshToolbar()
                }
                ToolbarTool.THEME -> {
                    val next = when (preferences.themeMode) {
                        ThemeMode.SYSTEM -> ThemeMode.LIGHT
                        ThemeMode.LIGHT -> ThemeMode.DARK
                        ThemeMode.DARK -> ThemeMode.SYSTEM
                    }
                    serviceScope.launch { app.preferencesRepository.setThemeMode(next) }
                }
                ToolbarTool.NUMBER_ROW -> {
                    val next = !preferences.showNumberRow
                    serviceScope.launch { app.preferencesRepository.setShowNumberRow(next) }
                }
                ToolbarTool.LIVE_PREVIEW -> {
                    if (isLandscapeOrientation()) {
                        if (shouldShowLivePreview()) {
                            sessionPreviewHidden = true
                            sessionPreviewForceShow = false
                        } else {
                            sessionPreviewHidden = false
                            sessionPreviewForceShow = true
                        }
                        refreshUi()
                    } else {
                        val next = if (preferences.livePreviewMode == LivePreviewMode.AUTO_LANDSCAPE) {
                            LivePreviewMode.OFF
                        } else {
                            LivePreviewMode.AUTO_LANDSCAPE
                        }
                        serviceScope.launch { app.preferencesRepository.setLivePreviewMode(next) }
                    }
                }
            }
        }

        override fun onVoiceMicClicked() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            if (toolbarTab == ToolbarTab.VOICE && voiceState.isListening) {
                closeVoicePanel()
            } else {
                startVoiceRecognition()
            }
        }

        override fun onVoiceCancelClicked() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            closeVoicePanel()
        }

        override fun onVoiceDoneClicked() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            val text = voiceState.partialText.trim()
            if (text.isNotEmpty()) {
                commitVoiceTranscript(text)
            }
            closeVoicePanel()
        }

        override fun onVoiceRequestPermissionClicked() {
            closeVoicePanel()
            val intent = Intent(this@IosInputMethodService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                putExtra(MainActivity.EXTRA_REQUEST_MIC_PERMISSION, true)
            }
            startActivity(intent)
        }

        override fun onVoiceSwitchImeClicked() {
            closeVoicePanel()
            showSystemImePicker()
        }

        override fun onSuggestionClicked(candidate: SuggestionCandidate) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            val ic = currentInputConnection ?: return
            if (composingWord.isNotEmpty()) {
                ic.setComposingText(candidate.text, 1)
                composingWord = candidate.text
                commitComposingWord(learnWord = !isSensitiveField)
                ic.commitText(" ", 1)
            } else {
                ic.finishComposingText()
                val before = ic.getTextBeforeCursor(1, 0)?.toString().orEmpty()
                val prefix = if (before.isNotEmpty() && !before.last().isWhitespace()) " " else ""
                ic.commitText("$prefix${candidate.text} ", 1)
                previousWord = candidate.text
                if (preferences.personalizedLearningEnabled && !isSensitiveField) {
                    val locale = if (preferences.vietnameseMethod == VietnameseMethod.OFF) "en" else "vi"
                    serviceScope.launch(Dispatchers.IO) {
                        app.dataRepository.recordLearnedWord(candidate.text, locale)
                    }
                }
            }
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }

        override fun onMathResultClicked(result: MathEvalResult) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            val ic = currentInputConnection ?: return
            commitComposingWord(learnWord = false)
            ic.commitText(result.insertText, 1)
            mathResult = null
            updateAutoCapState()
            updateSuggestions()
            refreshToolbar()
        }

        override fun onInlineTargetChanged(target: InlineInputTarget) {
            inlineInputTarget = target
            if (layoutMode == KeyboardLayoutMode.EMOJI) {
                layoutMode = KeyboardLayoutMode.QWERTY
            }
            refreshUi()
        }

        override fun onClipboardInsert(entry: ClipboardEntry) {
            if (isSensitiveField) return
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            commitComposingWord(learnWord = !isSensitiveField)
            currentInputConnection?.commitText(entry.text, 1)
        }

        override fun onClipboardPinToggle(entry: ClipboardEntry) {
            serviceScope.launch(Dispatchers.IO) {
                app.dataRepository.togglePin(entry, preferences.clipboardExpiration)
            }
        }

        override fun onClipboardDelete(entry: ClipboardEntry) {
            serviceScope.launch(Dispatchers.IO) {
                app.dataRepository.deleteClipboardEntry(entry.id)
            }
        }

        override fun onClipboardClearUnpinned() {
            serviceScope.launch(Dispatchers.IO) {
                app.dataRepository.clearUnpinnedClipboard()
            }
        }

        override fun onTranslateSwapLanguages() {
            val (nextSource, nextTarget) = app.translationManager.swapPair(
                preferences.translationSourceLang,
                preferences.translationTargetLang
            )
            serviceScope.launch {
                app.preferencesRepository.setTranslationLanguages(nextSource, nextTarget)
            }
            if (translateInput.isNotBlank()) {
                scheduleLiveTranslation(
                    immediate = true,
                    sourceOverride = nextSource,
                    targetOverride = nextTarget
                )
            }
        }

        override fun onTranslateCycleSource() {
            val langs = app.translationManager.supportedSourceLanguages
            val idx = langs.indexOfFirst { it.code == preferences.translationSourceLang }
            val next = langs[(idx + 1) % langs.size]
            serviceScope.launch {
                app.preferencesRepository.setTranslationLanguages(next.code, preferences.translationTargetLang)
            }
            if (translateInput.isNotBlank()) {
                scheduleLiveTranslation(
                    immediate = true,
                    sourceOverride = next.code,
                    targetOverride = preferences.translationTargetLang
                )
            }
        }

        override fun onTranslateCycleTarget() {
            val langs = app.translationManager.supportedTargetLanguages
            val idx = langs.indexOfFirst { it.code == preferences.translationTargetLang }
            val next = langs[(idx + 1) % langs.size]
            serviceScope.launch {
                app.preferencesRepository.setTranslationLanguages(preferences.translationSourceLang, next.code)
            }
            if (translateInput.isNotBlank()) {
                scheduleLiveTranslation(
                    immediate = true,
                    sourceOverride = preferences.translationSourceLang,
                    targetOverride = next.code
                )
            }
        }

        override fun onTranslatePasteClicked() {
            if (isSensitiveField) return
            val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager ?: return
            runCatching {
                val txt = cm.primaryClip?.getItemAt(0)?.coerceToText(this@IosInputMethodService)?.toString().orEmpty()
                if (txt.isNotBlank()) {
                    translateInput = txt
                    translateError = null
                    inlineInputTarget = InlineInputTarget.TRANSLATE_SOURCE
                    refreshToolbar()
                    scheduleLiveTranslation(immediate = true)
                }
            }
        }

        override fun onTranslateInsertClicked() {
            insertAndFinalizeTranslation()
        }

        override fun onTranslateClearClicked() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            translateJob?.cancel()
            translateInput = ""
            translateOutput = ""
            translateStatus = null
            translateError = null
            currentInputConnection?.let { syncTranslationToHost(it, "") }
            inlineInputTarget = InlineInputTarget.TRANSLATE_SOURCE
            refreshToolbar()
        }

        override fun onEditToolAction(action: EditToolAction) {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            val ic = currentInputConnection ?: return
            commitComposingWord(learnWord = !isSensitiveField)
            when (action) {
                EditToolAction.SELECT_ALL -> ic.performContextMenuAction(android.R.id.selectAll)
                EditToolAction.COPY -> ic.performContextMenuAction(android.R.id.copy)
                EditToolAction.CUT -> ic.performContextMenuAction(android.R.id.cut)
                EditToolAction.PASTE -> ic.performContextMenuAction(android.R.id.paste)
                EditToolAction.UNDO -> {
                    val handled = ic.performContextMenuAction(android.R.id.undo)
                    if (!handled) sendCtrlKey(ic, KeyEvent.KEYCODE_Z, shift = false)
                }
                EditToolAction.REDO -> {
                    val handled = ic.performContextMenuAction(android.R.id.redo)
                    if (!handled) sendCtrlKey(ic, KeyEvent.KEYCODE_Z, shift = true)
                }
            }
        }

        override fun onQuickTextInsert(snippet: QuickTextSnippet) {
            lastSwipeCommittedLength = 0
            feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
            commitComposingWord(learnWord = !isSensitiveField)
            currentInputConnection?.commitText(snippet.content, 1)
        }

        override fun onOpenSettings() {
            val intent = Intent(this@IosInputMethodService, MainActivity::class.java).apply {
                addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            }
            startActivity(intent)
        }
    }

    private val livePreviewListener = object : LivePreviewBarView.Listener {
        override fun onLivePreviewClear() {
            val ic = currentInputConnection ?: return
            clearTextWithConnection(ic)
        }

        override fun onLivePreviewCopy() {
            val ic = currentInputConnection ?: return
            copyLivePreviewWithConnection(ic)
        }

        override fun onLivePreviewHide() {
            feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
            sessionPreviewHidden = true
            sessionPreviewForceShow = false
            refreshUi()
        }
    }

    internal fun clearTextWithConnection(ic: InputConnection) {
        feedbackController.performKeyFeedback(preferences, isSpecialKey = true)
        ic.beginBatchEdit()
        ic.finishComposingText()
        val beforeLen = ic.getTextBeforeCursor(1000, 0)?.length ?: 0
        val afterLen = ic.getTextAfterCursor(1000, 0)?.length ?: 0
        if (beforeLen > 0 || afterLen > 0) {
            ic.deleteSurroundingText(beforeLen, afterLen)
        }
        ic.endBatchEdit()
        resetComposingState()
        updateAutoCapState()
        updateSuggestions()
        refreshUi()
        refreshLivePreviewBar(ic)
    }

    internal fun copyLivePreviewWithConnection(ic: InputConnection): String? {
        if (isSensitiveField) return null
        val before = ic.getTextBeforeCursor(1000, 0)?.toString().orEmpty()
        val after = ic.getTextAfterCursor(1000, 0)?.toString().orEmpty()
        val full = (before + after).ifEmpty { composingWord }
        if (full.isEmpty()) return null

        feedbackController.performKeyFeedback(preferences, isSpecialKey = false)
        val cm = getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText("IOS Keyboard", full))
        previewCopiedBanner = true
        previewHandler.removeCallbacks(resetCopiedBannerRunnable)
        previewHandler.postDelayed(resetCopiedBannerRunnable, 1400L)
        refreshLivePreviewBar(ic)
        return full
    }

    private fun openTranslatePanel() {
        stopVoiceRecognition()
        commitComposingWord(learnWord = !isSensitiveField)
        if (layoutMode == KeyboardLayoutMode.EMOJI) {
            layoutMode = KeyboardLayoutMode.QWERTY
        }
        val selected = currentInputConnection?.getSelectedText(0)?.toString().orEmpty().trim()
        if (translateInput.isEmpty() && selected.isNotEmpty()) {
            translateInput = selected
            lastSyncedTranslation = ""
        }
        toolbarTab = ToolbarTab.TRANSLATE
        toolbarCollapsed = false
        inlineInputTarget = InlineInputTarget.TRANSLATE_SOURCE
        translateError = null
        refreshUi()
        if (translateInput.isNotBlank()) {
            scheduleLiveTranslation(immediate = true)
        }
    }

    private fun closeTranslatePanel(finalize: Boolean) {
        if (finalize) {
            lastSyncedTranslation = ""
        }
        resetTranslateSession(clearDraft = finalize)
        toolbarTab = ToolbarTab.SUGGESTIONS
        toolbarCollapsed = !preferences.showToolbar
        inlineInputTarget = InlineInputTarget.NONE
        updateAutoCapState()
        updateSuggestions()
        refreshUi()
    }

    private fun resetTranslateSession(clearDraft: Boolean) {
        translateJob?.cancel()
        translateJob = null
        translateStatus = null
        translateError = null
        lastSyncedTranslation = ""
        if (clearDraft) {
            translateInput = ""
            translateOutput = ""
        }
    }

    private fun scheduleLiveTranslation(
        immediate: Boolean,
        sourceOverride: String? = null,
        targetOverride: String? = null
    ) {
        translateJob?.cancel()
        val query = translateInput
        if (query.isBlank()) {
            translateOutput = ""
            translateStatus = null
            translateError = null
            currentInputConnection?.let { syncTranslationToHost(it, "") }
            refreshToolbar()
            return
        }

        val src = sourceOverride ?: preferences.translationSourceLang
        val dst = targetOverride ?: preferences.translationTargetLang
        translateError = null
        translateJob = serviceScope.launch {
            if (!immediate) {
                delay(400L)
            }
            if (translateInput != query) return@launch

            val result = app.translationManager.translate(
                text = query,
                sourceCode = src,
                targetCode = dst,
                onStatus = { status ->
                    translateStatus = when (status) {
                        TranslationStatus.DOWNLOADING_MODEL -> getString(R.string.translate_downloading_model)
                        TranslationStatus.TRANSLATING -> getString(R.string.translate_translating)
                        TranslationStatus.IDLE -> null
                    }
                    refreshToolbar()
                }
            )
            if (translateInput != query) return@launch
            translateStatus = null

            when (result) {
                is LiveTranslationResult.Success -> {
                    translateError = null
                    translateOutput = result.translatedText
                    currentInputConnection?.let { ic ->
                        syncTranslationToHost(ic, result.translatedText)
                    }
                }
                is LiveTranslationResult.Error -> {
                    translateError = result.message
                }
            }
            refreshToolbar()
        }
    }

    private fun insertAndFinalizeTranslation() {
        val currentQuery = translateInput.trim()
        if (currentQuery.isEmpty()) {
            closeTranslatePanel(finalize = true)
            return
        }
        val readyText = translateOutput.trim()
        if (readyText.isNotEmpty()) {
            currentInputConnection?.let { ic ->
                if (lastSyncedTranslation != readyText) {
                    syncTranslationToHost(ic, readyText)
                }
            }
            closeTranslatePanel(finalize = true)
            return
        }

        // User tapped Insert before debounce finished: run immediately then commit
        translateJob?.cancel()
        val src = preferences.translationSourceLang
        val dst = preferences.translationTargetLang
        translateError = null
        translateStatus = getString(R.string.translate_translating)
        refreshToolbar()
        translateJob = serviceScope.launch {
            val result = app.translationManager.translate(
                text = currentQuery,
                sourceCode = src,
                targetCode = dst
            )
            translateStatus = null
            when (result) {
                is LiveTranslationResult.Success -> {
                    translateError = null
                    translateOutput = result.translatedText
                    currentInputConnection?.let { ic ->
                        syncTranslationToHost(ic, result.translatedText)
                    }
                    closeTranslatePanel(finalize = true)
                }
                is LiveTranslationResult.Error -> {
                    translateError = result.message
                    refreshToolbar()
                }
            }
        }
    }

    internal fun syncTranslationToHost(ic: InputConnection, newText: String) {
        ic.beginBatchEdit()
        ic.finishComposingText()
        if (lastSyncedTranslation.isNotEmpty()) {
            val before = ic.getTextBeforeCursor(lastSyncedTranslation.length, 0)?.toString().orEmpty()
            if (before == lastSyncedTranslation) {
                ic.deleteSurroundingText(lastSyncedTranslation.length, 0)
            }
        }
        if (newText.isNotEmpty()) {
            ic.commitText(newText, 1)
        }
        ic.endBatchEdit()
        lastSyncedTranslation = newText
        refreshLivePreviewBar(ic)
    }

    private fun sendCtrlKey(ic: InputConnection, keyCode: Int, shift: Boolean) {
        val meta = KeyEvent.META_CTRL_ON or KeyEvent.META_CTRL_LEFT_ON or
            (if (shift) KeyEvent.META_SHIFT_ON or KeyEvent.META_SHIFT_LEFT_ON else 0)
        val now = System.currentTimeMillis()
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_DOWN, keyCode, 0, meta))
        ic.sendKeyEvent(KeyEvent(now, now, KeyEvent.ACTION_UP, keyCode, 0, meta))
    }

    fun showSystemImePicker() {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
        imm?.showInputMethodPicker()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dpF(value: Float): Float = value * resources.displayMetrics.density

    private companion object {
        val SMART_PUNCTUATIONS = setOf(",", ".", "!", "?", ";", ":")
    }
}
