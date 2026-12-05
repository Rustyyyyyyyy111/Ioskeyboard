package com.example.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.TextUtils
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.data.db.ClipboardEntry
import com.example.data.db.QuickTextSnippet
import com.example.data.prefs.OneHandedMode
import com.example.data.prefs.ThemeMode
import com.example.data.prefs.VietnameseMethod
import com.example.engine.api.SuggestionCandidate
import com.example.engine.impl.MathEvalResult

enum class ToolbarTab {
    SUGGESTIONS,
    QUICK_TOOLS,
    CLIPBOARD,
    TRANSLATE,
    TOOLS,
    VOICE
}

enum class InlineInputTarget {
    NONE,
    CLIPBOARD_SEARCH,
    TRANSLATE_SOURCE,
    QUICK_TEXT_SEARCH,
    EMOJI_SEARCH
}

enum class EditToolAction {
    SELECT_ALL,
    COPY,
    CUT,
    PASTE,
    UNDO,
    REDO
}

enum class QuickToolItem {
    ONE_HANDED,
    EDIT_TOOLS,
    TRANSLATE,
    FLOATING,
    LANGUAGE,
    CLIPBOARD,
    QUICK_TEXT,
    THEME,
    NUMBER_ROW,
    LIVE_PREVIEW
}

data class VoiceUiState(
    val isListening: Boolean = false,
    val partialText: String = "",
    val statusMessage: String? = null,
    val needsMicPermission: Boolean = false,
    val recognizerUnavailable: Boolean = false
)

