package com.example.service

import android.accessibilityservice.AccessibilityService
import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.RectF
import android.graphics.drawable.GradientDrawable
import android.os.Handler
import android.os.Looper
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.example.MainActivity
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import kotlin.math.abs

/**
 * Always-On collapsible Smart Panel rendered as TYPE_ACCESSIBILITY_OVERLAY
 * (requires zero extra SYSTEM_ALERT_WINDOW permission).
 *
 * - Docked Edge Handle mode: Slim glowing vertical pill tucked flush on the screen edge.
 *   Tap or swipe inward to expand; drag vertically to reposition; stays visible continuously!
 * - Expanded Smart Panel mode: Sleek control drawer with Play/Pause + countdown ring,
 *   Next/Previous/Like gestures, quick interval pills (Auto / 10d / 15d / 20d),
 *   one-tap hide-to-edge button, and shortcut back to TikScroll.
 */
class FloatingOverlayController(
    private val service: AccessibilityService,
    private val onTogglePlayPause: () -> Unit,
    private val onNextVideo: () -> Unit,
    private val onPreviousVideo: () -> Unit,
    private val onDoubleTapLike: () -> Unit,
    private val onQuickSetInterval: (autoDetect: Boolean, seconds: Int) -> Unit,
    private val onToggleEdgeSide: () -> Unit,
) {
    private val windowManager = service.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val mainHandler = Handler(Looper.getMainLooper())

    private var edgeHandleRoot: FrameLayout? = null
    private var edgeHandleBar: EdgeProgressHandleView? = null
    private var edgeHandleParams: WindowManager.LayoutParams? = null

    private var panelRoot: LinearLayout? = null
    private var panelParams: WindowManager.LayoutParams? = null
    private var statusRingView: CountdownRingView? = null
    private var playPauseBtn: TextView? = null
    private var statusText: TextView? = null
    private var hideBtn: TextView? = null
    private var chipAuto: TextView? = null
    private var chip10: TextView? = null
    private var chip15: TextView? = null
    private var chip20: TextView? = null

    private var dimmerView: View? = null

    private var isExpanded = false
    private var handleDockY = 0
    private var currentConfig = ScrollConfig()
    private var currentRuntime = ServiceRuntimeState()
    private var lastEdgeRight = true
    private var lastCompactMode = false
    private var lastInteractionMs = System.currentTimeMillis()

    private val autoCollapseRunnable = Runnable {
        if (currentConfig.overlayAutoCollapsePanel && isExpanded) {
            setExpanded(false)
        }
    }

    private val autoDimHandleRunnable = Runnable {
        if (currentConfig.overlayAutoDimIdle && !isExpanded) {
            edgeHandleRoot?.animate()?.cancel()
            edgeHandleRoot?.animate()?.alpha(0.56f)?.setDuration(260L)?.start()
        }
    }

    init {
        handleDockY = dp(240)
    }

    fun setExpanded(expanded: Boolean) {
        mainHandler.post {
            isExpanded = expanded
            ScrollServiceState.updateRuntime { it.copy(isSmartPanelExpanded = expanded) }
            syncViews(currentConfig, currentRuntime)
            markInteraction()
        }
    }

    fun toggleExpanded() {
        setExpanded(!isExpanded)
    }

    fun update(config: ScrollConfig, runtime: ServiceRuntimeState) {
        currentConfig = config
        currentRuntime = runtime
        mainHandler.post {
            syncDimmer(config, runtime)
            if (lastEdgeRight != config.overlayEdgeRight) {
                lastEdgeRight = config.overlayEdgeRight
                detachHandle()
                detachPanel()
            }
            if (lastCompactMode != config.overlayCompactMode) {
                lastCompactMode = config.overlayCompactMode
                detachPanel()
            }
            syncViews(config, runtime)
        }
    }

    fun release() {
        mainHandler.post {
            mainHandler.removeCallbacks(autoCollapseRunnable)
            mainHandler.removeCallbacks(autoDimHandleRunnable)
            detachHandle()
            detachPanel()
            detachDimmer()
        }
    }

    private fun syncViews(config: ScrollConfig, runtime: ServiceRuntimeState) {
        // Keep Smart Panel edge handle alive continuously when enabled & screen is ON
        val shouldShow = config.showFloatingController &&
            runtime.isScreenOn &&
            (config.alwaysKeepOverlayVisible || !config.onlyInTikTok || runtime.isInTargetApp || runtime.isAutoScrollRunning)

        if (!shouldShow) {
            detachHandle()
            detachPanel()
            return
        }

        if (isExpanded) {
            detachHandle()
            ensurePanelAttached(config.overlayEdgeRight)
            renderPanelState(config, runtime)
        } else {
            detachPanel()
            ensureHandleAttached(config.overlayEdgeRight)
            renderHandleState(config, runtime)
        }
    }

    private fun dp(value: Int): Int = TypedValue.applyDimension(
        TypedValue.COMPLEX_UNIT_DIP,
        value.toFloat(),
        service.resources.displayMetrics,
    ).toInt()

    private fun screenHeight(): Int = service.resources.displayMetrics.heightPixels

    @SuppressLint("ClickableViewAccessibility")
    private fun ensureHandleAttached(onRight: Boolean) {
        if (edgeHandleRoot != null) return

        // Generous invisible touch strip makes thumb grabbing effortless
        val touchContainer = FrameLayout(service).apply {
            layoutParams = FrameLayout.LayoutParams(dp(26), dp(88))
        }

        val pillBar = EdgeProgressHandleView(service)
        val barParams = FrameLayout.LayoutParams(dp(7), dp(72)).apply {
            gravity = (if (onRight) Gravity.END else Gravity.START) or Gravity.CENTER_VERTICAL
            marginEnd = if (onRight) dp(2) else 0
            marginStart = if (onRight) 0 else dp(2)
        }
        touchContainer.addView(pillBar, barParams)

        val params = WindowManager.LayoutParams(
            dp(26),
            dp(92),
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or (if (onRight) Gravity.END else Gravity.START)
            x = 0
            y = handleDockY.coerceIn(dp(64), (screenHeight() - dp(160)).coerceAtLeast(dp(120)))
        }

        var initY = 0
        var touchX = 0f
        var touchY = 0f
        var dragged = false
        var swipedToOpen = false

        touchContainer.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    markInteraction()
                    initY = params.y
                    touchX = event.rawX
                    touchY = event.rawY
                    dragged = false
                    swipedToOpen = false
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    if (swipedToOpen) return@setOnTouchListener true
                    val dx = event.rawX - touchX
                    val dy = event.rawY - touchY
                    // Swipe inward smoothly opens the Smart Panel once per gesture
                    val swipedInward = if (onRight) dx < -dp(24) else dx > dp(24)
                    if (swipedInward && abs(dy) < dp(36)) {
                        swipedToOpen = true
                        setExpanded(true)
                        return@setOnTouchListener true
                    }
                    if (abs(dy) > dp(8)) {
                        dragged = true
                        handleDockY = (initY + dy.toInt()).coerceIn(dp(56), (screenHeight() - dp(140)).coerceAtLeast(dp(120)))
                        params.y = handleDockY
                        runCatching { windowManager.updateViewLayout(touchContainer, params) }
                    }
                    true
                }
                MotionEvent.ACTION_UP -> {
                    if (!dragged && !swipedToOpen) {
                        setExpanded(true)
                    }
                    true
                }
                else -> false
            }
        }

        runCatching {
            windowManager.addView(touchContainer, params)
            edgeHandleRoot = touchContainer
            edgeHandleBar = pillBar
            edgeHandleParams = params
            markInteraction()
        }
    }

    private fun renderHandleState(config: ScrollConfig, runtime: ServiceRuntimeState) {
        val total = runtime.countdownTotalMs.coerceAtLeast(1_000L)
        val remaining = runtime.countdownRemainingMs.coerceIn(0L, total)
        val progress = when {
            !runtime.isAutoScrollRunning -> 0f
            config.autoDetectDuration && runtime.detection.detectedDurationMs > 0L ->
                runtime.detection.progressFraction.coerceIn(0f, 1f)
            else -> 1f - (remaining.toFloat() / total.toFloat())
        }
        val stateColor = when {
            !runtime.isAutoScrollRunning -> Color.parseColor("#94A3B8")
            runtime.pauseReason != null -> Color.parseColor("#FBBF24")
            else -> Color.parseColor("#25F4EE")
        }
        // Live redraw keeps the collapsed handle showing exact countdown progress just like the open panel!
        edgeHandleBar?.updateState(progress, stateColor, runtime.isAutoScrollRunning)

        edgeHandleParams?.let { lp ->
            val maxY = (screenHeight() - dp(140)).coerceAtLeast(dp(120))
            val clampedY = handleDockY.coerceIn(dp(56), maxY)
            if (lp.y != clampedY) {
                lp.y = clampedY
                handleDockY = clampedY
                edgeHandleRoot?.let { view ->
                    runCatching { windowManager.updateViewLayout(view, lp) }
                }
            }
        }
        val activeAlpha = (config.overlayOpacityPercent.coerceIn(50, 100)) / 100f
        if (!config.overlayAutoDimIdle || System.currentTimeMillis() - lastInteractionMs < 3_500L) {
            edgeHandleRoot?.animate()?.cancel()
            edgeHandleRoot?.alpha = activeAlpha
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private fun ensurePanelAttached(onRight: Boolean) {
        if (panelRoot != null) return

        val panel = LinearLayout(service).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(10), dp(10), dp(10), dp(10))
            background = GradientDrawable().apply {
                setColor(Color.parseColor("#EB0B0F18"))
                cornerRadius = dp(24).toFloat()
                setStroke(dp(1), Color.parseColor("#6625F4EE"))
            }
            elevation = dp(12).toFloat()
        }

        // Header: Hide to edge + Move side button
        val topRow = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutParams = LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT,
                LinearLayout.LayoutParams.WRAP_CONTENT,
            )
        }

        val sideBtn = buildCircleButton("⇄", 34, "#94A3B8", "#1E2638") {
            markInteraction()
            onToggleEdgeSide()
        }
        val hideArrow = if (onRight) "»" else "«"
        val collapseBtn = buildCircleButton(hideArrow, 34, "#25F4EE", "#103238") {
            setExpanded(false)
        }
        val spacer = View(service).apply {
            layoutParams = LinearLayout.LayoutParams(0, 1, 1f)
        }
        topRow.addView(sideBtn)
        topRow.addView(spacer)
        topRow.addView(collapseBtn)
        panel.addView(topRow)

        // Central Play / Pause ring
        val ringHolder = FrameLayout(service).apply {
            layoutParams = LinearLayout.LayoutParams(dp(58), dp(58)).apply {
                topMargin = dp(8)
            }
        }
        val ring = CountdownRingView(service).apply {
            layoutParams = FrameLayout.LayoutParams(dp(58), dp(58))
        }
        val playBtn = TextView(service).apply {
            text = "▶"
            textSize = 19f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#25F4EE"))
            layoutParams = FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT,
                FrameLayout.LayoutParams.MATCH_PARENT,
            )
            setOnClickListener {
                markInteraction()
                onTogglePlayPause()
            }
        }
        ringHolder.addView(ring)
        ringHolder.addView(playBtn)
        panel.addView(ringHolder)

        // Status readout
        val status = TextView(service).apply {
            text = "Siap"
            textSize = 11f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#E2E8F0"))
            setPadding(0, dp(4), 0, dp(6))
        }
        panel.addView(status)

        // Main Gesture Buttons (Prev, Next, Like)
        val gestureCol = LinearLayout(service).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
        }
        gestureCol.addView(buildCircleButton("↑", 38, "#F1F5F9", "#1E2638") {
            markInteraction()
            onPreviousVideo()
        })
        gestureCol.addView(buildCircleButton("↓", 38, "#F1F5F9", "#1E2638") {
            markInteraction()
            onNextVideo()
        })
        gestureCol.addView(buildCircleButton("♥", 38, "#FE2C55", "#3C1422") {
            markInteraction()
            onDoubleTapLike()
        })
        panel.addView(gestureCol)

        // Quick Speed / Interval Chips inside Smart Panel
        if (!currentConfig.overlayCompactMode) {
            val chipRow1 = LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(8), 0, 0)
            }
            val cAuto = buildSpeedChip("Auto") {
                markInteraction()
                onQuickSetInterval(true, currentConfig.fallbackIntervalSeconds)
            }
            val c10 = buildSpeedChip("10d") {
                markInteraction()
                onQuickSetInterval(false, 10)
            }
            chipRow1.addView(cAuto)
            chipRow1.addView(c10)
            panel.addView(chipRow1)

            val chipRow2 = LinearLayout(service).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER
                setPadding(0, dp(4), 0, 0)
            }
            val c15 = buildSpeedChip("15d") {
                markInteraction()
                onQuickSetInterval(false, 15)
            }
            val c20 = buildSpeedChip("20d") {
                markInteraction()
                onQuickSetInterval(false, 20)
            }
            chipRow2.addView(c15)
            chipRow2.addView(c20)
            panel.addView(chipRow2)

            chipAuto = cAuto
            chip10 = c10
            chip15 = c15
            chip20 = c20
        } else {
            chipAuto = null
            chip10 = null
            chip15 = null
            chip20 = null
        }

        // Open TikScroll App Shortcut
        val openAppBtn = TextView(service).apply {
            text = "Pengaturan"
            textSize = 10f
            gravity = Gravity.CENTER
            setTextColor(Color.parseColor("#94A3B8"))
            setPadding(dp(8), dp(8), dp(8), dp(2))
            setOnClickListener {
                setExpanded(false)
                val intent = Intent(service, MainActivity::class.java).apply {
                    addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                }
                runCatching { service.startActivity(intent) }
            }
        }
        panel.addView(openAppBtn)

        val maxPanelY = (screenHeight() - dp(340)).coerceAtLeast(dp(120))
        val params = WindowManager.LayoutParams(
            dp(148),
            WindowManager.LayoutParams.WRAP_CONTENT,
            WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT,
        ).apply {
            gravity = Gravity.TOP or (if (onRight) Gravity.END else Gravity.START)
            x = dp(6)
            // Compute clamped panel Y locally without overwriting the collapsed handle's handleDockY
            y = handleDockY.coerceIn(dp(56), maxPanelY)
        }

        var initY = 0
        var touchY = 0f
        var moved = false

        panel.setOnTouchListener { _, event ->
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    markInteraction()
                    initY = params.y
                    touchY = event.rawY
                    moved = false
                    false
                }
                MotionEvent.ACTION_MOVE -> {
                    val dy = (event.rawY - touchY).toInt()
                    if (abs(dy) > dp(10)) {
                        moved = true
                        val newPanelY = (initY + dy).coerceIn(dp(56), maxPanelY)
                        params.y = newPanelY
                        handleDockY = newPanelY.coerceIn(dp(56), (screenHeight() - dp(140)).coerceAtLeast(dp(120)))
                        runCatching { windowManager.updateViewLayout(panel, params) }
                    }
                    moved
                }
                MotionEvent.ACTION_UP -> moved
                else -> false
            }
        }

        runCatching {
            windowManager.addView(panel, params)
            panelRoot = panel
            panelParams = params
            statusRingView = ring
            playPauseBtn = playBtn
            statusText = status
            hideBtn = collapseBtn
            markInteraction()
        }
    }

    private fun renderPanelState(config: ScrollConfig, runtime: ServiceRuntimeState) {
        val total = runtime.countdownTotalMs.coerceAtLeast(1_000L)
        val remaining = runtime.countdownRemainingMs.coerceIn(0L, total)
        val progress = when {
            !runtime.isAutoScrollRunning -> 0f
            config.autoDetectDuration && runtime.detection.detectedDurationMs > 0L ->
                runtime.detection.progressFraction.coerceIn(0f, 1f)
            else -> 1f - (remaining.toFloat() / total.toFloat())
        }
        statusRingView?.updateProgress(progress, runtime.isAutoScrollRunning && runtime.pauseReason == null)
        playPauseBtn?.text = if (runtime.isAutoScrollRunning) "❚❚" else "▶"
        playPauseBtn?.setTextColor(
            Color.parseColor(
                when {
                    !runtime.isAutoScrollRunning -> "#94A3B8"
                    runtime.pauseReason != null -> "#FBBF24"
                    else -> "#25F4EE"
                },
            ),
        )
        panelParams?.let { lp ->
            val maxPanelY = (screenHeight() - dp(340)).coerceAtLeast(dp(120))
            val clampedY = lp.y.coerceIn(dp(56), maxPanelY)
            if (lp.y != clampedY) {
                lp.y = clampedY
                panelRoot?.let { view ->
                    runCatching { windowManager.updateViewLayout(view, lp) }
                }
            }
        }
        val sec = if (remaining > 0L) (remaining + 999L) / 1_000L else 0L
        val speed = runtime.detection.playbackSpeed
        val speedLabel = if (abs(speed - 1.0f) >= 0.08f) {
            " (${String.format(java.util.Locale.US, "%.1f", speed)}x)"
        } else {
            ""
        }
        statusText?.text = when {
            !runtime.isAutoScrollRunning -> "Standby"
            runtime.pauseReason != null -> "Menunggu..."
            config.autoDetectDuration && runtime.detection.detectedDurationMs > 0L -> "Auto • ${sec}d$speedLabel"
            else -> "Aktif • ${sec}d"
        }

        styleSpeedChip(chipAuto, config.autoDetectDuration)
        styleSpeedChip(chip10, !config.autoDetectDuration && config.fallbackIntervalSeconds == 10)
        styleSpeedChip(chip15, !config.autoDetectDuration && config.fallbackIntervalSeconds == 15)
        styleSpeedChip(chip20, !config.autoDetectDuration && config.fallbackIntervalSeconds == 20)

        panelRoot?.alpha = (config.overlayOpacityPercent.coerceIn(50, 100)) / 100f
    }

    private fun buildCircleButton(
        symbol: String,
        sizeDp: Int,
        colorHex: String,
        bgHex: String,
        onClick: () -> Unit,
    ): TextView = TextView(service).apply {
        text = symbol
        textSize = if (sizeDp >= 34) 15f else 13f
        gravity = Gravity.CENTER
        setTextColor(Color.parseColor(colorHex))
        layoutParams = LinearLayout.LayoutParams(dp(sizeDp), dp(sizeDp)).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        background = GradientDrawable().apply {
            setColor(Color.parseColor(bgHex))
            cornerRadius = dp(sizeDp / 2).toFloat()
        }
        setOnClickListener { onClick() }
    }

    private fun buildSpeedChip(label: String, onClick: () -> Unit): TextView = TextView(service).apply {
        text = label
        textSize = 10f
        gravity = Gravity.CENTER
        layoutParams = LinearLayout.LayoutParams(dp(50), dp(26)).apply {
            marginStart = dp(2)
            marginEnd = dp(2)
        }
        setOnClickListener { onClick() }
    }

    private fun styleSpeedChip(view: TextView?, selected: Boolean) {
        view ?: return
        if (view.tag == selected) return
        view.tag = selected
        view.setTextColor(Color.parseColor(if (selected) "#041416" else "#CBD5E1"))
        view.background = GradientDrawable().apply {
            setColor(Color.parseColor(if (selected) "#25F4EE" else "#1E2638"))
            cornerRadius = dp(10).toFloat()
        }
    }

    private fun markInteraction() {
        lastInteractionMs = System.currentTimeMillis()
        mainHandler.removeCallbacks(autoDimHandleRunnable)
        mainHandler.removeCallbacks(autoCollapseRunnable)

        if (!isExpanded) {
            edgeHandleRoot?.animate()?.cancel()
            edgeHandleRoot?.animate()?.alpha(
                (currentConfig.overlayOpacityPercent.coerceIn(45, 100)) / 100f,
            )?.setDuration(140L)?.start()
            if (currentConfig.overlayAutoDimIdle) {
                mainHandler.postDelayed(autoDimHandleRunnable, 3_600L)
            }
        } else if (currentConfig.overlayAutoCollapsePanel) {
            mainHandler.postDelayed(autoCollapseRunnable, 6_500L)
        }
    }

    private fun detachHandle() {
        edgeHandleRoot?.let { view ->
            view.animate().cancel()
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { runCatching { windowManager.removeView(view) } }
        }
        edgeHandleRoot = null
        edgeHandleBar = null
        edgeHandleParams = null
    }

    private fun detachPanel() {
        panelRoot?.let { view ->
            view.animate().cancel()
            runCatching { windowManager.removeViewImmediate(view) }
                .onFailure { runCatching { windowManager.removeView(view) } }
        }
        panelRoot = null
        panelParams = null
        statusRingView = null
        playPauseBtn = null
        statusText = null
        hideBtn = null
        chipAuto = null
        chip10 = null
        chip15 = null
        chip20 = null
    }

    private fun syncDimmer(config: ScrollConfig, runtime: ServiceRuntimeState) {
        val active = config.oledDimmerEnabled &&
            runtime.isScreenOn &&
            (config.alwaysKeepOverlayVisible || !config.onlyInTikTok || runtime.isInTargetApp)
        if (active) {
            val alphaInt = ((config.oledDimmerPercent.coerceIn(5, 70) / 100f) * 255).toInt()
            val color = Color.argb(alphaInt, 0, 0, 0)
            if (dimmerView == null) {
                val view = View(service).apply { setBackgroundColor(color) }
                val params = WindowManager.LayoutParams(
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.MATCH_PARENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                        WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                        WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                        WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS,
                    PixelFormat.TRANSLUCENT,
                ).apply {
                    if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.P) {
                        layoutInDisplayCutoutMode =
                            WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
                    }
                }
                runCatching {
                    windowManager.addView(view, params)
                    dimmerView = view
                }
            } else {
                dimmerView?.setBackgroundColor(color)
            }
        } else {
            detachDimmer()
        }
    }

    private fun detachDimmer() {
        dimmerView?.let { runCatching { windowManager.removeView(it) } }
        dimmerView = null
    }

    private class EdgeProgressHandleView(context: Context) : View(context) {
        private var progress = 0f
        private var accentColor = Color.parseColor("#25F4EE")
        private var isActive = false
        private val rect = RectF()
        private val fillRect = RectF()
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = Color.parseColor("#AA1E293B")
        }
        private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 2f
            color = Color.parseColor("#77FFFFFF")
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.FILL
            color = accentColor
        }

        fun updateState(progressFraction: Float, color: Int, active: Boolean) {
            progress = progressFraction.coerceIn(0f, 1f)
            accentColor = color
            isActive = active
            progressPaint.color = color
            borderPaint.color = if (active) Color.parseColor("#AAFFFFFF") else Color.parseColor("#55FFFFFF")
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val w = width.toFloat()
            val h = height.toFloat()
            val r = w / 2f
            rect.set(1f, 1f, w - 1f, h - 1f)
            canvas.drawRoundRect(rect, r, r, trackPaint)

            if (isActive) {
                val fillFraction = progress.coerceAtLeast(0.18f)
                val fillTop = h - (h * fillFraction)
                fillRect.set(1f, fillTop.coerceAtLeast(1f), w - 1f, h - 1f)
                canvas.drawRoundRect(fillRect, r, r, progressPaint)
            } else {
                fillRect.set(1f, h * 0.25f, w - 1f, h * 0.75f)
                canvas.drawRoundRect(fillRect, r, r, progressPaint)
            }
            canvas.drawRoundRect(rect, r, r, borderPaint)
        }
    }

    private class CountdownRingView(context: Context) : View(context) {
        private var progress = 0f
        private var isActive = false
        private val rect = RectF()
        private val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
            color = Color.parseColor("#334155")
        }
        private val progressPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 7f
            strokeCap = Paint.Cap.ROUND
            color = Color.parseColor("#25F4EE")
        }

        fun updateProgress(value: Float, active: Boolean) {
            progress = value.coerceIn(0f, 1f)
            isActive = active
            progressPaint.color = Color.parseColor(if (active) "#25F4EE" else "#64748B")
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            super.onDraw(canvas)
            val pad = 7f
            rect.set(pad, pad, width - pad, height - pad)
            canvas.drawArc(rect, 0f, 360f, false, trackPaint)
            if (isActive || progress > 0.01f) {
                canvas.drawArc(rect, -90f, 360f * progress, false, progressPaint)
            }
        }
    }
}
