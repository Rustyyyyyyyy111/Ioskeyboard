package com.example.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewGroup
import android.widget.HorizontalScrollView
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.data.prefs.ThemeMode
import com.example.ime.layout.EmojiCatalog
import com.example.ime.layout.EmojiCategory

class EmojiPickerView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onEmojiSelected(emoji: String)
        fun onBackspace()
        fun onCloseEmoji()
        fun onSearchToggle(active: Boolean)
    }

    var listener: Listener? = null

    private var themeMode: ThemeMode = ThemeMode.LIGHT
    private var hostNightMode: Boolean = false
    private var selectedCategory: EmojiCategory = EmojiCategory.SMILEYS
    private var recentEmojis: List<String> = emptyList()
    private var frequentEmojis: List<String> = emptyList()
    private var searchQuery: String = ""
    private var isSearchActive: Boolean = false
    private var isLandscape: Boolean = false

    private val searchBar = TextView(context).apply {
        textSize = 13.5f
        setSingleLine(true)
        setPadding(dp(12), dp(7), dp(12), dp(7))
        setOnClickListener {
            listener?.onSearchToggle(!isSearchActive)
        }
    }

    private val categoryTabsRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
    }

    private val tabScroller = HorizontalScrollView(context).apply {
        isHorizontalScrollBarEnabled = false
        addView(categoryTabsRow, ViewGroup.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
    }

    private val gridContainer = LinearLayout(context).apply {
        orientation = VERTICAL
        setPadding(dp(6), dp(4), dp(6), dp(6))
    }

    private val scrollView = ScrollView(context).apply {
        addView(gridContainer, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
    }

    private val footerRow = LinearLayout(context).apply {
        orientation = HORIZONTAL
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(8), dp(4), dp(8), dp(6))
    }

    private val abcButton = TextView(context).apply {
        text = context.getString(R.string.emoji_abc)
        gravity = Gravity.CENTER
        textSize = 14f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        setPadding(dp(16), dp(8), dp(16), dp(8))
        setOnClickListener { listener?.onCloseEmoji() }
    }

    private val backspaceButton = object : TextView(context) {
        override fun performClick(): Boolean {
            super.performClick()
            listener?.onBackspace()
            return true
        }

        override fun onTouchEvent(event: MotionEvent): Boolean {
            return when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    listener?.onBackspace()
                    repeatHandler.postDelayed(repeatRunnable, 360L)
                    true
                }
                MotionEvent.ACTION_UP -> {
                    repeatHandler.removeCallbacks(repeatRunnable)
                    super.performClick()
                    true
                }
                MotionEvent.ACTION_CANCEL -> {
                    repeatHandler.removeCallbacks(repeatRunnable)
                    true
                }
                else -> super.onTouchEvent(event)
            }
        }
    }.apply {
        text = context.getString(R.string.emoji_backspace)
        contentDescription = "Xóa ký tự"
        gravity = Gravity.CENTER
        textSize = 18f
        setPadding(dp(18), dp(6), dp(18), dp(6))
    }

    private val repeatHandler = Handler(Looper.getMainLooper())
    private val repeatRunnable = object : Runnable {
        override fun run() {
            listener?.onBackspace()
            repeatHandler.postDelayed(this, 60L)
        }
    }

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(250))

        addView(
            searchBar,
            LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(10), dp(6), dp(10), dp(4))
            }
        )
        addView(tabScroller, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        addView(scrollView, LayoutParams(LayoutParams.MATCH_PARENT, 0, 1f))

        val spacer = android.view.View(context)
        footerRow.addView(abcButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(38)))
        footerRow.addView(spacer, LayoutParams(0, 1, 1f))
        footerRow.addView(backspaceButton, LayoutParams(LayoutParams.WRAP_CONTENT, dp(38)))
        addView(footerRow, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))

        applyTheme()
        renderTabs()
        renderEmojiGrid()
    }

    fun updateState(
        modeTheme: ThemeMode,
        isHostNight: Boolean,
        recents: List<String>,
        frequents: List<String>,
        query: String = "",
        searchActive: Boolean = false,
        landscape: Boolean = false
    ) {
        val heightChanged = this.isSearchActive != searchActive || this.isLandscape != landscape
        this.themeMode = modeTheme
        this.hostNightMode = isHostNight
        this.recentEmojis = recents
        this.frequentEmojis = frequents
        this.searchQuery = query
        this.isSearchActive = searchActive
        this.isLandscape = landscape

        if (heightChanged) {
            val targetH = if (landscape) {
                val cfgH = resources.configuration.screenHeightDp
                val cfgW = resources.configuration.screenWidthDp
                val density = resources.displayMetrics.density.coerceAtLeast(1f)
                val viewportHeightDp = if (cfgH > 0 && cfgW > 0) {
                    minOf(cfgH.toFloat(), cfgW.toFloat())
                } else {
                    minOf(resources.displayMetrics.heightPixels / density, resources.displayMetrics.widthPixels / density)
                }.coerceAtLeast(280f)
                if (searchActive) {
                    dp((viewportHeightDp * 0.25f).coerceIn(82f, 120f))
                } else {
                    dp((viewportHeightDp * 0.42f - 28f).coerceIn(136f, 224f))
                }
            } else {
                if (searchActive) dp(122) else dp(250)
            }
            layoutParams = (layoutParams ?: LayoutParams(LayoutParams.MATCH_PARENT, targetH)).apply {
                height = targetH
            }
            tabScroller.visibility = if (searchActive) GONE else VISIBLE
            footerRow.visibility = if (searchActive) GONE else VISIBLE
        }

        applyTheme()
        renderTabs()
        renderEmojiGrid()
    }

    private fun effectiveDark(): Boolean =
        themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && hostNightMode)

    private fun applyTheme() {
        val dark = effectiveDark()
        val bg = if (dark) "#1C1C1E".toColorInt() else "#D4D6DC".toColorInt()
        val inputBg = if (dark) "#2C2C2E".toColorInt() else "#FFFFFF".toColorInt()
        val keyBg = if (dark) "#3A3A3C".toColorInt() else "#B4B8C2".toColorInt()
        val fg = if (dark) "#FFFFFF".toColorInt() else "#111111".toColorInt()
        val hintColor = if (dark) "#AEAEB2".toColorInt() else "#4B5563".toColorInt()
        val accent = if (dark) "#0A84FF".toColorInt() else "#007AFF".toColorInt()

        setBackgroundColor(bg)
        searchBar.text = when {
            searchQuery.isNotEmpty() -> searchQuery + if (isSearchActive) "│" else ""
            isSearchActive -> "Gõ trên bàn phím để tìm biểu tượng…│"
            else -> "Tìm biểu tượng cảm xúc…"
        }
        searchBar.setTextColor(if (searchQuery.isEmpty() && !isSearchActive) hintColor else fg)
        searchBar.background = GradientDrawable().apply {
            setColor(inputBg)
            cornerRadius = dp(11).toFloat()
            if (isSearchActive) setStroke(dp(1.5f), accent)
        }
        abcButton.setTextColor(fg)
        abcButton.background = GradientDrawable().apply {
            setColor(keyBg)
            cornerRadius = dp(10).toFloat()
        }
        backspaceButton.setTextColor(fg)
        backspaceButton.background = GradientDrawable().apply {
            setColor(keyBg)
            cornerRadius = dp(10).toFloat()
        }
    }

    private fun renderTabs() {
        categoryTabsRow.removeAllViews()
        val dark = effectiveDark()
        val activeBg = if (dark) "#3A3A3C".toColorInt() else "#FFFFFF".toColorInt()
        val fg = if (dark) "#FFFFFF".toColorInt() else "#111111".toColorInt()

        for (cat in EmojiCategory.entries) {
            val tab = TextView(context).apply {
                text = context.getString(R.string.emoji_tab_label, cat.icon, cat.title)
                textSize = 12f
                setTextColor(fg)
                setPadding(dp(10), dp(6), dp(10), dp(6))
                background = if (cat == selectedCategory) {
                    GradientDrawable().apply {
                        setColor(activeBg)
                        cornerRadius = dp(9).toFloat()
                    }
                } else null
                setOnClickListener {
                    selectedCategory = cat
                    renderTabs()
                    renderEmojiGrid()
                }
            }
            categoryTabsRow.addView(tab, LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT).apply {
                setMargins(dp(4), dp(2), dp(4), dp(2))
            })
        }
    }

    private fun renderEmojiGrid() {
        gridContainer.removeAllViews()
        val glyphs: List<String> = when {
            searchQuery.isNotBlank() || isSearchActive -> EmojiCatalog.search(searchQuery).map { it.glyph }
            selectedCategory == EmojiCategory.RECENT -> recentEmojis
            selectedCategory == EmojiCategory.FREQUENT -> frequentEmojis
            else -> EmojiCatalog.itemsByCategory[selectedCategory].orEmpty().map { it.glyph }
        }

        if (glyphs.isEmpty()) {
            val empty = TextView(context).apply {
                text = if (searchQuery.isNotBlank()) {
                    "Không tìm thấy biểu tượng phù hợp"
                } else {
                    "Chạm vào biểu tượng khi gõ để lưu vào mục này"
                }
                setTextColor(if (effectiveDark()) "#AEAEB2".toColorInt() else "#4B5563".toColorInt())
                textSize = 13f
                gravity = Gravity.CENTER
                setPadding(dp(16), dp(20), dp(16), dp(20))
            }
            gridContainer.addView(empty)
            return
        }

        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val widthDp = when {
            width > 0 -> width / density
            resources.configuration.screenWidthDp > 0 -> resources.configuration.screenWidthDp.toFloat()
            else -> resources.displayMetrics.widthPixels / density
        }
        val cols = when {
            isLandscape && widthDp >= 900f -> 12
            isLandscape -> 10
            else -> 8
        }
        val rowHeight = dp(if (isLandscape) 34 else 42)
        val glyphSp = if (isLandscape) 20f else 24f
        var idx = 0
        while (idx < glyphs.size) {
            val row = LinearLayout(context).apply {
                orientation = HORIZONTAL
                gravity = Gravity.START
            }
            for (c in 0 until cols) {
                val cell = TextView(context).apply {
                    gravity = Gravity.CENTER
                    setTextSize(TypedValue.COMPLEX_UNIT_SP, glyphSp)
                    if (idx < glyphs.size) {
                        val emoji = glyphs[idx++]
                        text = emoji
                        setOnClickListener { listener?.onEmojiSelected(emoji) }
                    }
                }
                row.addView(cell, LayoutParams(0, rowHeight, 1f))
            }
            gridContainer.addView(row, LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT))
        }
    }

    override fun onDetachedFromWindow() {
        repeatHandler.removeCallbacks(repeatRunnable)
        super.onDetachedFromWindow()
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}