class TopToolbarView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onToggleQuickToolsGrid()
        fun onCloseExpandedPanel()
        fun onQuickToolSelected(item: QuickToolItem)
        fun onVoiceMicClicked()
        fun onVoiceCancelClicked()
        fun onVoiceDoneClicked()
        fun onVoiceRequestPermissionClicked()
        fun onVoiceSwitchImeClicked()
        fun onSuggestionClicked(candidate: SuggestionCandidate)
        fun onMathResultClicked(result: MathEvalResult)
        fun onInlineTargetChanged(target: InlineInputTarget)
        fun onClipboardInsert(entry: ClipboardEntry)
        fun onClipboardPinToggle(entry: ClipboardEntry)
        fun onClipboardDelete(entry: ClipboardEntry)
        fun onClipboardClearUnpinned()
        fun onTranslateSwapLanguages()
        fun onTranslateCycleSource()
        fun onTranslateCycleTarget()
        fun onTranslatePasteClicked()
        fun onTranslateRunClicked()
        fun onEditToolAction(action: EditToolAction)
        fun onQuickTextInsert(snippet: QuickTextSnippet)
        fun onOpenSettings()
    }

    var listener: Listener? = null

    private var themeMode: ThemeMode = ThemeMode.SYSTEM
    private var hostNightMode: Boolean = false
    private var isCollapsed: Boolean = false
    private var activeTab: ToolbarTab = ToolbarTab.SUGGESTIONS
    private var activeInlineTarget: InlineInputTarget = InlineInputTarget.NONE
    private var isSensitiveField: Boolean = false

    private var voiceInputEnabled: Boolean = true
    private var directTranslateEnabled: Boolean = true
    private var showNumberRow: Boolean = true
    private var oneHandedMode: OneHandedMode = OneHandedMode.OFF
    private var floatingMode: Boolean = false
    private var vietnameseMethod: VietnameseMethod = VietnameseMethod.TELEX
    private var isLandscape: Boolean = false
    private var livePreviewActive: Boolean = false

    private var suggestions: List<SuggestionCandidate> = emptyList()
    private var mathResult: MathEvalResult? = null
    private var spellCheckHint: String? = null
    private var clipboardItems: List<ClipboardEntry> = emptyList()
    private var clipboardQuery: String = ""
    private var quickTexts: List<QuickTextSnippet> = emptyList()
    private var quickTextQuery: String = ""

    private var translateSourceName: String = "Tiếng Việt"
    private var translateTargetName: String = "Tiếng Anh"
    private var translateInputText: String = ""
    private var translateOutputText: String = ""
    private var translateError: String? = null
    private var voiceState: VoiceUiState = VoiceUiState()

    // Single compact ~40dp top bar (Left: [⊞], Center: 3 suggestion/math chips, Right: [🎤] / [✕])
    private val headerBar = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(6), dp(3), dp(6), dp(3))
    }

    private val gridButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_toolbar_grid)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(7), dp(7), dp(7), dp(7))
        contentDescription = context.getString(R.string.tools_grid_title)
        setOnClickListener { listener?.onToggleQuickToolsGrid() }
    }

    private val headerCenterContainer = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(4), 0, dp(4), 0)
    }

    private val expandedHeaderTitle = TextView(context).apply {
        textSize = 13f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.END
        setPadding(dp(4), 0, dp(4), 0)
    }

    private val settingsButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_toolbar_settings)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(7), dp(7), dp(7), dp(7))
        contentDescription = "Mở Cài đặt bàn phím"
        setOnClickListener { listener?.onOpenSettings() }
    }

    private val closePanelButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_toolbar_close)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(7), dp(7), dp(7), dp(7))
        contentDescription = "Đóng bảng công cụ"
        visibility = GONE
        setOnClickListener { listener?.onCloseExpandedPanel() }
    }

    private val micButton = ImageView(context).apply {
        setImageResource(R.drawable.ic_toolbar_mic)
        scaleType = ImageView.ScaleType.CENTER_INSIDE
        setPadding(dp(7), dp(7), dp(7), dp(7))
        contentDescription = "Nhập liệu bằng giọng nói"
        setOnClickListener { listener?.onVoiceMicClicked() }
    }

    private val contentContainer = LinearLayout(context).apply {
        orientation = VERTICAL
    }

    // Quick Tools Drawer (3x3 Gboard-style grid)
    private val quickToolsPanel = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(8))
    }

    // Voice Input Listening Panel
    private val voicePanel = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(10), dp(8), dp(10), dp(10))
    }
    private val voiceStatusDot = View(context)
    private val voiceStatusLabel = TextView(context).apply {
        textSize = 13f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
    }
    private val voiceTranscriptText = TextView(context).apply {
        textSize = 14f
        maxLines = 3
        ellipsize = TextUtils.TruncateAt.START
        setPadding(dp(10), dp(8), dp(10), dp(8))
    }
    private val voiceActionsRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.END or Gravity.CENTER_VERTICAL
    }
    private val voiceGrantPermissionBtn = TextView(context).apply {
        text = context.getString(R.string.voice_grant_in_app)
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { listener?.onVoiceRequestPermissionClicked() }
    }
    private val voiceSwitchImeBtn = TextView(context).apply {
        text = context.getString(R.string.voice_switch_ime)
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { listener?.onVoiceSwitchImeClicked() }
    }
    private val voiceCancelBtn = TextView(context).apply {
        text = context.getString(R.string.voice_cancel)
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        setOnClickListener { listener?.onVoiceCancelClicked() }
    }
    private val voiceDoneBtn = TextView(context).apply {
        text = context.getString(R.string.voice_done)
        textSize = 12.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(14), dp(6), dp(14), dp(6))
        setOnClickListener { listener?.onVoiceDoneClicked() }
    }

    // Clipboard panel
    private val clipboardPanel = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(6))
    }
    private val clipboardSearchField = TextView(context).apply {
        textSize = 12.5f
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener {
            val next = if (activeInlineTarget == InlineInputTarget.CLIPBOARD_SEARCH) {
                InlineInputTarget.NONE
            } else {
                InlineInputTarget.CLIPBOARD_SEARCH
            }
            listener?.onInlineTargetChanged(next)
        }
    }
    private val clipboardClearBtn = TextView(context).apply {
        text = "Xóa tạm"
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener { listener?.onClipboardClearUnpinned() }
    }
    private val clipboardListContainer = LinearLayout(context).apply {
        orientation = VERTICAL
    }

    // Translate panel
    private val translatePanel = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(6))
    }
    private val langSourceBtn = TextView(context).apply {
        textSize = 12f
        setPadding(dp(10), dp(5), dp(10), dp(5))
        setOnClickListener { listener?.onTranslateCycleSource() }
    }
    private val langSwapBtn = TextView(context).apply {
        text = "⇄"
        textSize = 14f
        setPadding(dp(8), dp(4), dp(8), dp(4))
        contentDescription = "Đảo ngôn ngữ"
        setOnClickListener { listener?.onTranslateSwapLanguages() }
    }
    private val langTargetBtn = TextView(context).apply {
        textSize = 12f
        setPadding(dp(10), dp(5), dp(10), dp(5))
        setOnClickListener { listener?.onTranslateCycleTarget() }
    }
    private val translateInputBox = TextView(context).apply {
        textSize = 13f
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.START
        setPadding(dp(10), dp(7), dp(10), dp(7))
        setOnClickListener {
            val next = if (activeInlineTarget == InlineInputTarget.TRANSLATE_SOURCE) {
                InlineInputTarget.NONE
            } else {
                InlineInputTarget.TRANSLATE_SOURCE
            }
            listener?.onInlineTargetChanged(next)
        }
    }
    private val translatePasteBtn = TextView(context).apply {
        text = "Dán"
        textSize = 12f
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener { listener?.onTranslatePasteClicked() }
    }
    private val translateActionBtn = TextView(context).apply {
        text = context.getString(R.string.translate_open_google)
        textSize = 12f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(12), dp(6), dp(12), dp(6))
        setOnClickListener { listener?.onTranslateRunClicked() }
    }
    private val translateResultText = TextView(context).apply {
        textSize = 12.5f
        maxLines = 2
        ellipsize = TextUtils.TruncateAt.END
    }

    // Tools + Quick Text panel
    private val toolsPanel = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(6))
    }
    private val editToolsRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }
    private val quickTextSearchField = TextView(context).apply {
        textSize = 12.5f
        setPadding(dp(10), dp(6), dp(10), dp(6))
        setOnClickListener {
            val next = if (activeInlineTarget == InlineInputTarget.QUICK_TEXT_SEARCH) {
                InlineInputTarget.NONE
            } else {
                InlineInputTarget.QUICK_TEXT_SEARCH
            }
            listener?.onInlineTargetChanged(next)
        }
    }
    private val quickTextListContainer = LinearLayout(context).apply {
        orientation = VERTICAL
    }

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        buildHeader()
        buildVoicePanel()
        buildClipboardPanel()
        buildTranslatePanel()
        buildToolsPanel()

        addView(headerBar, LayoutParams(LayoutParams.MATCH_PARENT, dp(40)))
        addView(contentContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        renderCurrentState()
    }

    private fun buildHeader() {
        headerBar.addView(gridButton, LayoutParams(dp(34), dp(34)))
        headerBar.addView(headerCenterContainer, LayoutParams(0, LayoutParams.MATCH_PARENT, 1f))
        headerBar.addView(settingsButton, LayoutParams(dp(34), dp(34)).apply {
            rightMargin = dp(2)
        })
        headerBar.addView(closePanelButton, LayoutParams(dp(34), dp(34)).apply {
            rightMargin = dp(2)
        })
        headerBar.addView(micButton, LayoutParams(dp(34), dp(34)))
    }

    private fun buildVoicePanel() {
        val statusRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        statusRow.addView(voiceStatusDot, LayoutParams(dp(10), dp(10)).apply {
            rightMargin = dp(8)
        })
        statusRow.addView(voiceStatusLabel, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        voicePanel.addView(statusRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        voicePanel.addView(voiceTranscriptText, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(6)
        })

        voiceActionsRow.addView(voiceGrantPermissionBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dp(6)
        })
        voiceActionsRow.addView(voiceSwitchImeBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dp(6)
        })
        voiceActionsRow.addView(voiceCancelBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            rightMargin = dp(6)
        })
        voiceActionsRow.addView(voiceDoneBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT))
        voicePanel.addView(voiceActionsRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(8)
        })
    }

    private lateinit var clipboardScroller: ScrollView
    private lateinit var quickTextScroller: ScrollView

    private fun buildClipboardPanel() {
        val topRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        topRow.addView(clipboardSearchField, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
        topRow.addView(clipboardClearBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            setMargins(dp(6), 0, 0, 0)
        })
        clipboardPanel.addView(topRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        clipboardScroller = ScrollView(context).apply {
            addView(clipboardListContainer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        clipboardPanel.addView(clipboardScroller, LayoutParams(LayoutParams.MATCH_PARENT, dp(115)).apply {
            topMargin = dp(4)
        })
    }

    private fun buildTranslatePanel() {
        val langRow = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        langRow.addView(langSourceBtn)
        langRow.addView(langSwapBtn)
        langRow.addView(langTargetBtn)
        langRow.addView(View(context), LayoutParams(0, 1, 1f))
        langRow.addView(translatePasteBtn)
        langRow.addView(translateActionBtn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
            leftMargin = dp(6)
        })
        translatePanel.addView(langRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        translatePanel.addView(translateInputBox, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })

        translatePanel.addView(translateResultText, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(4)
        })
    }

    private fun buildToolsPanel() {
        val actions = listOf(
            "Chọn hết" to EditToolAction.SELECT_ALL,
            "Chép" to EditToolAction.COPY,
            "Cắt" to EditToolAction.CUT,
            "Dán" to EditToolAction.PASTE,
            "Hoàn tác" to EditToolAction.UNDO,
            "Làm lại" to EditToolAction.REDO
        )
        val scroller = HorizontalScrollView(context).apply {
            isHorizontalScrollBarEnabled = false
        }
        for ((title, action) in actions) {
            val btn = TextView(context).apply {
                text = title
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                setOnClickListener { listener?.onEditToolAction(action) }
            }
            editToolsRow.addView(btn, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(3), 0, dp(3), 0)
            })
        }
        scroller.addView(editToolsRow)
        toolsPanel.addView(scroller, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        toolsPanel.addView(quickTextSearchField, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
            topMargin = dp(5)
        })
        quickTextScroller = ScrollView(context).apply {
            addView(quickTextListContainer, ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT))
        }
        toolsPanel.addView(quickTextScroller, LayoutParams(LayoutParams.MATCH_PARENT, dp(88)).apply {
            topMargin = dp(4)
        })
    }

    fun updateState(
        modeTheme: ThemeMode,
        isHostNight: Boolean,
        collapsed: Boolean,
        tab: ToolbarTab,
        inlineTarget: InlineInputTarget,
        sensitiveField: Boolean,
        voiceEnabled: Boolean,
        translateEnabled: Boolean,
        numberRowVisible: Boolean,
        oneHanded: OneHandedMode,
        floating: Boolean,
        method: VietnameseMethod,
        suggestions: List<SuggestionCandidate>,
        mathResult: MathEvalResult?,
        spellCheckHint: String?,
        clipboardItems: List<ClipboardEntry>,
        clipboardQuery: String,
        quickTexts: List<QuickTextSnippet>,
        quickTextQuery: String,
        sourceLangName: String,
        targetLangName: String,
        translateInput: String,
        translateOutput: String,
        translateError: String?,
        voiceState: VoiceUiState,
        landscape: Boolean = false,
        livePreviewVisible: Boolean = false
    ) {
        val orientationChanged = this.isLandscape != landscape
        this.themeMode = modeTheme
        this.hostNightMode = isHostNight
        this.isCollapsed = collapsed
        this.activeTab = tab
        this.activeInlineTarget = inlineTarget
        this.isSensitiveField = sensitiveField
        this.voiceInputEnabled = voiceEnabled
        this.directTranslateEnabled = translateEnabled
        this.showNumberRow = numberRowVisible
        this.oneHandedMode = oneHanded
        this.floatingMode = floating
        this.vietnameseMethod = method
        this.suggestions = suggestions
        this.mathResult = mathResult
        this.spellCheckHint = spellCheckHint
        this.clipboardItems = clipboardItems
        this.clipboardQuery = clipboardQuery
        this.quickTexts = quickTexts
        this.quickTextQuery = quickTextQuery
        this.translateSourceName = sourceLangName
        this.translateTargetName = targetLangName
        this.translateInputText = translateInput
        this.translateOutputText = translateOutput
        this.translateError = translateError
        this.voiceState = voiceState
        this.isLandscape = landscape
        this.livePreviewActive = livePreviewVisible

        if (orientationChanged) {
            (headerBar.layoutParams as? LayoutParams)?.let { lp ->
                lp.height = dp(if (landscape) 36 else 40)
                headerBar.layoutParams = lp
            }
            val iconSize = dp(if (landscape) 30 else 34)
            listOf(gridButton, settingsButton, closePanelButton, micButton).forEach { btn ->
                (btn.layoutParams as? LayoutParams)?.let { lp ->
                    lp.width = iconSize
                    lp.height = iconSize
                    btn.layoutParams = lp
                }
            }
            (clipboardScroller.layoutParams as? LayoutParams)?.let { lp ->
                lp.height = dp(if (landscape) 74 else 115)
                clipboardScroller.layoutParams = lp
            }
            (quickTextScroller.layoutParams as? LayoutParams)?.let { lp ->
                lp.height = dp(if (landscape) 58 else 88)
                quickTextScroller.layoutParams = lp
            }
        }

        renderCurrentState()
    }

    private fun effectiveDark(): Boolean =
        themeMode == ThemeMode.DARK || ((themeMode == ThemeMode.SYSTEM || themeMode == ThemeMode.LIQUID) && hostNightMode)

    private fun renderCurrentState() {
        val dark = effectiveDark()
        val liquid = themeMode == ThemeMode.LIQUID

        val bg = when {
            liquid -> "#00000000".toColorInt()
            dark -> "#1C1C1E".toColorInt()
            else -> "#D4D6DC".toColorInt()
        }
        val cardBg = when {
            liquid && dark -> "#9A3F424A".toColorInt()
            liquid -> "#D9FFFFFF".toColorInt()
            dark -> "#2C2C2E".toColorInt()
            else -> "#FFFFFF".toColorInt()
        }
        val subtleBg = when {
            liquid && dark -> "#8C2C2F36".toColorInt()
            liquid -> "#B8C3D1".toColorInt()
            dark -> "#3A3A3C".toColorInt()
            else -> "#C4C8D0".toColorInt()
        }
        val fg = if (dark) "#FFFFFF".toColorInt() else "#111111".toColorInt()
        val muted = if (dark) "#AEAEB2".toColorInt() else "#4B5563".toColorInt()
        val accent = if (dark) "#0A84FF".toColorInt() else "#007AFF".toColorInt()

        setBackgroundColor(bg)

        val isExpandedPanel = !isCollapsed && activeTab != ToolbarTab.SUGGESTIONS

        gridButton.setColorFilter(if (activeTab == ToolbarTab.QUICK_TOOLS && !isCollapsed) "#FFFFFF".toColorInt() else fg)
        gridButton.background = GradientDrawable().apply {
            setColor(if (activeTab == ToolbarTab.QUICK_TOOLS && !isCollapsed) accent else subtleBg)
            cornerRadius = dp(10).toFloat()
        }

        micButton.visibility = if (voiceInputEnabled && activeTab != ToolbarTab.VOICE) VISIBLE else GONE
        micButton.setColorFilter(if (voiceState.isListening) "#FFFFFF".toColorInt() else fg)
        micButton.background = GradientDrawable().apply {
            setColor(if (voiceState.isListening) "#FF3B30".toColorInt() else subtleBg)
            cornerRadius = dp(10).toFloat()
        }

        closePanelButton.visibility = if (isExpandedPanel) VISIBLE else GONE
        closePanelButton.setColorFilter(fg)
        closePanelButton.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(10).toFloat()
        }

        settingsButton.visibility = if (activeTab == ToolbarTab.QUICK_TOOLS && !isCollapsed) VISIBLE else GONE
        settingsButton.setColorFilter(fg)
        settingsButton.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(10).toFloat()
        }

        // Render compact single-row top bar center
        headerCenterContainer.removeAllViews()
        if (isExpandedPanel) {
            expandedHeaderTitle.text = when (activeTab) {
                ToolbarTab.QUICK_TOOLS -> context.getString(R.string.tools_grid_title)
                ToolbarTab.CLIPBOARD -> context.getString(R.string.tab_clipboard)
                ToolbarTab.TRANSLATE -> context.getString(R.string.tab_translate)
                ToolbarTab.TOOLS -> context.getString(R.string.tab_tools)
                ToolbarTab.VOICE -> "Nhập liệu bằng giọng nói"
                ToolbarTab.SUGGESTIONS -> ""
            }
            expandedHeaderTitle.setTextColor(fg)
            headerCenterContainer.addView(expandedHeaderTitle, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        } else {
            renderHeaderSuggestionStrip(cardBg, subtleBg, fg, muted, accent)
        }

        // Render collapsible secondary drawers below the ~40dp bar (collapsed by default!)
        contentContainer.removeAllViews()
        if (isCollapsed || activeTab == ToolbarTab.SUGGESTIONS) {
            contentContainer.visibility = GONE
            return
        }

        contentContainer.visibility = VISIBLE
        when (activeTab) {
            ToolbarTab.QUICK_TOOLS -> {
                renderQuickToolsGrid(cardBg, subtleBg, fg, muted, accent)
                contentContainer.addView(quickToolsPanel)
            }
            ToolbarTab.CLIPBOARD -> {
                renderClipboard(cardBg, subtleBg, fg, muted, accent)
                contentContainer.addView(clipboardPanel)
            }
            ToolbarTab.TRANSLATE -> {
                renderTranslate(cardBg, subtleBg, fg, muted, accent)
                contentContainer.addView(translatePanel)
            }
            ToolbarTab.TOOLS -> {
                renderTools(cardBg, subtleBg, fg, muted, accent)
                contentContainer.addView(toolsPanel)
            }
            ToolbarTab.VOICE -> {
                renderVoicePanel(cardBg, subtleBg, fg, muted, accent)
                contentContainer.addView(voicePanel)
            }
            ToolbarTab.SUGGESTIONS -> Unit
        }
    }

    private fun renderHeaderSuggestionStrip(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        if (isSensitiveField) {
            val notice = TextView(context).apply {
                text = context.getString(R.string.password_privacy_notice)
                textSize = 11.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setTextColor(muted)
            }
            headerCenterContainer.addView(notice, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
            return
        }

        val chipsAdded = ArrayList<View>(3)
        val math = mathResult
        if (math != null) {
            val mathChip = TextView(context).apply {
                text = math.chipLabel
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setTextColor("#FFFFFF".toColorInt())
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setPadding(dp(8), dp(4), dp(8), dp(4))
                background = GradientDrawable().apply {
                    setColor(accent)
                    cornerRadius = dp(9).toFloat()
                }
                setOnClickListener { listener?.onMathResultClicked(math) }
            }
            chipsAdded.add(mathChip)
        }

        val remainingSlots = (3 - chipsAdded.size).coerceAtLeast(0)
        suggestions.take(remainingSlots).forEachIndexed { index, candidate ->
            val highlightSpell = index == 0 && spellCheckHint != null && candidate.text.equals(spellCheckHint, ignoreCase = true)
            val isPrimary = candidate.isAutocorrect && index == 0 || highlightSpell
            val chip = TextView(context).apply {
                text = if (highlightSpell) "✓ ${candidate.text}" else candidate.text
                textSize = 13f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                gravity = Gravity.CENTER
                setTextColor(if (isPrimary) accent else fg)
                typeface = if (isPrimary) {
                    Typeface.create("sans-serif-medium", Typeface.BOLD)
                } else {
                    Typeface.create("sans-serif", Typeface.NORMAL)
                }
                setPadding(dp(6), dp(4), dp(6), dp(4))
                background = GradientDrawable().apply {
                    setColor(if (isPrimary) cardBg else subtleBg)
                    cornerRadius = dp(9).toFloat()
                }
                setOnClickListener { listener?.onSuggestionClicked(candidate) }
            }
            chipsAdded.add(chip)
        }

        if (chipsAdded.isEmpty()) {
            val spacer = View(context)
            headerCenterContainer.addView(spacer, LayoutParams(LayoutParams.MATCH_PARENT, 1))
            return
        }

        for (chip in chipsAdded) {
            headerCenterContainer.addView(
                chip,
                LayoutParams(0, dp(32), 1f).apply {
                    setMargins(dp(2), 0, dp(2), 0)
                }
            )
        }
    }

    private fun renderQuickToolsGrid(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        quickToolsPanel.removeAllViews()
        val themeShort = when (themeMode) {
            ThemeMode.SYSTEM -> "Hệ thống"
            ThemeMode.LIGHT -> "Sáng"
            ThemeMode.DARK -> "Tối"
            ThemeMode.LIQUID -> "Liquid"
        }
        val langShort = when (vietnameseMethod) {
            VietnameseMethod.TELEX -> "Telex"
            VietnameseMethod.VNI -> "VNI"
            VietnameseMethod.OFF -> "Tiếng Anh"
        }

        data class Tile(val item: QuickToolItem, val title: String, val badge: String, val active: Boolean)

        val coreTiles = buildList {
            add(Tile(QuickToolItem.ONE_HANDED, "Một tay", if (oneHandedMode == OneHandedMode.OFF) "Tắt" else "Bật", oneHandedMode != OneHandedMode.OFF))
            add(Tile(QuickToolItem.EDIT_TOOLS, "Chỉnh sửa", "Chọn/Chép", false))
            if (directTranslateEnabled) {
                add(Tile(QuickToolItem.TRANSLATE, "Dịch", "$translateSourceName→$translateTargetName", false))
            }
            add(Tile(QuickToolItem.FLOATING, "Nổi", if (floatingMode) "Bật" else "Tắt", floatingMode))
            add(Tile(QuickToolItem.LANGUAGE, "Ngôn ngữ", langShort, false))
            add(Tile(QuickToolItem.CLIPBOARD, "Bảng nhớ tạm", "${clipboardItems.size}", false))
            add(Tile(QuickToolItem.QUICK_TEXT, "Văn bản nhanh", "${quickTexts.size}", false))
            add(Tile(QuickToolItem.THEME, "Giao diện", themeShort, false))
            add(Tile(QuickToolItem.NUMBER_ROW, "Hàng số", if (showNumberRow) "Đang bật" else "Đang tắt", showNumberRow))
        }
        val previewTile = Tile(
            QuickToolItem.LIVE_PREVIEW,
            "Xem trước gõ",
            if (livePreviewActive) "Đang bật" else "Đang tắt",
            livePreviewActive
        )

        val columns = if (isLandscape) 5 else 3
        val gridTiles = if (isLandscape) coreTiles + previewTile else coreTiles
        val vertPad = dp(if (isLandscape) 5 else 9)

        gridTiles.chunked(columns).forEach { rowTiles ->
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
            }
            for (tile in rowTiles) {
                val cell = LinearLayout(context).apply {
                    orientation = VERTICAL
                    gravity = Gravity.CENTER
                    setPadding(dp(6), vertPad, dp(6), vertPad)
                    background = GradientDrawable().apply {
                        setColor(if (tile.active) accent else cardBg)
                        cornerRadius = dp(11).toFloat()
                        if (!tile.active) setStroke(dp(0.8f).toInt(), subtleBg)
                    }
                    setOnClickListener { listener?.onQuickToolSelected(tile.item) }
                }
                val titleTv = TextView(context).apply {
                    text = tile.title
                    textSize = if (isLandscape) 11.5f else 12.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                    setTextColor(if (tile.active) "#FFFFFF".toColorInt() else fg)
                }
                val badgeTv = TextView(context).apply {
                    text = tile.badge
                    textSize = if (isLandscape) 9.5f else 10.5f
                    maxLines = 1
                    ellipsize = TextUtils.TruncateAt.END
                    gravity = Gravity.CENTER
                    setTextColor(if (tile.active) "#E6FFFFFF".toColorInt() else muted)
                }
                cell.addView(titleTv)
                cell.addView(badgeTv)
                row.addView(cell, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            repeat(columns - rowTiles.size) {
                row.addView(View(context), LayoutParams(0, 1, 1f).apply {
                    setMargins(dp(3), dp(3), dp(3), dp(3))
                })
            }
            quickToolsPanel.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }

        if (!isLandscape) {
            val previewStrip = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(12), dp(7), dp(12), dp(7))
                background = GradientDrawable().apply {
                    setColor(if (previewTile.active) accent else cardBg)
                    cornerRadius = dp(10).toFloat()
                    if (!previewTile.active) setStroke(dp(0.8f).toInt(), subtleBg)
                }
                setOnClickListener { listener?.onQuickToolSelected(previewTile.item) }
            }
            val titleTv = TextView(context).apply {
                text = "Khung xem trước gõ trực tiếp"
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(if (previewTile.active) "#FFFFFF".toColorInt() else fg)
            }
            val badgeTv = TextView(context).apply {
                text = previewTile.badge
                textSize = 11f
                setTextColor(if (previewTile.active) "#E6FFFFFF".toColorInt() else muted)
            }
            previewStrip.addView(titleTv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            previewStrip.addView(badgeTv)
            quickToolsPanel.addView(previewStrip, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(3), dp(3), dp(3), dp(2))
            })
        }
    }

    private fun renderVoicePanel(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        val errorOrWarn = voiceState.needsMicPermission || voiceState.recognizerUnavailable
        voiceStatusDot.background = GradientDrawable().apply {
            shape = GradientDrawable.OVAL
            setColor(
                when {
                    voiceState.isListening -> "#FF3B30".toColorInt()
                    errorOrWarn -> "#FF9500".toColorInt()
                    else -> "#34C759".toColorInt()
                }
            )
        }
        voiceStatusLabel.text = voiceState.statusMessage ?: if (voiceState.isListening) {
            context.getString(R.string.voice_listening)
        } else {
            "Sẵn sàng nhận giọng nói tiếng Việt"
        }
        voiceStatusLabel.setTextColor(fg)

        voiceTranscriptText.text = when {
            voiceState.partialText.isNotBlank() -> voiceState.partialText
            voiceState.needsMicPermission -> context.getString(R.string.voice_permission_needed)
            voiceState.recognizerUnavailable -> "Dịch vụ Nhận diện giọng nói chưa khả dụng trên máy này. Bạn có thể chuyển sang bàn phím giọng nói hệ thống."
            else -> "Hãy nói tiếng Việt hoặc tiếng Anh… Văn bản sẽ tự động hiển thị tại đây."
        }
        voiceTranscriptText.setTextColor(if (voiceState.partialText.isNotBlank()) fg else muted)
        voiceTranscriptText.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(10).toFloat()
        }

        voiceGrantPermissionBtn.visibility = if (voiceState.needsMicPermission) VISIBLE else GONE
        voiceGrantPermissionBtn.setTextColor("#FFFFFF".toColorInt())
        voiceGrantPermissionBtn.background = GradientDrawable().apply {
            setColor(accent)
            cornerRadius = dp(9).toFloat()
        }

        voiceSwitchImeBtn.visibility = if (voiceState.needsMicPermission || voiceState.recognizerUnavailable) VISIBLE else GONE
        voiceSwitchImeBtn.setTextColor(fg)
        voiceSwitchImeBtn.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(9).toFloat()
        }

        voiceCancelBtn.setTextColor(fg)
        voiceCancelBtn.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(9).toFloat()
        }

        voiceDoneBtn.visibility = if (voiceState.isListening || voiceState.partialText.isNotBlank()) VISIBLE else GONE
        voiceDoneBtn.setTextColor("#FFFFFF".toColorInt())
        voiceDoneBtn.background = GradientDrawable().apply {
            setColor(accent)
            cornerRadius = dp(9).toFloat()
        }
    }

    private fun renderClipboard(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        val searchFocused = activeInlineTarget == InlineInputTarget.CLIPBOARD_SEARCH
        clipboardSearchField.text = when {
            clipboardQuery.isNotEmpty() -> clipboardQuery + if (searchFocused) "│" else ""
            searchFocused -> "Gõ trên bàn phím để tìm…│"
            else -> context.getString(R.string.clipboard_search_hint)
        }
        clipboardSearchField.setTextColor(if (clipboardQuery.isEmpty() && !searchFocused) muted else fg)
        clipboardSearchField.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(9).toFloat()
            if (searchFocused) setStroke(dp(1.5f).toInt(), accent)
        }
        clipboardClearBtn.setTextColor(accent)
        clipboardClearBtn.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(9).toFloat()
        }

        clipboardListContainer.removeAllViews()
        if (isSensitiveField) {
            val notice = TextView(context).apply {
                text = context.getString(R.string.password_privacy_notice)
                textSize = 13f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(20), dp(12), dp(20))
            }
            clipboardListContainer.addView(notice)
            return
        }

        if (clipboardItems.isEmpty()) {
            val empty = TextView(context).apply {
                text = context.getString(R.string.clipboard_empty)
                textSize = 13f
                setTextColor(muted)
                gravity = Gravity.CENTER
                setPadding(dp(12), dp(20), dp(12), dp(20))
            }
            clipboardListContainer.addView(empty)
            return
        }

        for (entry in clipboardItems.take(30)) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                setPadding(dp(10), dp(6), dp(8), dp(6))
                background = GradientDrawable().apply {
                    setColor(cardBg)
                    cornerRadius = dp(9).toFloat()
                }
            }
            val textTv = TextView(context).apply {
                text = if (entry.isPinned) "Đã ghim · ${entry.text}" else entry.text
                textSize = 13f
                maxLines = 2
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(fg)
                setOnClickListener { listener?.onClipboardInsert(entry) }
            }
            val pinBtn = TextView(context).apply {
                text = if (entry.isPinned) "📌" else "📍"
                textSize = 14f
                contentDescription = if (entry.isPinned) "Bỏ ghim" else "Ghim"
                setPadding(dp(8), dp(4), dp(8), dp(4))
                setOnClickListener { listener?.onClipboardPinToggle(entry) }
            }
            val delBtn = TextView(context).apply {
                text = "✕"
                textSize = 13f
                setTextColor(muted)
                contentDescription = "Xóa mục"
                setPadding(dp(8), dp(4), dp(6), dp(4))
                setOnClickListener { listener?.onClipboardDelete(entry) }
            }
            row.addView(textTv, LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f))
            row.addView(pinBtn)
            row.addView(delBtn)
            clipboardListContainer.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            })
        }
    }

    private fun renderTranslate(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        langSourceBtn.text = translateSourceName
        langSourceBtn.setTextColor(fg)
        langSourceBtn.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(8).toFloat()
        }
        langSwapBtn.setTextColor(accent)
        langTargetBtn.text = translateTargetName
        langTargetBtn.setTextColor(fg)
        langTargetBtn.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(8).toFloat()
        }
        translatePasteBtn.setTextColor(fg)
        translatePasteBtn.background = GradientDrawable().apply {
            setColor(subtleBg)
            cornerRadius = dp(8).toFloat()
        }
        translateActionBtn.text = context.getString(R.string.translate_open_google)
        translateActionBtn.setTextColor("#FFFFFF".toColorInt())
        translateActionBtn.background = GradientDrawable().apply {
            setColor(accent)
            cornerRadius = dp(8).toFloat()
        }

        val focused = activeInlineTarget == InlineInputTarget.TRANSLATE_SOURCE
        translateInputBox.text = when {
            translateInputText.isNotEmpty() -> translateInputText + if (focused) "│" else ""
            focused -> "Gõ hoặc dán văn bản để dịch…│"
            else -> context.getString(R.string.translate_input_hint)
        }
        translateInputBox.setTextColor(if (translateInputText.isEmpty() && !focused) muted else fg)
        translateInputBox.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(9).toFloat()
            if (focused) setStroke(dp(1.5f).toInt(), accent)
        }

        val err = translateError
        if (err != null) {
            translateResultText.text = err
            translateResultText.setTextColor("#FF3B30".toColorInt())
        } else if (translateOutputText.isNotEmpty()) {
            translateResultText.text = translateOutputText
            translateResultText.setTextColor(accent)
        } else {
            translateResultText.text = context.getString(R.string.translate_handoff_hint)
            translateResultText.setTextColor(muted)
        }
    }

    private fun renderTools(cardBg: Int, subtleBg: Int, fg: Int, muted: Int, accent: Int) {
        for (i in 0 until editToolsRow.childCount) {
            val child = editToolsRow.getChildAt(i) as? TextView ?: continue
            child.setTextColor(fg)
            child.background = GradientDrawable().apply {
                setColor(cardBg)
                cornerRadius = dp(8).toFloat()
            }
        }

        val focused = activeInlineTarget == InlineInputTarget.QUICK_TEXT_SEARCH
        quickTextSearchField.text = when {
            quickTextQuery.isNotEmpty() -> quickTextQuery + if (focused) "│" else ""
            focused -> "Gõ trên bàn phím để lọc mẫu câu…│"
            else -> "Tìm mẫu câu nhập nhanh…"
        }
        quickTextSearchField.setTextColor(if (quickTextQuery.isEmpty() && !focused) muted else fg)
        quickTextSearchField.background = GradientDrawable().apply {
            setColor(cardBg)
            cornerRadius = dp(9).toFloat()
            if (focused) setStroke(dp(1.5f).toInt(), accent)
        }

        quickTextListContainer.removeAllViews()
        if (quickTexts.isEmpty()) {
            val empty = TextView(context).apply {
                text = "Chưa có mẫu nhập nhanh. Bạn có thể thêm trong Cài đặt."
                textSize = 12.5f
                setTextColor(muted)
                setPadding(dp(8), dp(12), dp(8), dp(12))
            }
            quickTextListContainer.addView(empty)
            return
        }

        for (snippet in quickTexts.take(20)) {
            val card = LinearLayout(context).apply {
                orientation = VERTICAL
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = GradientDrawable().apply {
                    setColor(cardBg)
                    cornerRadius = dp(9).toFloat()
                }
                setOnClickListener { listener?.onQuickTextInsert(snippet) }
            }
            val title = TextView(context).apply {
                text = "${snippet.title} • ${snippet.category}"
                textSize = 12f
                typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
                setTextColor(accent)
            }
            val body = TextView(context).apply {
                text = snippet.content
                textSize = 12.5f
                maxLines = 1
                ellipsize = TextUtils.TruncateAt.END
                setTextColor(fg)
            }
            card.addView(title)
            card.addView(body)
            quickTextListContainer.addView(card, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                bottomMargin = dp(4)
            })
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Float = value * resources.displayMetrics.density
}
