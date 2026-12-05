package com.example.ime.view

import android.animation.ValueAnimator
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.animation.DecelerateInterpolator
import android.widget.PopupWindow
import android.widget.TextView
import androidx.core.graphics.toColorInt
import com.example.R
import com.example.data.prefs.KeyboardPreferences
import com.example.data.prefs.ThemeMode
import com.example.engine.api.KeyCoordinate
import com.example.engine.api.SwipePoint
import com.example.ime.layout.FieldLayoutHint
import com.example.ime.layout.KeySpec
import com.example.ime.layout.KeyType
import com.example.ime.layout.KeyboardLayoutMode
import com.example.ime.layout.KeyboardLayouts
import com.example.ime.layout.ShiftState
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

class IosKeyboardView(context: Context) : View(context) {

    interface Listener {
        fun onCharacterKey(ch: Char)
        fun onTextOutput(text: String)
        fun onBackspace()
        fun onEnterAction()
        fun onSpaceTap(isDoubleTap: Boolean)
        fun onShiftTap(newState: ShiftState)
        fun onModeChange(mode: KeyboardLayoutMode)
        fun onGlobeTap()
        fun onSwipeCompleted(path: List<SwipePoint>, keyLayout: List<KeyCoordinate>)
        fun onTrackpadStart()
        fun onTrackpadMove(steps: Int)
        fun onTrackpadEnd()
    }

    private data class KeyBox(
        val spec: KeySpec,
        val rect: RectF
    )

    var listener: Listener? = null

    private var preferences: KeyboardPreferences = KeyboardPreferences()
    private var themeMode: ThemeMode = ThemeMode.SYSTEM
    private var hostNightMode: Boolean = false
    private var layoutMode: KeyboardLayoutMode = KeyboardLayoutMode.QWERTY
    private var fieldHint: FieldLayoutHint = FieldLayoutHint.STANDARD
    private var shiftState: ShiftState = ShiftState.OFF
    private var actionLabel: String = context.getString(R.string.action_return)
    private var isPrimaryActionBlue: Boolean = false
    private var spaceIndicator: String = context.getString(R.string.key_space_vi)
    private var isLandscapeMode: Boolean = false
    private var reservedTopChromeDp: Float = 40f

    private var rows: List<List<KeySpec>> = emptyList()
    private val keyBoxes = ArrayList<KeyBox>(48)
    private val letterCoordinates = ArrayList<KeyCoordinate>(26)

