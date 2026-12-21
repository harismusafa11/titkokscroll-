package com.example.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.tikScrollDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "tikscroll_preferences",
)

class ScrollPreferencesRepository(private val context: Context) {

    private object Keys {
        val AUTO_DETECT = booleanPreferencesKey("auto_detect_duration")
        val SCROLL_ON_LOOP = booleanPreferencesKey("scroll_on_loop_reset")
        val FALLBACK_SEC = intPreferencesKey("fallback_interval_sec")
        val WAIT_FOR_FULL_END = booleanPreferencesKey("wait_for_full_video_end")
        val END_BUFFER_MS = intPreferencesKey("end_buffer_ms")
        val MAX_WAIT_SEC = intPreferencesKey("max_video_wait_sec")
        val SKIP_LIVE = booleanPreferencesKey("skip_live_streams")
        val PAUSE_COMMENTS = booleanPreferencesKey("pause_comments_or_input")
        val PAUSE_VIDEO_PAUSED = booleanPreferencesKey("pause_on_video_paused")
        val ONLY_TIKTOK = booleanPreferencesKey("only_in_tiktok")

        val EASING_PROFILE = stringPreferencesKey("easing_profile")
        val SWIPE_DURATION_MS = intPreferencesKey("swipe_duration_ms")
        val SWIPE_DISTANCE_PCT = intPreferencesKey("swipe_distance_pct")
        val NATURAL_JITTER = booleanPreferencesKey("natural_jitter")
        val HAPTIC_FEEDBACK = booleanPreferencesKey("haptic_feedback")

        val SHAKE_TO_PAUSE = booleanPreferencesKey("shake_to_pause")
        val SHAKE_SENSITIVITY = floatPreferencesKey("shake_sensitivity")
        val VOLUME_KEY_SCROLL = booleanPreferencesKey("volume_key_scroll")
        val AUTO_LIKE = booleanPreferencesKey("auto_like_enabled")
        val AUTO_LIKE_EVERY_N = intPreferencesKey("auto_like_every_n")

        val SHOW_OVERLAY = booleanPreferencesKey("show_floating_controller")
        val ALWAYS_KEEP_OVERLAY = booleanPreferencesKey("always_keep_overlay_visible")
        val OVERLAY_EDGE_RIGHT = booleanPreferencesKey("overlay_edge_right")
        val OVERLAY_AUTO_COLLAPSE = booleanPreferencesKey("overlay_auto_collapse_panel")
        val OVERLAY_OPACITY = intPreferencesKey("overlay_opacity_pct")
        val OVERLAY_AUTO_DIM = booleanPreferencesKey("overlay_auto_dim_idle")
        val OVERLAY_COMPACT = booleanPreferencesKey("overlay_compact_mode")

        val BATTERY_MODE = stringPreferencesKey("battery_mode")
        val AUTO_STOP_MIN = intPreferencesKey("auto_stop_timer_min")
        val STOP_LOW_BAT = intPreferencesKey("stop_below_battery_pct")
        val PAUSE_SCREEN_OFF = booleanPreferencesKey("pause_on_screen_off")
        val AUTO_RESUME_RECONNECT = booleanPreferencesKey("auto_resume_on_reconnect")
        val OLED_DIMMER = booleanPreferencesKey("oled_dimmer_enabled")
        val OLED_DIMMER_PCT = intPreferencesKey("oled_dimmer_pct")

        val DARK_THEME = booleanPreferencesKey("dark_theme")
        val TOTAL_SCROLLED_ALL_TIME = intPreferencesKey("total_scrolled_all_time")
        val LAST_RUNNING_INTENT = booleanPreferencesKey("last_running_intent")
    }

