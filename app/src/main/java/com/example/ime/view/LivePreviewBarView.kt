package com.example.ime.view

import android.content.Context
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.text.SpannableStringBuilder
import android.text.Spanned
import android.text.TextUtils
import android.text.style.ForegroundColorSpan
import android.text.style.UnderlineSpan
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.data.prefs.ThemeMode

class LivePreviewBarView(context: Context) : LinearLayout(context) {

    interface Listener {
        fun onLivePreviewClear()
        fun onLivePreviewCopy()
        fun onLivePreviewHide()
    }

    var listener: Listener? = null

    private var themeMode: ThemeMode = ThemeMode.SYSTEM
    private var hostNightMode: Boolean = false
    private var isLandscape: Boolean = false
    private var previewText: String = ""
    private var composingWord: String = ""
    private var isSensitive: Boolean = false
    private var copiedRecently: Boolean = false

    private val textBadge = TextView(context).apply {
        textSize = 13f
        maxLines = 1
        ellipsize = TextUtils.TruncateAt.START
        gravity = Gravity.CENTER_VERTICAL
        setPadding(dp(10), dp(4), dp(10), dp(4))
    }

    private val clearButton = TextView(context).apply {
        text = context.getString(R.string.live_preview_clear)
        textSize = 11.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        gravity = Gravity.CENTER
        contentDescription = "Xóa nội dung đang gõ"
        setPadding(dp(9), dp(4), dp(9), dp(4))
        setOnClickListener { listener?.onLivePreviewClear() }
    }

    private val copyButton = TextView(context).apply {
        text = context.getString(R.string.live_preview_copy)
        textSize = 11.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        gravity = Gravity.CENTER
        contentDescription = "Sao chép nội dung đang gõ"
        setPadding(dp(9), dp(4), dp(9), dp(4))
        setOnClickListener { listener?.onLivePreviewCopy() }
    }

    private val hideButton = TextView(context).apply {
        text = context.getString(R.string.live_preview_hide)
        textSize = 11.5f
        typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
        gravity = Gravity.CENTER
        contentDescription = "Ẩn khung xem trước gõ trực tiếp"
        setPadding(dp(9), dp(4), dp(9), dp(4))
        setOnClickListener { listener?.onLivePreviewHide() }
    }

    private val divider = View(context)

    init {
        orientation = VERTICAL
        layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT)

        val row = LinearLayout(context).apply {
            orientation = HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            setPadding(dp(8), dp(4), dp(8), dp(4))
        }

