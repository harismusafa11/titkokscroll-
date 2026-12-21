package com.example.data

import android.content.Context
import android.content.Intent

enum class EasingProfile(
    val label: String,
    val description: String,
    val defaultSwipeMs: Long,
) {
    ULTRA_SMOOTH(
        label = "Sangat Mulus",
        description = "Kurva S-bezier lembut tanpa hentakan",
        defaultSwipeMs = 460L,
    ),
    BALANCED(
        label = "Seimbang",
        description = "Cepat namun tetap nyaman di mata",
        defaultSwipeMs = 340L,
    ),
    SNAPPY(
        label = "Cepat",
        description = "Transisi sigap untuk jelajah singkat",
        defaultSwipeMs = 220L,
    ),
}

enum class BatteryMode(
    val label: String,
    val description: String,
    val pollIntervalMs: Long,
    val maxNodesToScan: Int,
    val estimatedSavingPercent: Int,
) {
    NORMAL(
        label = "Akurat",
        description = "Pemindaian penuh tiap 600 md",
        pollIntervalMs = 600L,
        maxNodesToScan = 300,
        estimatedSavingPercent = 12,
    ),
    ECO(
        label = "Eco Seimbang",
        description = "Hemat daya, pindai tiap 1.1 dtk",
        pollIntervalMs = 1100L,
        maxNodesToScan = 200,
        estimatedSavingPercent = 34,
    ),
    ULTRA_ECO(
        label = "Ultra Hemat",
        description = "Polling minimal 2.0 dtk + redup overlay",
        pollIntervalMs = 2000L,
        maxNodesToScan = 120,
        estimatedSavingPercent = 58,
    ),
}

enum class AppProfilePreset(
    val label: String,
    val subtitle: String,
) {
    SANTAI("Santai", "Otomatis & mulus"),
    CEPAT("Cepat", "Swipe sigap 10 dtk"),
    HEMAT("Hemat", "Eco polling 34%"),
    MALAM_OLED("Malam OLED", "Redup layar + timer"),
}

enum class DetectionSource(val label: String) {
    NONE("Belum mendeteksi"),
    MEDIA_SESSION("MediaSession (Eksak)"),
    TIME_TEXT("Penanda Waktu"),
    ESTIMATED_PROGRESS("Estimasi SeekBar"),
    SEEKBAR_RANGE("Progress Bar Video"),
    LOOP_DETECT("Deteksi Loop Video"),
    SMART_FALLBACK("Interval Pintar"),
}

enum class TargetAppFilter(val label: String, val packages: Set<String>) {
    TIKTOK_ALL(
        label = "Semua TikTok",
        packages = setOf(
            "com.zhiliaoapp.musically",
            "com.ss.android.ugc.trill",
            "com.zhiliaoapp.musically.go",
        ),
    ),
    ANY_APP(
        label = "Semua Aplikasi",
        packages = emptySet(),
    ),
}

data class ScrollConfig(
    val autoDetectDuration: Boolean = true,
    val scrollOnLoopReset: Boolean = true,
    val fallbackIntervalSeconds: Int = 15,
    val waitForFullVideoEnd: Boolean = true,
    val endBufferMs: Int = 0,
    val maxVideoWaitSeconds: Int = 120,
    val skipLiveStreams: Boolean = false,
    val pauseOnCommentsOrInput: Boolean = true,
    val pauseOnVideoPaused: Boolean = false,
    val onlyInTikTok: Boolean = true,

    // Smooth Scroll Control
    val easingProfile: EasingProfile = EasingProfile.ULTRA_SMOOTH,
    val swipeDurationMs: Int = 440,
    val swipeDistancePercent: Int = 72,
    val naturalJitterEnabled: Boolean = true,
    val hapticFeedbackEnabled: Boolean = true,

    // Extra Gestures
    val shakeToPauseEnabled: Boolean = true,
    val shakeSensitivity: Float = 1.15f, // 0.6 gentle .. 1.8 firm
    val volumeKeyScrollEnabled: Boolean = true,
    val autoLikeEnabled: Boolean = false,
    val autoLikeEveryN: Int = 4,

    // Smart Panel Floating Overlay (Always-On collapsible edge handle)
    val showFloatingController: Boolean = true,
    val alwaysKeepOverlayVisible: Boolean = true,
    val overlayEdgeRight: Boolean = true,
    val overlayAutoCollapsePanel: Boolean = false,
    val overlayOpacityPercent: Int = 92,
    val overlayAutoDimIdle: Boolean = true,
    val overlayCompactMode: Boolean = false,

    // Battery Saver & Night Comfort
    val batteryMode: BatteryMode = BatteryMode.ECO,
    val autoStopTimerMinutes: Int = 0, // 0 = off (stay on continuously by default)
    val stopBelowBatteryPercent: Int = 10, // 0 = off
    val pauseOnScreenOff: Boolean = true,
    val autoResumeOnReconnect: Boolean = true,
    val oledDimmerEnabled: Boolean = false,
    val oledDimmerPercent: Int = 32,

    // Theme
    val darkTheme: Boolean = true,
)