    val configFlow: Flow<ScrollConfig> = context.tikScrollDataStore.data.map { prefs ->
        val easing = prefs[Keys.EASING_PROFILE]
            ?.let { name -> EasingProfile.entries.firstOrNull { it.name == name } }
            ?: EasingProfile.ULTRA_SMOOTH
        val battery = prefs[Keys.BATTERY_MODE]
            ?.let { name -> BatteryMode.entries.firstOrNull { it.name == name } }
            ?: BatteryMode.ECO

        ScrollConfig(
            autoDetectDuration = prefs[Keys.AUTO_DETECT] ?: true,
            scrollOnLoopReset = prefs[Keys.SCROLL_ON_LOOP] ?: true,
            fallbackIntervalSeconds = prefs[Keys.FALLBACK_SEC] ?: 15,
            waitForFullVideoEnd = prefs[Keys.WAIT_FOR_FULL_END] ?: true,
            endBufferMs = prefs[Keys.END_BUFFER_MS] ?: 0,
            maxVideoWaitSeconds = prefs[Keys.MAX_WAIT_SEC] ?: 120,
            skipLiveStreams = prefs[Keys.SKIP_LIVE] ?: false,
            pauseOnCommentsOrInput = prefs[Keys.PAUSE_COMMENTS] ?: true,
            pauseOnVideoPaused = prefs[Keys.PAUSE_VIDEO_PAUSED] ?: false,
            onlyInTikTok = prefs[Keys.ONLY_TIKTOK] ?: true,
            easingProfile = easing,
            swipeDurationMs = prefs[Keys.SWIPE_DURATION_MS] ?: 440,
            swipeDistancePercent = prefs[Keys.SWIPE_DISTANCE_PCT] ?: 72,
            naturalJitterEnabled = prefs[Keys.NATURAL_JITTER] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            shakeToPauseEnabled = prefs[Keys.SHAKE_TO_PAUSE] ?: true,
            shakeSensitivity = prefs[Keys.SHAKE_SENSITIVITY] ?: 1.15f,
            volumeKeyScrollEnabled = prefs[Keys.VOLUME_KEY_SCROLL] ?: true,
            autoLikeEnabled = prefs[Keys.AUTO_LIKE] ?: false,
            autoLikeEveryN = prefs[Keys.AUTO_LIKE_EVERY_N] ?: 4,
            showFloatingController = prefs[Keys.SHOW_OVERLAY] ?: true,
            alwaysKeepOverlayVisible = prefs[Keys.ALWAYS_KEEP_OVERLAY] ?: true,
            overlayEdgeRight = prefs[Keys.OVERLAY_EDGE_RIGHT] ?: true,
            overlayAutoCollapsePanel = prefs[Keys.OVERLAY_AUTO_COLLAPSE] ?: false,
            overlayOpacityPercent = prefs[Keys.OVERLAY_OPACITY] ?: 92,
            overlayAutoDimIdle = prefs[Keys.OVERLAY_AUTO_DIM] ?: true,
            overlayCompactMode = prefs[Keys.OVERLAY_COMPACT] ?: false,
            batteryMode = battery,
            autoStopTimerMinutes = prefs[Keys.AUTO_STOP_MIN] ?: 0,
            stopBelowBatteryPercent = prefs[Keys.STOP_LOW_BAT] ?: 10,
            pauseOnScreenOff = prefs[Keys.PAUSE_SCREEN_OFF] ?: true,
            autoResumeOnReconnect = prefs[Keys.AUTO_RESUME_RECONNECT] ?: true,
            oledDimmerEnabled = prefs[Keys.OLED_DIMMER] ?: false,
            oledDimmerPercent = prefs[Keys.OLED_DIMMER_PCT] ?: 32,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
        )
    }

    val totalScrolledAllTimeFlow: Flow<Int> = context.tikScrollDataStore.data.map { prefs ->
        prefs[Keys.TOTAL_SCROLLED_ALL_TIME] ?: 0
    }

    val lastRunningIntentFlow: Flow<Boolean> = context.tikScrollDataStore.data.map { prefs ->
        prefs[Keys.LAST_RUNNING_INTENT] ?: false
    }

    suspend fun saveConfig(config: ScrollConfig) {
        context.tikScrollDataStore.edit { prefs ->
            writeConfig(prefs, config)
        }
    }

