package com.example.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.view.KeyEvent
import android.view.accessibility.AccessibilityEvent
import android.view.accessibility.AccessibilityWindowInfo
import com.example.data.DetectionSource
import com.example.data.ScrollConfig
import com.example.data.ScrollPreferencesRepository
import com.example.data.TikTokPackages
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Hardened AccessibilityService with:
 * - Multi-window TikTok foreground detection (ignores SystemUI, IME, and overlay windows)
 * - Gesture watchdog timeout (never gets stuck permanently in scrolling state)
 * - Persistent Smart Panel edge handle that stays ON continuously
 * - Auto-resume intent across brief system service reconnects
 * - Battery-conscious adaptive polling, shake-to-pause, volume key scroll & OLED dimmer
 */
class AutoScrollAccessibilityService : AccessibilityService() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var preferencesRepository: ScrollPreferencesRepository
    private lateinit var durationDetector: VideoDurationDetector
    private lateinit var gestureEngine: ScrollGestureEngine
    private lateinit var overlayController: FloatingOverlayController
    private lateinit var shakeDetector: ShakePauseDetector

    private var configJob: Job? = null
    private var commandJob: Job? = null
    private var scrollLoopJob: Job? = null
    private var autoLikeJob: Job? = null

    private var currentConfig = ScrollConfig()
    private var activePackageName = ""
    private var isScreenOn = true
    private var isSystemPowerSave = false
    private var batteryPercent = 100
    private var isCharging = false

    private var currentVideoElapsedMs = 0L
    private var currentVideoWatchMs = 0L
    private var lastTickMs = 0L
    private var sessionStartMs = 0L
    private var sleepTimerDeadlineMs = 0L
    private var lastAppliedSleepTimerMinutes = -1
    private var videosSinceLastLike = 0
    private var isScrollingNow = false
    private var scrollingStartedAtMs = 0L
    private var lastOwnScrollMs = 0L
    private var lastManualResetMs = 0L
    private var lastSeenTikTokMs = 0L
    private var lastMediaVideoKey = ""
    private var wasPausedOrWaiting = false
    private var endReachedAtMs = 0L

    private val systemStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    isScreenOn = false
                    ScrollServiceState.updateRuntime { it.copy(isScreenOn = false) }
                    if (currentConfig.pauseOnScreenOff && scrollLoopJob?.isActive == true) {
                        // Temporarily idle loop without clearing user intent if autoResume is ON
                        ScrollServiceState.updateRuntime {
                            it.copy(pauseReason = "Layar mati — hemat daya")
                        }
                    }
                    refreshOverlay()
                }
                Intent.ACTION_SCREEN_ON -> {
                    isScreenOn = true
                    lastTickMs = System.currentTimeMillis()
                    ScrollServiceState.updateRuntime {
                        it.copy(
                            isScreenOn = true,
                            pauseReason = if (it.pauseReason?.startsWith("Layar mati") == true) null else it.pauseReason,
                        )
                    }
                    updateDetectedForegroundApp()
                    refreshOverlay()
                }
                Intent.ACTION_BATTERY_CHANGED -> {
                    val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
                    val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
                    val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
                    if (level >= 0) {
                        batteryPercent = (level * 100 / scale).coerceIn(0, 100)
                    }
                    isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
                        status == BatteryManager.BATTERY_STATUS_FULL
                    ScrollServiceState.updateRuntime {
                        it.copy(batteryPercent = batteryPercent, isCharging = isCharging)
                    }
                    if (scrollLoopJob?.isActive == true) {
                        checkLowBatteryGuard()
                    }
                }
                PowerManager.ACTION_POWER_SAVE_MODE_CHANGED -> {
                    val pm = getSystemService(PowerManager::class.java)
                    isSystemPowerSave = pm?.isPowerSaveMode == true
                    ScrollServiceState.updateRuntime {
                        it.copy(isSystemPowerSaveMode = isSystemPowerSave)
                    }
                }
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        preferencesRepository = ScrollPreferencesRepository(applicationContext)
        durationDetector = VideoDurationDetector()
        gestureEngine = ScrollGestureEngine(this)
        overlayController = FloatingOverlayController(
            service = this,
            onTogglePlayPause = { toggleAutoScroll() },
            onNextVideo = { triggerNextVideo("Smart Panel: Berikutnya") },
            onPreviousVideo = { triggerPreviousVideo("Smart Panel: Sebelumnya") },
            onDoubleTapLike = { triggerAutoLike("Smart Panel: Suka") },
            onQuickSetInterval = { autoDetect, seconds ->
                val updated = currentConfig.copy(
                    autoDetectDuration = autoDetect,
                    fallbackIntervalSeconds = seconds,
                )
                currentConfig = updated
                ScrollServiceState.updateConfig(updated)
                serviceScope.launch {
                    preferencesRepository.updateConfig {
                        it.copy(
                            autoDetectDuration = autoDetect,
                            fallbackIntervalSeconds = seconds,
                        )
                    }
                }
            },
            onToggleEdgeSide = {
                val updated = currentConfig.copy(overlayEdgeRight = !currentConfig.overlayEdgeRight)
                currentConfig = updated
                ScrollServiceState.updateConfig(updated)
                serviceScope.launch {
                    preferencesRepository.updateConfig {
                        it.copy(overlayEdgeRight = !it.overlayEdgeRight)
                    }
                }
            },
        )
        shakeDetector = ShakePauseDetector(this) {
            if (currentConfig.shakeToPauseEnabled && ScrollServiceState.runtime.value.isAutoScrollRunning) {
                vibrateShort()
                stopAutoScroll("Dijeda oleh goyangan perangkat", clearIntent = true)
            }
        }

        val pm = getSystemService(PowerManager::class.java)
        isSystemPowerSave = pm?.isPowerSaveMode == true
        isScreenOn = pm?.isInteractive != false
        val ignoringBat = ScrollServiceState.isIgnoringBatteryOptimizations(this)

        registerSystemReceivers()
        updateDetectedForegroundApp()

        ScrollServiceState.updateRuntime {
            it.copy(
                isAccessibilityEnabled = true,
                isServiceConnected = true,
                isScreenOn = isScreenOn,
                isSystemPowerSaveMode = isSystemPowerSave,
                isIgnoringBatteryOptimizations = ignoringBat,
                statusMessage = "Layanan aktif & Smart Panel siap",
            )
        }

        observePreferences()
        observeCommands()

        // Restore running state if Android briefly restarted the AccessibilityService
        serviceScope.launch {
            val cfg = preferencesRepository.configFlow.first()
            currentConfig = cfg
            val wasRunning = preferencesRepository.lastRunningIntentFlow.first()
            refreshOverlay()
            if (cfg.autoResumeOnReconnect && wasRunning) {
                startAutoScroll()
            }
        }
    }

    private fun registerSystemReceivers() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_BATTERY_CHANGED)
            addAction(PowerManager.ACTION_POWER_SAVE_MODE_CHANGED)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            registerReceiver(systemStateReceiver, filter, RECEIVER_NOT_EXPORTED)
        } else {
            registerReceiver(systemStateReceiver, filter)
        }
    }

    private fun observePreferences() {
        configJob?.cancel()
        configJob = serviceScope.launch {
            preferencesRepository.configFlow.collect { config ->
                currentConfig = config
                shakeDetector.updateSensitivity(config.shakeSensitivity)
                ScrollServiceState.updateConfig(config)
                // Dynamically recalculate sleep timer deadline when changed while running
                if (scrollLoopJob?.isActive == true &&
                    config.autoStopTimerMinutes != lastAppliedSleepTimerMinutes
                ) {
                    lastAppliedSleepTimerMinutes = config.autoStopTimerMinutes
                    sleepTimerDeadlineMs = if (config.autoStopTimerMinutes > 0) {
                        System.currentTimeMillis() + config.autoStopTimerMinutes * 60_000L
                    } else {
                        0L
                    }
                }
                syncShakeSensorState()
                refreshOverlay()
            }
        }
    }

    private fun observeCommands() {
        commandJob?.cancel()
        commandJob = serviceScope.launch {
            ScrollServiceState.commands.collect { cmd ->
                when (cmd) {
                    ServiceCommand.ToggleRunning -> toggleAutoScroll()
                    ServiceCommand.Start -> startAutoScroll()
                    ServiceCommand.Pause -> stopAutoScroll("Dijeda pengguna", clearIntent = true)
                    ServiceCommand.ScrollNext -> triggerNextVideo("Gestur manual: Berikutnya")
                    ServiceCommand.ScrollPrevious -> triggerPreviousVideo("Gestur manual: Sebelumnya")
                    ServiceCommand.TriggerLike -> triggerAutoLike("Gestur manual: Suka")
                    ServiceCommand.RefreshOverlay -> refreshOverlay()
                    ServiceCommand.ExpandPanel -> overlayController.setExpanded(true)
                    ServiceCommand.HidePanelToHandle -> overlayController.setExpanded(false)
                    ServiceCommand.TogglePanelExpanded -> overlayController.toggleExpanded()
                }
            }
        }
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event == null) return
        when (event.eventType) {
            AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED,
            AccessibilityEvent.TYPE_WINDOWS_CHANGED -> {
                updateDetectedForegroundApp()
                refreshOverlay()
            }
            AccessibilityEvent.TYPE_VIEW_SCROLLED -> {
                // Reset video timer when user manually swipes to a new TikTok video
                val eventPkg = event.packageName?.toString()
                val now = System.currentTimeMillis()
                if (!eventPkg.isNullOrBlank() &&
                    TikTokPackages.isTikTok(eventPkg) &&
                    scrollLoopJob?.isActive == true &&
                    !isScrollingNow &&
                    now - lastOwnScrollMs > 1_100L &&
                    now - lastManualResetMs > 450L
                ) {
                    lastManualResetMs = now
                    currentVideoElapsedMs = 0L
                    currentVideoWatchMs = 0L
                    endReachedAtMs = 0L
                    lastTickMs = now
                    durationDetector.resetTracking()
                }
            }
            AccessibilityEvent.TYPE_WINDOW_CONTENT_CHANGED -> {
                // Cheap fallback if TikTok resumed without a WINDOW_STATE_CHANGED event
                val eventPkg = event.packageName?.toString()
                if (!eventPkg.isNullOrBlank() &&
                    TikTokPackages.isTikTok(eventPkg) &&
                    !TikTokPackages.isTikTok(activePackageName)
                ) {
                    updateDetectedForegroundApp()
                    refreshOverlay()
                }
            }
            else -> Unit
        }
    }

    /**
     * Accurately inspects active/focused application windows while ignoring SystemUI shade,
     * keyboards, Android overlays, and background apps stacked behind TikScroll or launcher.
     */
    private fun updateDetectedForegroundApp(): String {
        var foundFocusedApp: String? = null
        var foundFallbackApp: String? = null

        // Priority 1: Explicitly focused/active application window from multi-window list
        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        for (window in allWindows) {
            if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                val root = window.root ?: continue
                runCatching { root.refresh() }
                val pkg = root.packageName?.toString()
                if (pkg.isNullOrBlank() || TikTokPackages.isIgnoredSystemPackage(pkg)) continue
                if (window.isFocused || window.isActive) {
                    foundFocusedApp = pkg
                    break
                }
                if (foundFallbackApp == null) {
                    foundFallbackApp = pkg
                }
            }
        }

        // Priority 2: rootInActiveWindow (including our own TikScroll package so we stop swiping inside TikScroll!)
        if (foundFocusedApp == null) {
            val activeRoot = rootInActiveWindow
            if (activeRoot != null) {
                runCatching { activeRoot.refresh() }
                val rootPkg = activeRoot.packageName?.toString()
                if (!rootPkg.isNullOrBlank() && !TikTokPackages.isIgnoredSystemPackage(rootPkg)) {
                    foundFocusedApp = rootPkg
                }
            }
        }

        val resolved = foundFocusedApp ?: foundFallbackApp
        if (!resolved.isNullOrBlank()) {
            applyDetectedPackage(resolved, isExplicitFocus = foundFocusedApp != null)
        }
        return activePackageName
    }

    private fun applyDetectedPackage(pkg: String, isExplicitFocus: Boolean) {
        val inTikTok = TikTokPackages.isTikTok(pkg)
        if (inTikTok) {
            lastSeenTikTokMs = System.currentTimeMillis()
        } else if (isExplicitFocus) {
            // User explicitly switched to TikScroll or another real app: drop TikTok grace window immediately!
            lastSeenTikTokMs = 0L
        }
        if (pkg == activePackageName) return
        activePackageName = pkg
        ScrollServiceState.updateRuntime {
            it.copy(
                isInTargetApp = inTikTok,
                detection = it.detection.copy(packageName = pkg),
            )
        }
    }

    override fun onKeyEvent(event: KeyEvent): Boolean {
        if (!currentConfig.volumeKeyScrollEnabled) return false
        val pkg = updateDetectedForegroundApp()
        val inAllowedApp = !currentConfig.onlyInTikTok || TikTokPackages.isTikTok(pkg)
        if (!inAllowedApp) return false

        if (event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            return when (event.keyCode) {
                KeyEvent.KEYCODE_VOLUME_DOWN -> {
                    triggerNextVideo("Tombol Volume Bawah: Berikutnya")
                    true
                }
                KeyEvent.KEYCODE_VOLUME_UP -> {
                    triggerPreviousVideo("Tombol Volume Atas: Sebelumnya")
                    true
                }
                else -> false
            }
        }
        return false
    }

    override fun onInterrupt() {
        // Do NOT kill auto-scroll on transient Android accessibility interrupts!
        isScrollingNow = false
    }

    override fun onDestroy() {
        super.onDestroy()
        stopAutoScroll("Layanan dihentikan sistem", clearIntent = false)
        shakeDetector.stop()
        overlayController.release()
        runCatching { unregisterReceiver(systemStateReceiver) }
        ScrollServiceState.updateRuntime {
            it.copy(
                isServiceConnected = false,
                isAutoScrollRunning = false,
                isSmartPanelExpanded = false,
                statusMessage = "Layanan nonaktif",
            )
        }
        serviceScope.cancel()
    }

    private fun toggleAutoScroll() {
        if (ScrollServiceState.runtime.value.isAutoScrollRunning) {
            stopAutoScroll("Dijeda pengguna", clearIntent = true)
        } else {
            startAutoScroll()
        }
    }

    private fun startAutoScroll() {
        if (scrollLoopJob?.isActive == true) return
        if (!checkLowBatteryGuard()) return

        currentVideoElapsedMs = 0L
        currentVideoWatchMs = 0L
        endReachedAtMs = 0L
        isScrollingNow = false
        lastOwnScrollMs = 0L
        wasPausedOrWaiting = false
        lastMediaVideoKey = ""
        lastTickMs = System.currentTimeMillis()
        sessionStartMs = lastTickMs
        durationDetector.resetTracking()
        lastAppliedSleepTimerMinutes = currentConfig.autoStopTimerMinutes
        sleepTimerDeadlineMs = if (currentConfig.autoStopTimerMinutes > 0) {
            lastTickMs + currentConfig.autoStopTimerMinutes * 60_000L
        } else {
            0L
        }

        serviceScope.launch { preferencesRepository.setLastRunningIntent(true) }

        ScrollServiceState.updateRuntime {
            it.copy(
                isAutoScrollRunning = true,
                pauseReason = null,
                statusMessage = "Auto scroll aktif",
                countdownTotalMs = currentConfig.fallbackIntervalSeconds * 1_000L,
                countdownRemainingMs = currentConfig.fallbackIntervalSeconds * 1_000L,
            )
        }
        syncShakeSensorState()
        vibrateShort()
        refreshOverlay()

        scrollLoopJob = serviceScope.launch {
            while (isActive) {
                val now = System.currentTimeMillis()
                val dt = (now - lastTickMs).coerceIn(0L, 5_000L)
                lastTickMs = now

                val cfg = currentConfig
                val basePoll = cfg.batteryMode.pollIntervalMs
                val adaptivePoll = if (isSystemPowerSave && basePoll < 1_600L) 1_600L else basePoll

                // Watchdog: recover automatically if Android drops a GestureResultCallback
                if (isScrollingNow && now - scrollingStartedAtMs > cfg.swipeDurationMs.toLong() + 1_200L) {
                    isScrollingNow = false
                }

                // Check sleep timer
                val sleepRemainingSec = if (sleepTimerDeadlineMs > 0L) {
                    ((sleepTimerDeadlineMs - now) / 1_000L).coerceAtLeast(0L)
                } else {
                    0L
                }
                if (sleepTimerDeadlineMs > 0L && now >= sleepTimerDeadlineMs) {
                    stopAutoScroll("Timer tidur selesai — hemat baterai", clearIntent = true)
                    break
                }

                // Pause ticks safely when screen is OFF without killing user session
                if (!isScreenOn && cfg.pauseOnScreenOff) {
                    wasPausedOrWaiting = true
                    delay(adaptivePoll)
                    continue
                }

                // Always refresh foreground app accurately with a brief grace window
                // only when transitioning across transient system windows (never when another real app is focused)
                val currentPkg = updateDetectedForegroundApp()
                val inTikTokNow = TikTokPackages.isTikTok(currentPkg)
                if (inTikTokNow) lastSeenTikTokMs = now
                val withinGraceWindow = lastSeenTikTokMs > 0L && (now - lastSeenTikTokMs <= 1_800L)
                val inAllowedApp = !cfg.onlyInTikTok || inTikTokNow || withinGraceWindow
                if (!inAllowedApp) {
                    wasPausedOrWaiting = true
                    ScrollServiceState.updateRuntime {
                        it.copy(
                            pauseReason = "Menunggu TikTok dibuka",
                            statusMessage = "Aktif — menunggu TikTok",
                            sleepTimerRemainingSeconds = sleepRemainingSec,
                        )
                    }
                    refreshOverlay()
                    delay(adaptivePoll)
                    continue
                }

                // Layer 1: Query exact MediaSession from TikTok (if Notification Access granted)
                val notifEnabled = ScrollServiceState.isNotificationListenerEnabled(this@AutoScrollAccessibilityService)
                val mediaSession = if ((cfg.autoDetectDuration || cfg.pauseOnVideoPaused) && notifEnabled) {
                    MediaDurationListenerService.queryActiveTikTokSession(
                        context = this@AutoScrollAccessibilityService,
                        onlyTikTok = cfg.onlyInTikTok,
                    )
                } else {
                    null
                }

                // Detect manual switch to a new video via MediaSession title/duration change
                if (mediaSession != null && (mediaSession.title.isNotBlank() || mediaSession.durationMs > 0L)) {
                    val videoKey = "${mediaSession.title}|${mediaSession.durationMs}"
                    if (lastMediaVideoKey.isNotEmpty() && videoKey != lastMediaVideoKey && now - lastOwnScrollMs > 1_100L) {
                        currentVideoElapsedMs = 0L
                        currentVideoWatchMs = 0L
                        endReachedAtMs = 0L
                    }
                    lastMediaVideoKey = videoKey
                }

                // Layer 2: Find focused TikTok window root specifically (never scan our own Smart Panel overlay)
                val targetRoot = findTargetWindowRoot()
                val snapshot = if (cfg.autoDetectDuration || cfg.pauseOnCommentsOrInput || cfg.pauseOnVideoPaused || cfg.skipLiveStreams) {
                    durationDetector.inspect(
                        root = targetRoot,
                        maxNodes = cfg.batteryMode.maxNodesToScan,
                        mediaSession = mediaSession,
                        nowMs = now,
                    )
                } else {
                    ScrollServiceState.runtime.value.detection.copy(source = DetectionSource.SMART_FALLBACK)
                }

                val pauseReason = when {
                    cfg.pauseOnCommentsOrInput && snapshot.isCommentOrInputOpen -> "Komentar / input terbuka"
                    cfg.pauseOnVideoPaused && snapshot.isVideoPaused -> "Video dijeda"
                    else -> null
                }

                if (cfg.skipLiveStreams && snapshot.isLiveStream && !isScrollingNow && pauseReason == null) {
                    triggerNextVideo("Melewati siaran LIVE")
                    delay(adaptivePoll + 650L)
                    continue
                }

                val activeSec = ((now - sessionStartMs) / 1_000L).coerceAtLeast(0L)

                if (pauseReason != null) {
                    wasPausedOrWaiting = true
                    endReachedAtMs = 0L
                    ScrollServiceState.updateRuntime {
                        it.copy(
                            isNotificationListenerEnabled = notifEnabled,
                            isMediaSessionActive = mediaSession != null,
                            pauseReason = pauseReason,
                            statusMessage = pauseReason,
                            detection = snapshot,
                            sleepTimerRemainingSeconds = sleepRemainingSec,
                            stats = it.stats.copy(activeDurationSeconds = activeSec),
                        )
                    }
                    refreshOverlay()
                    delay(adaptivePoll)
                    continue
                }

                // Reset tick delta when resuming from screen-off/waiting/pause to prevent phantom elapsed jumps
                val effectiveDt = if (wasPausedOrWaiting) {
                    wasPausedOrWaiting = false
                    0L
                } else {
                    dt
                }
                currentVideoWatchMs += effectiveDt

                val fallbackMs = (cfg.fallbackIntervalSeconds.coerceIn(3, 180)) * 1_000L
                val maxWaitMs = (cfg.maxVideoWaitSeconds.coerceIn(15, 300)) * 1_000L
                val hasDetectedTotal = cfg.autoDetectDuration && snapshot.detectedDurationMs >= 2_500L
                val speed = snapshot.playbackSpeed.coerceIn(0.25f, 4.0f)

                // Immediately sync elapsed position with TikTok when sped up, slowed down, or scrubbed
                if (hasDetectedTotal && (snapshot.currentPositionMs > 0L || snapshot.seekAdjusted)) {
                    currentVideoElapsedMs = snapshot.currentPositionMs.coerceIn(0L, snapshot.detectedDurationMs)
                } else if (snapshot.seekAdjusted && snapshot.currentPositionMs > 0L) {
                    currentVideoElapsedMs = snapshot.currentPositionMs
                } else {
                    currentVideoElapsedMs += (effectiveDt * speed).toLong()
                }

                val effectiveWallTotalMs = if (hasDetectedTotal) {
                    val base = if (snapshot.source == DetectionSource.ESTIMATED_PROGRESS) {
                        snapshot.detectedDurationMs
                    } else {
                        (snapshot.detectedDurationMs / speed).toLong()
                    }
                    base.coerceAtLeast(1_000L).coerceAtMost(maxWaitMs)
                } else {
                    fallbackMs
                }

                val effectiveBufferMs = if (cfg.waitForFullVideoEnd) 0 else cfg.endBufferMs.coerceAtLeast(0)
                val remainingMs = if (hasDetectedTotal) {
                    (snapshot.remainingMs - effectiveBufferMs).coerceAtLeast(0L)
                } else {
                    (effectiveWallTotalMs - currentVideoWatchMs).coerceAtLeast(0L)
                }

                // Gate against stale frames right after *our own* swipe — NOT against watch time,
                // so scrubbing straight to the end of a video still triggers scroll right on time!
                val postSwipeSettled = lastOwnScrollMs == 0L || (now - lastOwnScrollMs >= 1_200L)

                val decision = VideoDurationDetector.evaluateEndOfVideoScroll(
                    autoDetectDuration = cfg.autoDetectDuration,
                    waitForFullVideoEnd = cfg.waitForFullVideoEnd,
                    scrollOnLoopReset = cfg.scrollOnLoopReset,
                    source = snapshot.source,
                    detectedDurationMs = snapshot.detectedDurationMs,
                    progressFraction = snapshot.progressFraction,
                    remainingMs = snapshot.remainingMs,
                    endBufferMs = cfg.endBufferMs,
                    currentVideoWatchMs = currentVideoWatchMs,
                    fallbackMs = fallbackMs,
                    maxWaitMs = maxWaitMs,
                    loopDetected = snapshot.loopDetected,
                    postSwipeSettled = postSwipeSettled,
                )

                val finishGraceMs = when (snapshot.source) {
                    DetectionSource.MEDIA_SESSION,
                    DetectionSource.TIME_TEXT,
                    -> 250L
                    DetectionSource.ESTIMATED_PROGRESS,
                    DetectionSource.SEEKBAR_RANGE,
                    -> 500L
                    else -> 0L
                }

                val graceElapsed = if (decision == VideoDurationDetector.EndDecision.WAIT_CONFIRM_END) {
                    if (endReachedAtMs == 0L) {
                        endReachedAtMs = now
                    }
                    now - endReachedAtMs >= finishGraceMs
                } else {
                    endReachedAtMs = 0L
                    false
                }

                val shouldScroll = !isScrollingNow && (
                    decision == VideoDurationDetector.EndDecision.SCROLL_NOW_LOOP ||
                        decision == VideoDurationDetector.EndDecision.SCROLL_NOW_EXACT ||
                        decision == VideoDurationDetector.EndDecision.SCROLL_NOW_FALLBACK ||
                        decision == VideoDurationDetector.EndDecision.SCROLL_NOW_MAX_WAIT ||
                        graceElapsed
                    )

                if (shouldScroll) {
                    endReachedAtMs = 0L
                    val autoHit = decision == VideoDurationDetector.EndDecision.SCROLL_NOW_LOOP ||
                        decision == VideoDurationDetector.EndDecision.SCROLL_NOW_EXACT ||
                        graceElapsed
                    if (autoHit) {
                        ScrollServiceState.updateRuntime {
                            it.copy(stats = it.stats.copy(autoDetectionsHit = it.stats.autoDetectionsHit + 1))
                        }
                    }
                    triggerNextVideo(
                        when {
                            decision == VideoDurationDetector.EndDecision.SCROLL_NOW_LOOP -> "Loop terdeteksi — lanjut"
                            decision == VideoDurationDetector.EndDecision.SCROLL_NOW_MAX_WAIT -> "Batas tunggu tercapai"
                            snapshot.source == DetectionSource.MEDIA_SESSION -> "MediaSession selesai"
                            autoHit -> "Video selesai 100%"
                            else -> "Interval pintar selesai"
                        },
                    )
                    // Longer settle delay lets TikTok switch MediaSession/SeekBar before re-polling
                    delay(cfg.swipeDurationMs.toLong() + 650L)
                    continue
                }

                val waitingFinalMoment = decision == VideoDurationDetector.EndDecision.WAIT_CONFIRM_END
                val activeSeekBarHolding = cfg.autoDetectDuration &&
                    snapshot.source == DetectionSource.SEEKBAR_RANGE &&
                    snapshot.progressFraction > 0.005f
                val displayTotalMs = if (activeSeekBarHolding) maxWaitMs else effectiveWallTotalMs
                val displayRemainingMs = when {
                    waitingFinalMoment -> 0L
                    activeSeekBarHolding -> (maxWaitMs - currentVideoWatchMs).coerceAtLeast(0L)
                    else -> remainingMs
                }

                val hasCustomSpeed = kotlin.math.abs(speed - 1.0f) >= 0.08f
                val speedSuffix = if (hasCustomSpeed) " • ${String.format(java.util.Locale.US, "%.1f", speed)}x" else ""
                ScrollServiceState.updateRuntime {
                    it.copy(
                        isNotificationListenerEnabled = notifEnabled,
                        isMediaSessionActive = mediaSession != null,
                        pauseReason = null,
                        statusMessage = when {
                            waitingFinalMoment -> "Memastikan video selesai..."
                            snapshot.seekAdjusted && hasDetectedTotal -> "Posisi disesuaikan$speedSuffix"
                            snapshot.source == DetectionSource.MEDIA_SESSION -> "Deteksi eksak$speedSuffix"
                            hasDetectedTotal -> "Deteksi aktif • ${snapshot.source.label}$speedSuffix"
                            snapshot.source == DetectionSource.SEEKBAR_RANGE -> "Membaca progres video..."
                            else -> "Interval pintar aktif"
                        },
                        countdownTotalMs = displayTotalMs,
                        countdownRemainingMs = displayRemainingMs,
                        sleepTimerRemainingSeconds = sleepRemainingSec,
                        detection = snapshot,
                        stats = it.stats.copy(activeDurationSeconds = activeSec),
                    )
                }
                refreshOverlay()

                // Precision tail-end burst & speed-aware polling so 1.5x/2x/seek/finish updates immediately
                val nearVideoEnd = waitingFinalMoment || remainingMs in 1L..3_500L || snapshot.progressFraction >= 0.85f
                val fastPlayback = speed > 1.25f || snapshot.seekAdjusted
                val nextDelay = when {
                    waitingFinalMoment && !isSystemPowerSave -> 160L
                    nearVideoEnd && !isSystemPowerSave -> adaptivePoll.coerceAtMost(280L)
                    fastPlayback && !isSystemPowerSave -> adaptivePoll.coerceAtMost(450L)
                    else -> adaptivePoll
                }
                delay(nextDelay)
            }
        }
    }

    private fun findTargetWindowRoot() = run {
        // Priority 1: Focused/active application window (never scan TikTok sitting behind TikScroll)
        val allWindows = runCatching { windows }.getOrNull().orEmpty()
        var focusedTikTok: android.view.accessibility.AccessibilityNodeInfo? = null
        var anyTikTok: android.view.accessibility.AccessibilityNodeInfo? = null
        var bestFallback: android.view.accessibility.AccessibilityNodeInfo? = null

        for (window in allWindows) {
            if (window.type == AccessibilityWindowInfo.TYPE_APPLICATION) {
                val r = window.root ?: continue
                runCatching { r.refresh() }
                val pkg = r.packageName?.toString()
                if (pkg.isNullOrBlank() || TikTokPackages.isIgnoredSystemPackage(pkg)) continue
                val isFocused = window.isFocused || window.isActive
                if (isFocused && pkg == packageName) {
                    // User is actively inside TikScroll settings — never return background TikTok
                    return@run null
                }
                if (TikTokPackages.isTikTok(pkg)) {
                    if (isFocused) focusedTikTok = r else if (anyTikTok == null) anyTikTok = r
                } else if (bestFallback == null && pkg != packageName) {
                    bestFallback = r
                }
            }
        }

        if (focusedTikTok != null) return@run focusedTikTok
        if (anyTikTok != null && TikTokPackages.isTikTok(activePackageName)) return@run anyTikTok

        // Priority 2: Active root window with explicit cache refresh
        val activeRoot = rootInActiveWindow
        if (activeRoot != null) {
            runCatching { activeRoot.refresh() }
            val rootPkg = activeRoot.packageName?.toString()
            if (rootPkg == packageName) return@run null
            if (TikTokPackages.isTikTok(rootPkg)) {
                return@run activeRoot
            }
        }

        if (!currentConfig.onlyInTikTok) bestFallback ?: activeRoot else null
    }

    private fun stopAutoScroll(reason: String, clearIntent: Boolean) {
        scrollLoopJob?.cancel()
        scrollLoopJob = null
        autoLikeJob?.cancel()
        autoLikeJob = null
        isScrollingNow = false
        wasPausedOrWaiting = false
        if (clearIntent) {
            serviceScope.launch { preferencesRepository.setLastRunningIntent(false) }
        }
        ScrollServiceState.updateRuntime {
            it.copy(
                isAutoScrollRunning = false,
                pauseReason = null,
                statusMessage = reason,
            )
        }
        syncShakeSensorState()
        refreshOverlay()
    }

    private fun triggerNextVideo(reason: String) {
        val now = System.currentTimeMillis()
        if (isScrollingNow && now - scrollingStartedAtMs < 1_500L) return
        isScrollingNow = true
        scrollingStartedAtMs = now
        lastOwnScrollMs = now
        currentVideoElapsedMs = 0L
        currentVideoWatchMs = 0L
        endReachedAtMs = 0L
        durationDetector.resetTracking()

        val cfg = currentConfig
        gestureEngine.performSwipeUp(
            durationMs = cfg.swipeDurationMs.toLong(),
            distancePercent = cfg.swipeDistancePercent,
            easing = cfg.easingProfile,
            naturalJitter = cfg.naturalJitterEnabled,
        ) { success ->
            isScrollingNow = false
            if (success) {
                videosSinceLastLike++
                // DataStore is the single source of truth for totalScrolledAllTime
                serviceScope.launch { preferencesRepository.incrementTotalScrolled(1) }
                ScrollServiceState.updateRuntime {
                    it.copy(
                        lastGestureLabel = reason,
                        stats = it.stats.copy(
                            videosScrolled = it.stats.videosScrolled + 1,
                        ),
                    )
                }
                if (cfg.hapticFeedbackEnabled) vibrateShort()
                if (cfg.autoLikeEnabled && videosSinceLastLike >= cfg.autoLikeEveryN.coerceAtLeast(1)) {
                    videosSinceLastLike = 0
                    autoLikeJob?.cancel()
                    autoLikeJob = serviceScope.launch {
                        delay(700L)
                        if (ScrollServiceState.runtime.value.isAutoScrollRunning) {
                            triggerAutoLike("Auto-Like setiap ${cfg.autoLikeEveryN} video")
                        }
                    }
                }
            }
            refreshOverlay()
        }
    }

    private fun triggerPreviousVideo(reason: String) {
        val now = System.currentTimeMillis()
        if (isScrollingNow && now - scrollingStartedAtMs < 1_500L) return
        isScrollingNow = true
        scrollingStartedAtMs = now
        lastOwnScrollMs = now
        currentVideoElapsedMs = 0L
        currentVideoWatchMs = 0L
        endReachedAtMs = 0L
        durationDetector.resetTracking()

        val cfg = currentConfig
        gestureEngine.performSwipeDown(
            durationMs = cfg.swipeDurationMs.toLong(),
            distancePercent = cfg.swipeDistancePercent,
            easing = cfg.easingProfile,
            naturalJitter = cfg.naturalJitterEnabled,
        ) { success ->
            isScrollingNow = false
            if (success) {
                ScrollServiceState.updateRuntime {
                    it.copy(lastGestureLabel = reason)
                }
                if (cfg.hapticFeedbackEnabled) vibrateShort()
            }
        }
    }

    private fun triggerAutoLike(reason: String) {
        gestureEngine.performDoubleTapLike { success ->
            if (success) {
                ScrollServiceState.updateRuntime {
                    it.copy(
                        lastGestureLabel = reason,
                        stats = it.stats.copy(likesSent = it.stats.likesSent + 1),
                    )
                }
            }
        }
    }

    private fun checkLowBatteryGuard(): Boolean {
        val threshold = currentConfig.stopBelowBatteryPercent
        if (threshold > 0 && !isCharging && batteryPercent in 1..threshold) {
            stopAutoScroll("Berhenti otomatis: baterai ${batteryPercent}%", clearIntent = true)
            return false
        }
        return true
    }

    private fun syncShakeSensorState() {
        val shouldListen = currentConfig.shakeToPauseEnabled &&
            ScrollServiceState.runtime.value.isAutoScrollRunning
        if (shouldListen) {
            shakeDetector.start()
        } else {
            shakeDetector.stop()
        }
    }

    private fun refreshOverlay() {
        overlayController.update(currentConfig, ScrollServiceState.runtime.value)
    }

    private fun vibrateShort() {
        val vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Vibrator::class.java)
        } ?: return

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            vibrator.vibrate(VibrationEffect.createOneShot(24L, VibrationEffect.DEFAULT_AMPLITUDE))
        } else {
            @Suppress("DEPRECATION")
            vibrator.vibrate(24L)
        }
    }
}