    // Pre-allocated Paints & Paths (zero allocation inside onDraw)
    private val bgPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val keyPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
    }
    private val liquidSpecularPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
    }
    private val liquidGlowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val textPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val smallTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.CENTER
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val spaceBadgePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    }
    private val hintTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        textAlign = Paint.Align.RIGHT
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val iconPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val iconFillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
    }
    private val swipePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeCap = Paint.Cap.ROUND
        strokeJoin = Paint.Join.ROUND
    }
    private val swipePath = Path()
    private val specularPath = Path()
    private val drawRect = RectF()
    private val popupRect = RectF()
    private val popupShadowRect = RectF()
    private val popupShadowPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val popupHighlightPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val iconPath = Path()

    // Theme colors
    private var colorBackground = "#D4D6DC".toColorInt()
    private var colorLetterKey = "#FFFFFF".toColorInt()
    private var colorLetterPressed = "#E5E7EB".toColorInt()
    private var colorSpecialKey = "#B4B8C2".toColorInt()
    private var colorSpecialPressed = "#9DA2AE".toColorInt()
    private var colorKeyBorder = "#00000000".toColorInt()
    private var colorSpecularRim = "#00000000".toColorInt()
    private var colorLiquidGlow = "#4DFFFFFF".toColorInt()
    private var colorText = "#111111".toColorInt()
    private var colorSubtleText = "#525866".toColorInt()
    private var colorBlueAction = "#007AFF".toColorInt()
    private var colorBluePressed = "#005EC4".toColorInt()
    private var colorCapsActiveFill = "#FFFFFF".toColorInt()
    private var colorCapsActiveIcon = "#111111".toColorInt()
    private var hasKeyBorder = false
    private var isLiquidMode = false

    // Press animation state (spring/glow feedback for Liquid & responsive tap feel)
    private var pressAnimBox: KeyBox? = null
    private var pressAnimProgress = 0f
    private val pressAnimator = ValueAnimator.ofFloat(0f, 1f).apply {
        duration = 110L
        interpolator = DecelerateInterpolator()
        addUpdateListener { anim ->
            pressAnimProgress = anim.animatedValue as Float
            invalidate()
        }
    }

    // Touch & interaction state
    private val handler = Handler(Looper.getMainLooper())
    private var activeKey: KeyBox? = null
    private var downKeyBox: KeyBox? = null
    private var isFlickActive = false
    private var downX = 0f
    private var downY = 0f
    private var downTime = 0L
    private var lastShiftTapTime = 0L
    private var lastSpaceTapTime = 0L

    // Trackpad mode state
    private var isTrackpadMode = false
    private var trackpadLastX = 0f
    private var trackpadAccumPx = 0f

    // Long-press alternative character popup state
    private var altPopupKey: KeyBox? = null
    private var altPopupSelectedIdx = 0

    // Swipe typing state
    private var isSwiping = false
    private val swipePoints = ArrayList<SwipePoint>(64)

    // Floating single-key preview popup above top edge
    private val previewView = TextView(context).apply {
        gravity = Gravity.CENTER
        textSize = 24f
        typeface = Typeface.create("sans-serif", Typeface.NORMAL)
    }
    private val previewWindow = PopupWindow(
        previewView,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        ViewGroup.LayoutParams.WRAP_CONTENT,
        false
    ).apply {
        isTouchable = false
        isClippingEnabled = false
    }

    private val backspaceRepeatRunnable = object : Runnable {
        override fun run() {
            if (activeKey?.spec?.type == KeyType.BACKSPACE) {
                listener?.onBackspace()
                handler.postDelayed(this, 55L)
            }
        }
    }

    private val longPressRunnable = Runnable {
        val key = activeKey ?: return@Runnable
        if (isSwiping) return@Runnable
        when (key.spec.type) {
            KeyType.SPACE -> {
                isTrackpadMode = true
                trackpadLastX = downX
                trackpadAccumPx = 0f
                dismissPreview()
                listener?.onTrackpadStart()
                invalidate()
            }
            KeyType.BACKSPACE -> {
                listener?.onBackspace()
                handler.postDelayed(backspaceRepeatRunnable, 55L)
            }
            KeyType.CHARACTER -> {
                if (key.spec.alternatives.isNotEmpty()) {
                    altPopupKey = key
                    altPopupSelectedIdx = 0
                    dismissPreview()
                    invalidate()
                }
            }
            else -> Unit
        }
    }

    init {
        isFocusable = false
        isClickable = true
        applyThemeColors()
        rebuildLayout()
    }

    fun updateState(
        prefs: KeyboardPreferences,
        modeTheme: ThemeMode,
        isHostNight: Boolean,
        mode: KeyboardLayoutMode,
        hint: FieldLayoutHint,
        shift: ShiftState,
        actionText: String,
        blueAction: Boolean,
        spaceText: String,
        isLandscape: Boolean = false,
        reservedChromeDp: Float = 40f
    ) {
        val layoutChanged = this.layoutMode != mode ||
            this.fieldHint != hint ||
            this.preferences.showNumberRow != prefs.showNumberRow ||
            this.preferences.keyboardHeightScale != prefs.keyboardHeightScale ||
            this.preferences.keySizeScale != prefs.keySizeScale ||
            this.preferences.keySpacingDp != prefs.keySpacingDp ||
            this.actionLabel != actionText ||
            this.spaceIndicator != spaceText ||
            this.isLandscapeMode != isLandscape ||
            this.reservedTopChromeDp != reservedChromeDp

        this.preferences = prefs
        this.themeMode = modeTheme
        this.hostNightMode = isHostNight
        this.layoutMode = mode
        this.fieldHint = hint
        this.shiftState = shift
        this.actionLabel = actionText
        this.isPrimaryActionBlue = blueAction
        this.spaceIndicator = spaceText
        this.isLandscapeMode = isLandscape
        this.reservedTopChromeDp = reservedChromeDp

        applyThemeColors()
        if (layoutChanged) {
            rebuildLayout()
            requestLayout()
        }
        invalidate()
    }

    fun setShiftState(state: ShiftState) {
        if (this.shiftState != state) {
            this.shiftState = state
            invalidate()
        }
    }

    private fun isEffectiveDark(): Boolean =
        themeMode == ThemeMode.DARK ||
            ((themeMode == ThemeMode.SYSTEM || themeMode == ThemeMode.LIQUID) && hostNightMode)

    private fun applyThemeColors() {
        isLiquidMode = themeMode == ThemeMode.LIQUID
        val resolvedSolidMode = when (themeMode) {
            ThemeMode.SYSTEM -> if (hostNightMode) ThemeMode.DARK else ThemeMode.LIGHT
            else -> themeMode
        }
        when (resolvedSolidMode) {
            ThemeMode.DARK -> {
                colorBackground = "#1C1C1E".toColorInt()
                colorLetterKey = "#3A3A3C".toColorInt()
                colorLetterPressed = "#58585B".toColorInt()
                colorSpecialKey = "#2C2C2E".toColorInt()
                colorSpecialPressed = "#464649".toColorInt()
                colorKeyBorder = "#00000000".toColorInt()
                colorSpecularRim = "#00000000".toColorInt()
                colorLiquidGlow = "#26FFFFFF".toColorInt()
                hasKeyBorder = false
                colorText = "#FFFFFF".toColorInt()
                colorSubtleText = "#AEAEB2".toColorInt()
                colorBlueAction = "#0A84FF".toColorInt()
                colorBluePressed = "#0060DF".toColorInt()
                colorCapsActiveFill = "#FFFFFF".toColorInt()
                colorCapsActiveIcon = "#1C1C1E".toColorInt()
                swipePaint.color = "#800A84FF".toColorInt()
                popupPaint.color = "#3A3A3C".toColorInt()
                popupShadowPaint.color = "#55000000".toColorInt()
                popupHighlightPaint.color = "#0A84FF".toColorInt()
            }
            ThemeMode.SYSTEM, ThemeMode.LIGHT -> {
                colorBackground = "#D4D6DC".toColorInt()
                colorLetterKey = "#FFFFFF".toColorInt()
                colorLetterPressed = "#EBEDF2".toColorInt()
                colorSpecialKey = "#B4B8C2".toColorInt()
                colorSpecialPressed = "#9DA2AE".toColorInt()
                colorKeyBorder = "#14111111".toColorInt()
                colorSpecularRim = "#00000000".toColorInt()
                colorLiquidGlow = "#33007AFF".toColorInt()
                hasKeyBorder = true
                colorText = "#111111".toColorInt()
                colorSubtleText = "#4B5563".toColorInt()
                colorBlueAction = "#007AFF".toColorInt()
                colorBluePressed = "#005EC4".toColorInt()
                colorCapsActiveFill = "#FFFFFF".toColorInt()
                colorCapsActiveIcon = "#111111".toColorInt()
                swipePaint.color = "#80007AFF".toColorInt()
                popupPaint.color = "#FFFFFF".toColorInt()
                popupShadowPaint.color = "#30000000".toColorInt()
                popupHighlightPaint.color = "#007AFF".toColorInt()
            }
            ThemeMode.LIQUID -> {
                if (hostNightMode) {
                    colorBackground = "#00000000".toColorInt() // Container handles translucent frosted bg
                    colorLetterKey = "#9A3F424A".toColorInt()
                    colorLetterPressed = "#CC646A78".toColorInt()
                    colorSpecialKey = "#8C2C2F36".toColorInt()
                    colorSpecialPressed = "#BF484D58".toColorInt()
                    colorKeyBorder = "#33FFFFFF".toColorInt()
                    colorSpecularRim = "#8CFFFFFF".toColorInt()
                    colorLiquidGlow = "#5564D2FF".toColorInt()
                    hasKeyBorder = true
                    colorText = "#FFFFFF".toColorInt()
                    colorSubtleText = "#D1D5DB".toColorInt()
                    colorBlueAction = "#CC0A84FF".toColorInt()
                    colorBluePressed = "#FF2D9CFF".toColorInt()
                    colorCapsActiveFill = "#E6FFFFFF".toColorInt()
                    colorCapsActiveIcon = "#111111".toColorInt()
                    swipePaint.color = "#9964D2FF".toColorInt()
                    popupPaint.color = "#E6383C44".toColorInt()
                    popupShadowPaint.color = "#66000000".toColorInt()
                    popupHighlightPaint.color = "#0A84FF".toColorInt()
                } else {
                    colorBackground = "#00000000".toColorInt()
                    colorLetterKey = "#C7FFFFFF".toColorInt()
                    colorLetterPressed = "#F5FFFFFF".toColorInt()
                    colorSpecialKey = "#9EAAB9C9".toColorInt()
                    colorSpecialPressed = "#C78E99A8".toColorInt()
                    colorKeyBorder = "#44FFFFFF".toColorInt()
                    colorSpecularRim = "#E6FFFFFF".toColorInt()
                    colorLiquidGlow = "#4D007AFF".toColorInt()
                    hasKeyBorder = true
                    colorText = "#0F172A".toColorInt()
                    colorSubtleText = "#334155".toColorInt()
                    colorBlueAction = "#E6007AFF".toColorInt()
                    colorBluePressed = "#FF0062D6".toColorInt()
                    colorCapsActiveFill = "#F2FFFFFF".toColorInt()
                    colorCapsActiveIcon = "#0F172A".toColorInt()
                    swipePaint.color = "#8C007AFF".toColorInt()
                    popupPaint.color = "#F2FFFFFF".toColorInt()
                    popupShadowPaint.color = "#2E0F172A".toColorInt()
                    popupHighlightPaint.color = "#007AFF".toColorInt()
                }
            }
        }
        bgPaint.color = colorBackground
        borderPaint.color = colorKeyBorder
        borderPaint.strokeWidth = dp(0.6f)
        liquidSpecularPaint.color = colorSpecularRim
        liquidSpecularPaint.strokeWidth = dp(1f)
        swipePaint.strokeWidth = dp(5f)
    }

    private fun rebuildLayout() {
        rows = KeyboardLayouts.buildRows(
            mode = layoutMode,
            fieldHint = fieldHint,
            showNumberRow = preferences.showNumberRow,
            actionLabel = actionLabel,
            spaceLabel = spaceIndicator
        )
        measureKeyRects(width, height)
    }

    override fun onMeasure(widthMeasureSpec: Int, heightMeasureSpec: Int) {
        val desiredWidth = MeasureSpec.getSize(widthMeasureSpec)
        val rowCount = rows.size.coerceAtLeast(4)
        val desiredHeight = if (isLandscapeMode) {
            val density = resources.displayMetrics.density.coerceAtLeast(1f)
            val screenHeightDp = (resources.displayMetrics.heightPixels / density).coerceAtLeast(280f)
            // Keep total IME footprint compact (~45-50% of landscape viewport height)
            val totalBudgetDp = screenHeightDp * 0.48f
            val minKeyboardDp = rowCount * 22.5f + 10f
            val maxKeyboardDp = (totalBudgetDp - reservedTopChromeDp).coerceAtLeast(minKeyboardDp)
            val baseRowHeightDp = if (rowCount >= 5) 27f else 32f
            val rawDp = (rowCount * baseRowHeightDp + 12f) * preferences.keyboardHeightScale
            dp(rawDp.coerceAtMost(maxKeyboardDp).coerceAtLeast(minKeyboardDp)).roundToInt()
        } else {
            val baseRowHeightDp = if (rowCount >= 5) 44f else 51f
            dp((rowCount * baseRowHeightDp + 20f) * preferences.keyboardHeightScale).roundToInt()
        }
        setMeasuredDimension(desiredWidth, desiredHeight)
    }

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        measureKeyRects(w, h)
    }

    private fun measureKeyRects(w: Int, h: Int) {
        keyBoxes.clear()
        letterCoordinates.clear()
        if (w <= 0 || h <= 0 || rows.isEmpty()) return

        val horizPad = dp(if (isLandscapeMode) 6f else 4f)
        val topPad = dp(if (isLandscapeMode) 3.5f else 6f)
        val bottomPad = dp(if (isLandscapeMode) 4.5f else 8f)
        val hGap = dp(preferences.keySpacingDp)
        val vGap = dp(if (isLandscapeMode) 4f else 8f)
        val totalRows = rows.size
        val usableH = (h - topPad - bottomPad - vGap * (totalRows - 1)).coerceAtLeast(1f)
        val rowH = usableH / totalRows
        val fullRowW = (w - horizPad * 2f).coerceAtLeast(1f)

        // Compute base unit letter key width from a standard 10-key row so A-L can indent 0.5*keyWidth cleanly
        val tenKeyUnitW = ((fullRowW - hGap * 9f) / 10f).coerceAtLeast(1f)

        for (rIdx in rows.indices) {
            val row = rows[rIdx]
            val isQwertyMiddleRow = layoutMode == KeyboardLayoutMode.QWERTY &&
                row.size == 9 &&
                row.all { it.type == KeyType.CHARACTER && it.code?.isLetter() == true }
            val isQwertyBottomAlphaRow = layoutMode == KeyboardLayoutMode.QWERTY &&
                row.size == 9 &&
                row.first().type == KeyType.SHIFT &&
                row.last().type == KeyType.BACKSPACE

            if (isQwertyMiddleRow) {
                // Indent A-L on both left and right sides by 0.5 * keyWidth (matching iOS ergonomics)
                val sideIndent = 0.5f * (tenKeyUnitW + hGap)
                var curX = horizPad + sideIndent
                val top = topPad + rIdx * (rowH + vGap)
                val bottom = top + rowH
                for (spec in row) {
                    val rect = RectF(curX, top, curX + tenKeyUnitW, bottom)
                    keyBoxes.add(KeyBox(spec, rect))
                    val c = spec.code
                    if (c != null && c.isLetter()) {
                        letterCoordinates.add(KeyCoordinate(c, rect.centerX(), rect.centerY()))
                    }
                    curX += tenKeyUnitW + hGap
                }
                continue
            }

            if (isQwertyBottomAlphaRow) {
                // Keep Z-M keys aligned cleanly with unit key width; Shift and Backspace flush to outer edges
                val lettersWidth = 7f * tenKeyUnitW + 6f * hGap
                val modW = ((fullRowW - lettersWidth - hGap * 2f) / 2f).coerceAtLeast(tenKeyUnitW * 1.15f)
                var curX = horizPad
                val top = topPad + rIdx * (rowH + vGap)
                val bottom = top + rowH
                row.forEachIndexed { idx, spec ->
                    val keyW = if (idx == 0 || idx == row.lastIndex) modW else tenKeyUnitW
                    val rect = RectF(curX, top, curX + keyW, bottom)
                    keyBoxes.add(KeyBox(spec, rect))
                    val c = spec.code
                    if (spec.type == KeyType.CHARACTER && c != null && c.isLetter()) {
                        letterCoordinates.add(KeyCoordinate(c, rect.centerX(), rect.centerY()))
                    }
                    curX += keyW + hGap
                }
                continue
            }

            val totalWeight = row.sumOf { it.weight.toDouble() }.toFloat().coerceAtLeast(1f)
            val usableW = (fullRowW - hGap * (row.size - 1)).coerceAtLeast(1f)
            val top = topPad + rIdx * (rowH + vGap)
            val bottom = top + rowH
            var curX = horizPad

            for (spec in row) {
                val keyW = usableW * (spec.weight / totalWeight)
                val rect = RectF(curX, top, curX + keyW, bottom)
                keyBoxes.add(KeyBox(spec, rect))
                val c = spec.code
                if (spec.type == KeyType.CHARACTER && c != null && c.isLetter()) {
                    letterCoordinates.add(KeyCoordinate(c, rect.centerX(), rect.centerY()))
                }
                curX += keyW + hGap
            }
        }
    }

    override fun onDraw(canvas: Canvas) {
        if (colorBackground != 0) {
            canvas.drawRect(0f, 0f, width.toFloat(), height.toFloat(), bgPaint)
        }
        val radius = dp(preferences.keyCornerRadiusDp)
        val keyDimAlpha = if (isTrackpadMode) 65 else 255

        for (box in keyBoxes) {
            val spec = box.spec
            val rect = box.rect
            val isPressed = activeKey === box && !isSwiping
            val animScale = if (pressAnimBox === box && isPressed) {
                1f - 0.035f * pressAnimProgress
            } else {
                1f
            }

            if (animScale < 1f) {
                val dx = rect.width() * (1f - animScale) * 0.5f
                val dy = rect.height() * (1f - animScale) * 0.5f
                drawRect.set(rect.left + dx, rect.top + dy, rect.right - dx, rect.bottom - dy)
            } else {
                drawRect.set(rect)
            }

            val fillColor = when {
                spec.type == KeyType.ACTION && isPrimaryActionBlue -> {
                    if (isPressed) colorBluePressed else colorBlueAction
                }
                spec.type == KeyType.SHIFT && shiftState != ShiftState.OFF -> {
                    colorCapsActiveFill
                }
                spec.isSpecialStyle -> {
                    if (isPressed) colorSpecialPressed else colorSpecialKey
                }
                else -> {
                    if (isPressed) colorLetterPressed else colorLetterKey
                }
            }

            // Liquid press glow halo
            if (isLiquidMode && isPressed) {
                val pad = dp(2.5f * pressAnimProgress.coerceAtLeast(0.4f))
                popupShadowRect.set(drawRect.left - pad, drawRect.top - pad, drawRect.right + pad, drawRect.bottom + pad)
                liquidGlowPaint.color = colorLiquidGlow
                canvas.drawRoundRect(popupShadowRect, radius + pad * 0.5f, radius + pad * 0.5f, liquidGlowPaint)
            }

            keyPaint.color = fillColor
            if (isTrackpadMode && spec.type != KeyType.SPACE) {
                keyPaint.alpha = (keyPaint.alpha * 0.45f).roundToInt()
            }
            canvas.drawRoundRect(drawRect, radius, radius, keyPaint)

            if (hasKeyBorder) {
                canvas.drawRoundRect(drawRect, radius, radius, borderPaint)
            }

            if (isLiquidMode) {
                drawLiquidTopLeftSpecular(canvas, drawRect, radius)
            }

            // Draw key content (no heavy drop shadows)
            val contentAlpha = if (spec.type == KeyType.SPACE) 255 else keyDimAlpha
            drawKeyContent(canvas, spec, drawRect, contentAlpha, isFlickHighlight = isFlickActive && activeKey === box)
        }

        // Draw active swipe trail
        if (isSwiping && swipePoints.size >= 2) {
            swipePath.reset()
            swipePath.moveTo(swipePoints[0].x, swipePoints[0].y)
            for (i in 1 until swipePoints.size) {
                swipePath.lineTo(swipePoints[i].x, swipePoints[i].y)
            }
            canvas.drawPath(swipePath, swipePaint)
        }

        // Draw long-press alternative characters popup strip
        altPopupKey?.let { anchor ->
            drawAlternativesPopup(canvas, anchor)
        }
    }

    private fun drawLiquidTopLeftSpecular(canvas: Canvas, rect: RectF, radius: Float) {
        val inset = dp(0.6f)
        val r = radius.coerceAtMost(minOf(rect.width(), rect.height()) * 0.45f)
        specularPath.reset()
        specularPath.moveTo(rect.left + inset, rect.bottom - r)
        specularPath.lineTo(rect.left + inset, rect.top + r)
        specularPath.quadTo(rect.left + inset, rect.top + inset, rect.left + r, rect.top + inset)
        specularPath.lineTo(rect.right - r, rect.top + inset)
        canvas.drawPath(specularPath, liquidSpecularPaint)
    }

    private fun drawKeyContent(
        canvas: Canvas,
        spec: KeySpec,
        rect: RectF,
        alphaValue: Int,
        isFlickHighlight: Boolean = false
    ) {
        val cx = rect.centerX()
        val cy = rect.centerY()
        val scale = preferences.keySizeScale
        val maxIconRadius = (rect.height() * 0.28f).coerceAtLeast(dp(5f))

        when (spec.type) {
            KeyType.SHIFT -> {
                val active = shiftState != ShiftState.OFF
                val tint = if (active) colorCapsActiveIcon else colorText
                val r = minOf(dp(8.5f * scale), maxIconRadius)
                drawShiftIcon(canvas, cx, cy, r, tint, active, shiftState == ShiftState.CAPS_LOCK, alphaValue)
            }
            KeyType.BACKSPACE -> {
                val r = minOf(dp(9.5f * scale), maxIconRadius * 1.12f)
                drawBackspaceIcon(canvas, cx, cy, r, colorText, alphaValue)
            }
            KeyType.GLOBE -> {
                val r = minOf(dp(8.5f * scale), maxIconRadius)
                drawGlobeIcon(canvas, cx, cy, r, colorText, alphaValue)
            }
            KeyType.EMOJI -> {
                val r = minOf(dp(8.5f * scale), maxIconRadius)
                drawSmileyIcon(canvas, cx, cy, r, colorText, alphaValue)
            }
            KeyType.ACTION -> {
                val tint = if (isPrimaryActionBlue) "#FFFFFF".toColorInt() else colorText
                // Minimalist '>' arrow icon centered for both neutral Return & blue explicit actions
                val r = minOf(dp(7f * scale), maxIconRadius * 0.85f)
                drawReturnChevronIcon(canvas, cx, cy, r, tint, alphaValue)
            }
            KeyType.SPACE -> {
                if (isTrackpadMode) {
                    smallTextPaint.color = colorSubtleText
                    smallTextPaint.alpha = 255
                    smallTextPaint.textSize = minOf(sp(12.5f), rect.height() * 0.42f)
                    val y = cy - (smallTextPaint.descent() + smallTextPaint.ascent()) / 2f
                    canvas.drawText(context.getString(R.string.trackpad_hint), cx, y, smallTextPaint)
                } else {
                    spaceBadgePaint.color = colorSubtleText
                    spaceBadgePaint.alpha = 190
                    spaceBadgePaint.textSize = minOf(sp(10.5f), rect.height() * 0.34f)
                    val rightX = rect.right - dp(9f)
                    val bottomY = rect.bottom - dp(if (isLandscapeMode) 3.5f else 5.5f)
                    canvas.drawText(spaceIndicator, rightX, bottomY, spaceBadgePaint)
                }
            }
            KeyType.MODE_NUMBERS, KeyType.MODE_ALPHA, KeyType.MODE_SYMBOLS -> {
                smallTextPaint.color = colorText
                smallTextPaint.alpha = alphaValue
                smallTextPaint.textSize = minOf(sp(14.5f * scale), rect.height() * 0.46f)
                val y = cy - (smallTextPaint.descent() + smallTextPaint.ascent()) / 2f
                canvas.drawText(spec.label, cx, y, smallTextPaint)
            }
            KeyType.CHARACTER -> {
                val rawLabel = spec.label
                val display = if (rawLabel.length == 1 && rawLabel[0].isLetter() && shiftState != ShiftState.OFF) {
                    rawLabel.uppercase()
                } else {
                    rawLabel
                }
                val cornerHint = spec.secondaryHint
                val minHintHeight = if (isLandscapeMode) dp(21f) else dp(30f)
                val showCornerHint = (preferences.showKeyHints || isFlickHighlight) &&
                    cornerHint != null &&
                    rect.width() >= dp(22f) &&
                    rect.height() >= minHintHeight

                if (showCornerHint) {
                    hintTextPaint.color = if (isFlickHighlight) colorBlueAction else colorSubtleText
                    hintTextPaint.alpha = if (isFlickHighlight) 255 else (alphaValue * 0.65f).roundToInt()
                    hintTextPaint.textSize = if (isFlickHighlight) {
                        sp(10.5f * scale).coerceAtMost(rect.height() * 0.28f)
                    } else {
                        sp(8.5f * scale).coerceAtMost(rect.height() * 0.23f)
                    }
                    val hintX = rect.right - dp(3.5f)
                    val hintY = rect.top + dp(if (isLandscapeMode) 1.5f else 2.5f) - hintTextPaint.ascent()
                    canvas.drawText(cornerHint, hintX, hintY, hintTextPaint)
                }

                textPaint.color = colorText
                textPaint.alpha = if (isFlickHighlight) (alphaValue * 0.45f).roundToInt() else alphaValue
                textPaint.textSize = minOf(sp(21f * scale), rect.height() * 0.56f)
                val centerY = if (showCornerHint) cy + dp(if (isLandscapeMode) 2f else 1.5f) else cy
                val y = centerY - (textPaint.descent() + textPaint.ascent()) / 2f
                canvas.drawText(display, cx, y, textPaint)
            }
        }
    }

    private fun drawAlternativesPopup(canvas: Canvas, anchor: KeyBox) {
        val alts = anchor.spec.alternatives
        if (alts.isEmpty()) return
        val cellW = dp(38f)
        val cellH = minOf(dp(46f), (height * 0.36f).coerceAtLeast(dp(34f)))
        val totalW = cellW * alts.size + dp(8f)
        val left = (anchor.rect.centerX() - totalW / 2f).coerceIn(dp(4f), (width - totalW - dp(4f)).coerceAtLeast(dp(4f)))
        val top = (anchor.rect.top - cellH - dp(8f)).coerceAtLeast(dp(2f))
        popupRect.set(left, top, left + totalW, top + cellH)

        popupShadowRect.set(popupRect.left, popupRect.top + dp(2f), popupRect.right, popupRect.bottom + dp(3f))
        canvas.drawRoundRect(popupShadowRect, dp(11f), dp(11f), popupShadowPaint)

        canvas.drawRoundRect(popupRect, dp(11f), dp(11f), popupPaint)

        for (i in alts.indices) {
            val cLeft = left + dp(4f) + i * cellW
            val cRect = RectF(cLeft, top + dp(4f), cLeft + cellW, top + cellH - dp(4f))
            val selected = i == altPopupSelectedIdx
            if (selected) {
                canvas.drawRoundRect(cRect, dp(8f), dp(8f), popupHighlightPaint)
            }
            textPaint.color = if (selected) "#FFFFFF".toColorInt() else colorText
            textPaint.alpha = 255
            textPaint.textSize = sp(19f)
            val y = cRect.centerY() - (textPaint.descent() + textPaint.ascent()) / 2f
            canvas.drawText(
                if (shiftState != ShiftState.OFF) alts[i].uppercase() else alts[i],
                cRect.centerX(),
                y,
                textPaint
            )
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val x = event.x
        val y = event.y
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = x
                downY = y
                downTime = event.eventTime
                isSwiping = false
                isTrackpadMode = false
                isFlickActive = false
                altPopupKey = null
                swipePoints.clear()

                val hit = findKeyAt(x, y)
                activeKey = hit
                downKeyBox = hit
                if (hit != null) {
                    startPressAnim(hit)
                    if (hit.spec.type == KeyType.CHARACTER && hit.spec.code?.isLetter() == true) {
                        swipePoints.add(SwipePoint(x, y, event.eventTime))
                    }
                    showKeyPreview(hit)
                    handler.postDelayed(longPressRunnable, 380L)
                }
                invalidate()
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (isTrackpadMode) {
                    val deltaX = x - trackpadLastX
                    trackpadLastX = x
                    trackpadAccumPx += deltaX
                    val stepThreshold = dp(13f)
                    val steps = (trackpadAccumPx / stepThreshold).toInt()
                    if (steps != 0) {
                        trackpadAccumPx -= steps * stepThreshold
                        listener?.onTrackpadMove(steps)
                    }
                    return true
                }

                val popupAnchor = altPopupKey
                if (popupAnchor != null) {
                    val alts = popupAnchor.spec.alternatives
                    val cellW = dp(38f)
                    val totalW = cellW * alts.size + dp(8f)
                    val left = (popupAnchor.rect.centerX() - totalW / 2f)
                        .coerceIn(dp(4f), (width - totalW - dp(4f)).coerceAtLeast(dp(4f)))
                    val idx = (((x - left - dp(4f)) / cellW).toInt()).coerceIn(0, alts.lastIndex)
                    if (idx != altPopupSelectedIdx) {
                        altPopupSelectedIdx = idx
                        invalidate()
                    }
                    return true
                }

                // iPadOS-style downward key flick on keys with secondaryHint;
                // dragging across multiple keys or further down transitions cleanly to Swipe Typing.
                val startKey = downKeyBox
                if (!isSwiping &&
                    preferences.enableKeyFlicks &&
                    startKey?.spec?.secondaryHint != null
                ) {
                    val dy = y - downY
                    val dx = abs(x - downX)
                    val withinFlickColumn = dx < startKey.rect.width() * 0.78f
                    val withinFlickBand = dy <= maxOf(startKey.rect.height() * 1.3f, dp(56f))
                    if (dy > dp(16f) && dy > dx * 1.15f && withinFlickColumn && withinFlickBand) {
                        if (!isFlickActive) {
                            isFlickActive = true
                            activeKey = startKey
                            handler.removeCallbacks(longPressRunnable)
                            showKeyPreview(startKey, startKey.spec.secondaryHint)
                            invalidate()
                        }
                        if (preferences.swipeTyping &&
                            layoutMode == KeyboardLayoutMode.QWERTY &&
                            startKey.spec.code?.isLetter() == true
                        ) {
                            swipePoints.add(SwipePoint(x, y, event.eventTime))
                        }
                        return true
                    } else if (isFlickActive) {
                        isFlickActive = false
                        if (dy < dp(10f) && withinFlickColumn) {
                            showKeyPreview(startKey)
                            invalidate()
                            return true
                        }
                    }
                }

                val dist = hypot((x - downX).toDouble(), (y - downY).toDouble()).toFloat()
                if (!isSwiping &&
                    !isFlickActive &&
                    preferences.swipeTyping &&
                    layoutMode == KeyboardLayoutMode.QWERTY &&
                    startKey?.spec?.type == KeyType.CHARACTER &&
                    startKey.spec.code?.isLetter() == true &&
                    dist > dp(22f)
                ) {
                    isSwiping = true
                    handler.removeCallbacks(longPressRunnable)
                    dismissPreview()
                }

                if (isSwiping) {
                    swipePoints.add(SwipePoint(x, y, event.eventTime))
                    invalidate()
                } else {
                    val over = findKeyAt(x, y)
                    if (over != null && over !== activeKey && activeKey?.spec?.type != KeyType.BACKSPACE) {
                        handler.removeCallbacks(longPressRunnable)
                        activeKey = over
                        startPressAnim(over)
                        showKeyPreview(over)
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                handler.removeCallbacks(longPressRunnable)
                handler.removeCallbacks(backspaceRepeatRunnable)
                dismissPreview()
                pressAnimator.cancel()
                pressAnimBox = null
                pressAnimProgress = 0f

                if (isTrackpadMode) {
                    isTrackpadMode = false
                    activeKey = null
                    downKeyBox = null
                    isFlickActive = false
                    listener?.onTrackpadEnd()
                    invalidate()
                    return true
                }

                val popupAnchor = altPopupKey
                if (popupAnchor != null) {
                    val alts = popupAnchor.spec.alternatives
                    val chosen = alts.getOrNull(altPopupSelectedIdx)
                    altPopupKey = null
                    activeKey = null
                    downKeyBox = null
                    isFlickActive = false
                    if (chosen != null && event.actionMasked == MotionEvent.ACTION_UP) {
                        val out = if (shiftState != ShiftState.OFF) chosen.uppercase() else chosen
                        listener?.onTextOutput(out)
                    }
                    invalidate()
                    return true
                }

                if (isFlickActive) {
                    val flickHint = downKeyBox?.spec?.secondaryHint
                    isFlickActive = false
                    downKeyBox = null
                    activeKey = null
                    isSwiping = false
                    swipePoints.clear()
                    invalidate()
                    if (flickHint != null && event.actionMasked == MotionEvent.ACTION_UP) {
                        listener?.onTextOutput(flickHint)
                    }
                    return true
                }

                if (isSwiping && event.actionMasked == MotionEvent.ACTION_UP) {
                    swipePoints.add(SwipePoint(x, y, event.eventTime))
                    isSwiping = false
                    activeKey = null
                    downKeyBox = null
                    listener?.onSwipeCompleted(swipePoints.toList(), letterCoordinates.toList())
                    swipePoints.clear()
                    invalidate()
                    return true
                }

                val key = activeKey
                activeKey = null
                downKeyBox = null
                isFlickActive = false
                isSwiping = false
                swipePoints.clear()
                invalidate()

                if (key != null && event.actionMasked == MotionEvent.ACTION_UP) {
                    dispatchKeyTap(key.spec, event.eventTime)
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private fun startPressAnim(box: KeyBox) {
        pressAnimBox = box
        pressAnimator.cancel()
        pressAnimator.start()
    }

    private fun dispatchKeyTap(spec: KeySpec, eventTime: Long) {
        when (spec.type) {
            KeyType.CHARACTER -> {
                val c = spec.code
                if (c != null && c.isLetter()) {
                    val outChar = if (shiftState != ShiftState.OFF) c.uppercaseChar() else c
                    listener?.onCharacterKey(outChar)
                } else if (spec.outputText != null) {
                    listener?.onTextOutput(spec.outputText)
                }
            }
            KeyType.BACKSPACE -> listener?.onBackspace()
            KeyType.ACTION -> listener?.onEnterAction()
            KeyType.SPACE -> {
                val isDouble = preferences.doubleSpacePeriod && (eventTime - lastSpaceTapTime in 40L..350L)
                lastSpaceTapTime = if (isDouble) 0L else eventTime
                listener?.onSpaceTap(isDouble)
            }
            KeyType.SHIFT -> {
                val isDouble = preferences.enableCapsLock && (eventTime - lastShiftTapTime in 40L..350L)
                lastShiftTapTime = eventTime
                val next = when {
                    isDouble -> if (shiftState == ShiftState.CAPS_LOCK) ShiftState.OFF else ShiftState.CAPS_LOCK
                    shiftState == ShiftState.OFF -> ShiftState.SHIFTED
                    else -> ShiftState.OFF
                }
                shiftState = next
                listener?.onShiftTap(next)
                invalidate()
            }
            KeyType.MODE_NUMBERS -> listener?.onModeChange(KeyboardLayoutMode.NUMBERS)
            KeyType.MODE_ALPHA -> listener?.onModeChange(KeyboardLayoutMode.QWERTY)
            KeyType.MODE_SYMBOLS -> listener?.onModeChange(KeyboardLayoutMode.SYMBOLS)
            KeyType.EMOJI -> listener?.onModeChange(KeyboardLayoutMode.EMOJI)
            KeyType.GLOBE -> listener?.onGlobeTap()
        }
    }

    private fun findKeyAt(x: Float, y: Float): KeyBox? {
        for (box in keyBoxes) {
            if (box.rect.contains(x, y)) return box
        }
        var best: KeyBox? = null
        var bestDist = Float.MAX_VALUE
        for (box in keyBoxes) {
            val dx = abs(x - box.rect.centerX())
            val dy = abs(y - box.rect.centerY())
            val d = dx + dy
            if (d < bestDist) {
                bestDist = d
                best = box
            }
        }
        return best
    }

    private fun showKeyPreview(box: KeyBox, overrideText: String? = null) {
        if (overrideText == null && (box.spec.type != KeyType.CHARACTER || box.spec.label.length > 2)) {
            dismissPreview()
            return
        }
        if (windowToken == null) return
        val label = overrideText ?: if (box.spec.code?.isLetter() == true && shiftState != ShiftState.OFF) {
            box.spec.label.uppercase()
        } else {
            box.spec.label
        }
        val pw = (box.rect.width() * 1.38f).roundToInt().coerceAtLeast(dp(44f).roundToInt())
        val ph = (box.rect.height() * 1.18f).roundToInt().coerceAtLeast(dp(50f).roundToInt())
        previewView.text = label
        previewView.setTextColor(colorText)
        val isDarkVisual = isEffectiveDark()
        previewView.background = GradientDrawable().apply {
            setColor(if (isDarkVisual) "#4E4E52".toColorInt() else "#FFFFFF".toColorInt())
            cornerRadius = dp(11f)
            setStroke(dp(1f).roundToInt(), if (isDarkVisual) "#6C6C70".toColorInt() else "#C7C7CC".toColorInt())
        }
        val loc = IntArray(2)
        getLocationInWindow(loc)
        val xOff = (loc[0] + box.rect.centerX() - pw / 2f).roundToInt()
        val yOff = (loc[1] + box.rect.top - ph - dp(4f)).roundToInt()
        runCatching {
            if (previewWindow.isShowing) {
                previewWindow.update(xOff, yOff, pw, ph)
            } else {
                previewWindow.width = pw
                previewWindow.height = ph
                previewWindow.showAtLocation(this, Gravity.NO_GRAVITY, xOff, yOff)
            }
        }
    }

    fun dismissPreview() {
        runCatching {
            if (previewWindow.isShowing) previewWindow.dismiss()
        }
    }

    override fun onDetachedFromWindow() {
        handler.removeCallbacksAndMessages(null)
        pressAnimator.cancel()
        dismissPreview()
        super.onDetachedFromWindow()
    }

    private fun drawShiftIcon(
        canvas: Canvas,
        cx: Float,
        cy: Float,
        r: Float,
        color: Int,
        filled: Boolean,
        capsLock: Boolean,
        alpha: Int
    ) {
        iconPath.reset()
        iconPath.moveTo(cx, cy - r)
        iconPath.lineTo(cx + r * 0.95f, cy + r * 0.08f)
        iconPath.lineTo(cx + r * 0.38f, cy + r * 0.08f)
        iconPath.lineTo(cx + r * 0.38f, cy + r * 0.78f)
        iconPath.lineTo(cx - r * 0.38f, cy + r * 0.78f)
        iconPath.lineTo(cx - r * 0.38f, cy + r * 0.08f)
        iconPath.lineTo(cx - r * 0.95f, cy + r * 0.08f)
        iconPath.close()

        if (filled) {
            iconFillPaint.color = color
            iconFillPaint.alpha = alpha
            canvas.drawPath(iconPath, iconFillPaint)
            if (capsLock) {
                canvas.drawRect(cx - r * 0.38f, cy + r * 0.98f, cx + r * 0.38f, cy + r * 1.16f, iconFillPaint)
            }
        } else {
            iconPaint.color = color
            iconPaint.alpha = alpha
            iconPaint.strokeWidth = dp(1.65f)
            canvas.drawPath(iconPath, iconPaint)
        }
    }

    private fun drawBackspaceIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        iconPaint.color = color
        iconPaint.alpha = alpha
        iconPaint.strokeWidth = dp(1.6f)
        iconPath.reset()
        iconPath.moveTo(cx - r * 1.05f, cy)
        iconPath.lineTo(cx - r * 0.42f, cy - r * 0.65f)
        iconPath.lineTo(cx + r * 0.95f, cy - r * 0.65f)
        iconPath.lineTo(cx + r * 0.95f, cy + r * 0.65f)
        iconPath.lineTo(cx - r * 0.42f, cy + r * 0.65f)
        iconPath.close()
        canvas.drawPath(iconPath, iconPaint)
        val xSize = r * 0.31f
        val xCenter = cx + r * 0.24f
        canvas.drawLine(xCenter - xSize, cy - xSize, xCenter + xSize, cy + xSize, iconPaint)
        canvas.drawLine(xCenter + xSize, cy - xSize, xCenter - xSize, cy + xSize, iconPaint)
    }

    private fun drawReturnChevronIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        iconPaint.color = color
        iconPaint.alpha = alpha
        iconPaint.strokeWidth = dp(2.0f)
        iconPath.reset()
        iconPath.moveTo(cx - r * 0.38f, cy - r * 0.72f)
        iconPath.lineTo(cx + r * 0.48f, cy)
        iconPath.lineTo(cx - r * 0.38f, cy + r * 0.72f)
        canvas.drawPath(iconPath, iconPaint)
    }

    private fun drawGlobeIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        iconPaint.color = color
        iconPaint.alpha = alpha
        iconPaint.strokeWidth = dp(1.5f)
        canvas.drawCircle(cx, cy, r, iconPaint)
        canvas.drawOval(cx - r * 0.46f, cy - r, cx + r * 0.46f, cy + r, iconPaint)
        canvas.drawLine(cx - r, cy, cx + r, cy, iconPaint)
    }

    private fun drawSmileyIcon(canvas: Canvas, cx: Float, cy: Float, r: Float, color: Int, alpha: Int) {
        iconPaint.color = color
        iconPaint.alpha = alpha
        iconPaint.strokeWidth = dp(1.5f)
        canvas.drawCircle(cx, cy, r, iconPaint)
        iconFillPaint.color = color
        iconFillPaint.alpha = alpha
        canvas.drawCircle(cx - r * 0.34f, cy - r * 0.22f, dp(1.25f), iconFillPaint)
        canvas.drawCircle(cx + r * 0.34f, cy - r * 0.22f, dp(1.25f), iconFillPaint)
        canvas.drawArc(
            cx - r * 0.5f,
            cy - r * 0.25f,
            cx + r * 0.5f,
            cy + r * 0.55f,
            15f,
            150f,
            false,
            iconPaint
        )
    }

    private fun dp(value: Float): Float = value * resources.displayMetrics.density
    private fun sp(value: Float): Float =
        TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, resources.displayMetrics)
}