    suspend fun updateConfig(transform: (ScrollConfig) -> ScrollConfig): ScrollConfig {
        var result = ScrollConfig()
        context.tikScrollDataStore.edit { prefs ->
            val current = readConfig(prefs)
            result = transform(current)
            writeConfig(prefs, result)
        }
        return result
    }

    private fun readConfig(prefs: Preferences): ScrollConfig {
        val easing = prefs[Keys.EASING_PROFILE]
            ?.let { name -> EasingProfile.entries.firstOrNull { it.name == name } }
            ?: EasingProfile.ULTRA_SMOOTH
        val battery = prefs[Keys.BATTERY_MODE]
            ?.let { name -> BatteryMode.entries.firstOrNull { it.name == name } }
            ?: BatteryMode.ECO

        return ScrollConfig(
            autoDetectDuration = prefs[Keys.AUTO_DETECT] ?: true,
            scrollOnLoopReset = prefs[Keys.SCROLL_ON_LOOP] ?: true,
            fallbackIntervalSeconds = prefs[Keys.FALLBACK_SEC] ?: 15,
            waitForFullVideoEnd = prefs[Keys.WAIT_FOR_FULL_END] ?: true,
            endBufferMs = prefs[Keys.END_BUFFER_MS] ?: 0,
            maxVideoWaitSeconds = prefs[Keys.MAX_WAIT_SEC] ?: 120,
            skipLiveStreams = prefs[Keys.SKIP_LIVE] ?: false,
            pauseOnCommentsOrInput = prefs[Keys.PAUSE_COMMENTS] ?: true,
            pauseOnVideoPaused = prefs[Keys.PAUSE_VIDEO_PAUSED] ?: false,
            onlyInTikTok = prefs[Keys.ONLY_TIKTOK] ?: true,
            easingProfile = easing,
            swipeDurationMs = prefs[Keys.SWIPE_DURATION_MS] ?: 440,
            swipeDistancePercent = prefs[Keys.SWIPE_DISTANCE_PCT] ?: 72,
            naturalJitterEnabled = prefs[Keys.NATURAL_JITTER] ?: true,
            hapticFeedbackEnabled = prefs[Keys.HAPTIC_FEEDBACK] ?: true,
            shakeToPauseEnabled = prefs[Keys.SHAKE_TO_PAUSE] ?: true,
            shakeSensitivity = prefs[Keys.SHAKE_SENSITIVITY] ?: 1.15f,
            volumeKeyScrollEnabled = prefs[Keys.VOLUME_KEY_SCROLL] ?: true,
            autoLikeEnabled = prefs[Keys.AUTO_LIKE] ?: false,
            autoLikeEveryN = prefs[Keys.AUTO_LIKE_EVERY_N] ?: 4,
            showFloatingController = prefs[Keys.SHOW_OVERLAY] ?: true,
            alwaysKeepOverlayVisible = prefs[Keys.ALWAYS_KEEP_OVERLAY] ?: true,
            overlayEdgeRight = prefs[Keys.OVERLAY_EDGE_RIGHT] ?: true,
            overlayAutoCollapsePanel = prefs[Keys.OVERLAY_AUTO_COLLAPSE] ?: false,
            overlayOpacityPercent = prefs[Keys.OVERLAY_OPACITY] ?: 92,
            overlayAutoDimIdle = prefs[Keys.OVERLAY_AUTO_DIM] ?: true,
            overlayCompactMode = prefs[Keys.OVERLAY_COMPACT] ?: false,
            batteryMode = battery,
            autoStopTimerMinutes = prefs[Keys.AUTO_STOP_MIN] ?: 0,
            stopBelowBatteryPercent = prefs[Keys.STOP_LOW_BAT] ?: 10,
            pauseOnScreenOff = prefs[Keys.PAUSE_SCREEN_OFF] ?: true,
            autoResumeOnReconnect = prefs[Keys.AUTO_RESUME_RECONNECT] ?: true,
            oledDimmerEnabled = prefs[Keys.OLED_DIMMER] ?: false,
            oledDimmerPercent = prefs[Keys.OLED_DIMMER_PCT] ?: 32,
            darkTheme = prefs[Keys.DARK_THEME] ?: true,
        )
    }