data class VideoDetectionSnapshot(
    val detectedDurationMs: Long = 0L,
    val currentPositionMs: Long = 0L,
    val progressFraction: Float = 0f,
    val remainingMs: Long = 0L,
    val playbackSpeed: Float = 1.0f,
    val seekAdjusted: Boolean = false,
    val source: DetectionSource = DetectionSource.NONE,
    val isVideoPaused: Boolean = false,
    val isCommentOrInputOpen: Boolean = false,
    val isLiveStream: Boolean = false,
    val loopDetected: Boolean = false,
    val hasExactDuration: Boolean = false,
    val nodesScanned: Int = 0,
    val packageName: String = "",
)

data class SessionStats(
    val videosScrolled: Int = 0,
    val likesSent: Int = 0,
    val activeDurationSeconds: Long = 0L,
    val autoDetectionsHit: Int = 0,
    val totalScrolledAllTime: Int = 0,
)

data class ServiceRuntimeState(
    val isAccessibilityEnabled: Boolean = false,
    val isServiceConnected: Boolean = false,
    val isNotificationListenerEnabled: Boolean = false,
    val isMediaSessionActive: Boolean = false,
    val isAutoScrollRunning: Boolean = false,
    val isInTargetApp: Boolean = false,
    val isScreenOn: Boolean = true,
    val isSystemPowerSaveMode: Boolean = false,
    val isIgnoringBatteryOptimizations: Boolean = true,
    val isSmartPanelExpanded: Boolean = false,
    val batteryPercent: Int = 100,
    val isCharging: Boolean = false,
    val statusMessage: String = "Siap dimulai",
    val countdownRemainingMs: Long = 0L,
    val countdownTotalMs: Long = 15_000L,
    val sleepTimerRemainingSeconds: Long = 0L,
    val pauseReason: String? = null,
    val lastGestureLabel: String = "Belum ada gestur",
    val detection: VideoDetectionSnapshot = VideoDetectionSnapshot(),
    val stats: SessionStats = SessionStats(),
)

object TikTokPackages {
    val KNOWN = setOf(
        "com.zhiliaoapp.musically",
        "com.ss.android.ugc.trill",
        "com.zhiliaoapp.musically.go",
        "com.ss.android.ugc.aweme",
    )

    private val IGNORED_TRANSIENT_PREFIXES = listOf(
        "com.android.systemui",
        "android",
        "com.google.android.inputmethod",
        "com.samsung.android.honeyboard",
        "com.touchtype.swiftkey",
        "com.android.inputmethod",
        "com.google.android.gms",
        "com.miui.securitycenter",
    )

    fun isIgnoredSystemPackage(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return true
        if (packageName == "android") return true
        return IGNORED_TRANSIENT_PREFIXES.any { prefix ->
            packageName == prefix || packageName.startsWith("$prefix.")
        }
    }

    fun isTikTok(packageName: String?): Boolean {
        if (packageName.isNullOrBlank()) return false
        val lower = packageName.lowercase()
        if (lower.contains("tikscroll")) return false
        return lower in KNOWN ||
            lower.startsWith("com.zhiliaoapp.musically") ||
            lower.startsWith("com.ss.android.ugc.trill") ||
            lower.startsWith("com.ss.android.ugc.aweme") ||
            lower.startsWith("com.tiktok.")
    }

    fun launchTikTok(context: Context): Boolean {
        val pm = context.packageManager
        for (pkg in KNOWN) {
            val intent = pm.getLaunchIntentForPackage(pkg)
            if (intent != null) {
                intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                context.startActivity(intent)
                return true
            }
        }
        return false
    }
}