        row.addView(
            textBadge,
            LayoutParams(0, LayoutParams.WRAP_CONTENT, 1f).apply {
                rightMargin = dp(6)
            }
        )
        row.addView(
            clearButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
                rightMargin = dp(4)
            }
        )
        row.addView(
            copyButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26)).apply {
                rightMargin = dp(4)
            }
        )
        row.addView(
            hideButton,
            LayoutParams(LayoutParams.WRAP_CONTENT, dp(26))
        )

        addView(row, LayoutParams(LayoutParams.MATCH_PARENT, dp(34)))
        addView(divider, LayoutParams(LayoutParams.MATCH_PARENT, dp(0.6f).coerceAtLeast(1)))
        render()
    }

    fun updateState(
        modeTheme: ThemeMode,
        isHostNight: Boolean,
        landscape: Boolean,
        text: String,
        composing: String,
        sensitive: Boolean,
        copied: Boolean
    ) {
        val orientationChanged = this.isLandscape != landscape
        this.themeMode = modeTheme
        this.hostNightMode = isHostNight
        this.isLandscape = landscape
        this.previewText = text
        this.composingWord = composing
        this.isSensitive = sensitive
        this.copiedRecently = copied

        if (orientationChanged) {
            val row = getChildAt(0) as? LinearLayout
            row?.layoutParams = LayoutParams(LayoutParams.MATCH_PARENT, dp(if (landscape) 28 else 34))
            val chipH = dp(if (landscape) 22 else 26)
            listOf(clearButton, copyButton, hideButton).forEach { btn ->
                (btn.layoutParams as? LayoutParams)?.let { lp ->
                    lp.height = chipH
                    btn.layoutParams = lp
                }
                btn.textSize = if (landscape) 11f else 11.5f
            }
            applyResponsiveRowPadding(width)
        }
        render()
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        if (isLandscape && MeasureSpec.getMode(widthMeasureSpec) != MeasureSpec.UNSPECIFIED) {
            val availW = MeasureSpec.getSize(widthMeasureSpec)
            if (availW > 0) {
                applyResponsiveRowPadding(availW)
            }
        }
        super.onMeasure(widthMeasureSpec, heightMeasureSpec)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (w != oldw && isLandscape) {
            applyResponsiveRowPadding(w)
        }
    }

    private fun applyResponsiveRowPadding(totalWidthPx: Int = width) {
        val row = getChildAt(0) as? LinearLayout ?: return
        if (!isLandscape) {
            row.setPadding(dp(8), dp(4), dp(8), dp(4))
            return
        }
        val density = resources.displayMetrics.density.coerceAtLeast(1f)
        val totalWidthDp = if (totalWidthPx > 0) totalWidthPx / density else 0f
        val horizPx = if (totalWidthDp > 0f) {
            val targetGridWDp = when {
                totalWidthDp >= 900f -> minOf(totalWidthDp - 48f, 760f)
                totalWidthDp >= 700f -> minOf(totalWidthDp - 32f, 680f)
                else -> totalWidthDp - 20f
            }.coerceAtLeast(240f)
            ((totalWidthPx - dp(targetGridWDp)) / 2f).toInt().coerceAtLeast(dp(10))
        } else {
            dp(10)
        }
        if (row.paddingLeft != horizPx || row.paddingRight != horizPx) {
            row.setPadding(horizPx, dp(2), horizPx, dp(2))
        }
    }

    private fun effectiveDark(): Boolean =
        themeMode == ThemeMode.DARK || (themeMode == ThemeMode.SYSTEM && hostNightMode)

    private fun render() {
        val dark = effectiveDark()

        val containerBg = if (dark) "#1C1C1E".toColorInt() else "#D4D6DC".toColorInt()
        val boxBg = if (dark) "#2C2C2E".toColorInt() else "#FFFFFF".toColorInt()
        val chipBg = if (dark) "#3A3A3C".toColorInt() else "#C4C8D0".toColorInt()
        val fg = if (dark) "#FFFFFF".toColorInt() else "#111111".toColorInt()
        val muted = if (dark) "#AEAEB2".toColorInt() else "#4B5563".toColorInt()
        val accent = if (dark) "#0A84FF".toColorInt() else "#007AFF".toColorInt()
        val danger = if (dark) "#FF453A".toColorInt() else "#FF3B30".toColorInt()
        val rim = if (dark) "#29FFFFFF".toColorInt() else "#22000000".toColorInt()

        setBackgroundColor(containerBg)
        divider.setBackgroundColor(rim)

        textBadge.background = GradientDrawable().apply {
            setColor(boxBg)
            cornerRadius = dp(if (isLandscape) 7 else 9).toFloat()
        }
        textBadge.textSize = if (isLandscape) 12f else 13f

        if (isSensitive) {
            textBadge.text = context.getString(R.string.live_preview_sensitive)
            textBadge.setTextColor(muted)
        } else if (previewText.isEmpty()) {
            textBadge.text = context.getString(R.string.live_preview_placeholder)
            textBadge.setTextColor(muted)
        } else {
            val singleLine = previewText.replace('\n', '↵')
            val spannable = SpannableStringBuilder(singleLine)
            if (composingWord.isNotEmpty() && singleLine.endsWith(composingWord)) {
                val start = singleLine.length - composingWord.length
                spannable.setSpan(UnderlineSpan(), start, singleLine.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
                spannable.setSpan(ForegroundColorSpan(accent), start, singleLine.length, Spanned.SPAN_EXCLUSIVE_EXCLUSIVE)
            }
            textBadge.setTextColor(fg)
            textBadge.text = spannable
        }

        val hasText = !isSensitive && previewText.isNotEmpty()
        clearButton.isEnabled = hasText
        clearButton.alpha = if (hasText) 1f else 0.45f
        clearButton.setTextColor(if (hasText) danger else muted)
        clearButton.background = GradientDrawable().apply {
            setColor(chipBg)
            cornerRadius = dp(8).toFloat()
        }

        copyButton.isEnabled = hasText
        copyButton.alpha = if (hasText) 1f else 0.45f
        copyButton.text = context.getString(
            if (copiedRecently) R.string.live_preview_copied else R.string.live_preview_copy
        )
        copyButton.setTextColor(if (copiedRecently) "#FFFFFF".toColorInt() else if (hasText) accent else muted)
        copyButton.background = GradientDrawable().apply {
            setColor(if (copiedRecently) accent else chipBg)
            cornerRadius = dp(8).toFloat()
        }

        hideButton.setTextColor(fg)
        hideButton.background = GradientDrawable().apply {
            setColor(chipBg)
            cornerRadius = dp(8).toFloat()
        }
    }

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
    private fun dp(value: Float): Int = (value * resources.displayMetrics.density).toInt()
}