    private fun writeConfig(prefs: androidx.datastore.preferences.core.MutablePreferences, config: ScrollConfig) {
        prefs[Keys.AUTO_DETECT] = config.autoDetectDuration
        prefs[Keys.SCROLL_ON_LOOP] = config.scrollOnLoopReset
        prefs[Keys.FALLBACK_SEC] = config.fallbackIntervalSeconds
        prefs[Keys.WAIT_FOR_FULL_END] = config.waitForFullVideoEnd
        prefs[Keys.END_BUFFER_MS] = config.endBufferMs
        prefs[Keys.MAX_WAIT_SEC] = config.maxVideoWaitSeconds
        prefs[Keys.SKIP_LIVE] = config.skipLiveStreams
        prefs[Keys.PAUSE_COMMENTS] = config.pauseOnCommentsOrInput
        prefs[Keys.PAUSE_VIDEO_PAUSED] = config.pauseOnVideoPaused
        prefs[Keys.ONLY_TIKTOK] = config.onlyInTikTok

        prefs[Keys.EASING_PROFILE] = config.easingProfile.name
        prefs[Keys.SWIPE_DURATION_MS] = config.swipeDurationMs
        prefs[Keys.SWIPE_DISTANCE_PCT] = config.swipeDistancePercent
        prefs[Keys.NATURAL_JITTER] = config.naturalJitterEnabled
        prefs[Keys.HAPTIC_FEEDBACK] = config.hapticFeedbackEnabled

        prefs[Keys.SHAKE_TO_PAUSE] = config.shakeToPauseEnabled
        prefs[Keys.SHAKE_SENSITIVITY] = config.shakeSensitivity
        prefs[Keys.VOLUME_KEY_SCROLL] = config.volumeKeyScrollEnabled
        prefs[Keys.AUTO_LIKE] = config.autoLikeEnabled
        prefs[Keys.AUTO_LIKE_EVERY_N] = config.autoLikeEveryN

        prefs[Keys.SHOW_OVERLAY] = config.showFloatingController
        prefs[Keys.ALWAYS_KEEP_OVERLAY] = config.alwaysKeepOverlayVisible
        prefs[Keys.OVERLAY_EDGE_RIGHT] = config.overlayEdgeRight
        prefs[Keys.OVERLAY_AUTO_COLLAPSE] = config.overlayAutoCollapsePanel
        prefs[Keys.OVERLAY_OPACITY] = config.overlayOpacityPercent
        prefs[Keys.OVERLAY_AUTO_DIM] = config.overlayAutoDimIdle
        prefs[Keys.OVERLAY_COMPACT] = config.overlayCompactMode

        prefs[Keys.BATTERY_MODE] = config.batteryMode.name
        prefs[Keys.AUTO_STOP_MIN] = config.autoStopTimerMinutes
        prefs[Keys.STOP_LOW_BAT] = config.stopBelowBatteryPercent
        prefs[Keys.PAUSE_SCREEN_OFF] = config.pauseOnScreenOff
        prefs[Keys.AUTO_RESUME_RECONNECT] = config.autoResumeOnReconnect
        prefs[Keys.OLED_DIMMER] = config.oledDimmerEnabled
        prefs[Keys.OLED_DIMMER_PCT] = config.oledDimmerPercent

        prefs[Keys.DARK_THEME] = config.darkTheme
    }

    suspend fun setLastRunningIntent(running: Boolean) {
        context.tikScrollDataStore.edit { prefs ->
            prefs[Keys.LAST_RUNNING_INTENT] = running
        }
    }

    suspend fun incrementTotalScrolled(delta: Int = 1) {
        context.tikScrollDataStore.edit { prefs ->
            val current = prefs[Keys.TOTAL_SCROLLED_ALL_TIME] ?: 0
            prefs[Keys.TOTAL_SCROLLED_ALL_TIME] = current + delta
        }
    }
}
