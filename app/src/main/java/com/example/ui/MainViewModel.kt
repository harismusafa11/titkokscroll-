package com.example.ui

import android.app.Application
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AppProfilePreset
import com.example.data.BatteryMode
import com.example.data.EasingProfile
import com.example.data.ScrollConfig
import com.example.data.ScrollPreferencesRepository
import com.example.data.ServiceRuntimeState
import com.example.data.TikTokPackages
import com.example.service.ScrollServiceState
import com.example.service.ServiceCommand
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

enum class AppTab {
    HOME,
    CONTROL,
    GESTURE,
    BATTERY,
}

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val repository = ScrollPreferencesRepository(application)

    val config: StateFlow<ScrollConfig> = ScrollServiceState.config

    val runtime: StateFlow<ServiceRuntimeState> = ScrollServiceState.runtime

    val totalScrolledAllTime: StateFlow<Int> = repository.totalScrolledAllTimeFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = 0,
    )

    private val _selectedTab = MutableStateFlow(AppTab.HOME)
    val selectedTab: StateFlow<AppTab> = _selectedTab.asStateFlow()

    private val _activePreset = MutableStateFlow<AppProfilePreset?>(AppProfilePreset.SANTAI)
    val activePreset: StateFlow<AppProfilePreset?> = _activePreset.asStateFlow()

    private val _uiNotice = MutableStateFlow<String?>(null)
    val uiNotice: StateFlow<String?> = _uiNotice.asStateFlow()

    private var hasLoadedInitialConfig = false
    private var pendingSaveCount = 0
    private var debouncedSaveJob: kotlinx.coroutines.Job? = null

    init {
        viewModelScope.launch {
            repository.configFlow.collect { cfg ->
                hasLoadedInitialConfig = true
                // Skip stale DataStore emissions while a newer local edit (e.g. slider drag) is being saved
                if (pendingSaveCount == 0) {
                    ScrollServiceState.updateConfig(cfg)
                }
            }
        }
        viewModelScope.launch {
            repository.totalScrolledAllTimeFlow.collect { total ->
                ScrollServiceState.updateRuntime {
                    it.copy(stats = it.stats.copy(totalScrolledAllTime = total))
                }
            }
        }
    }

    fun selectTab(tab: AppTab) {
        _selectedTab.value = tab
    }

    fun clearNotice() {
        _uiNotice.value = null
    }

    fun refreshAccessibilityStatus(context: Context) {
        val enabled = ScrollServiceState.isAccessibilityServiceEnabled(context)
        val notifEnabled = ScrollServiceState.isNotificationListenerEnabled(context)
        val ignoringBat = ScrollServiceState.isIgnoringBatteryOptimizations(context)
        ScrollServiceState.updateRuntime {
            it.copy(
                isAccessibilityEnabled = enabled,
                isNotificationListenerEnabled = notifEnabled,
                isIgnoringBatteryOptimizations = ignoringBat,
            )
        }
    }

    fun updateConfig(keepPreset: Boolean = false, transform: (ScrollConfig) -> ScrollConfig) {
        if (!keepPreset) {
            _activePreset.value = null
        }
        if (!hasLoadedInitialConfig) {
            pendingSaveCount++
            viewModelScope.launch {
                try {
                    val saved = repository.updateConfig(transform)
                    ScrollServiceState.updateConfig(saved)
                } finally {
                    pendingSaveCount = (pendingSaveCount - 1).coerceAtLeast(0)
                }
            }
            return
        }

        val updated = transform(ScrollServiceState.config.value)
        ScrollServiceState.updateConfig(updated)
        debouncedSaveJob?.cancel()
        pendingSaveCount++
        debouncedSaveJob = viewModelScope.launch {
            try {
                // Coalesce rapid slider drags into a single DataStore disk write
                kotlinx.coroutines.delay(140L)
                repository.saveConfig(ScrollServiceState.config.value)
            } finally {
                pendingSaveCount = (pendingSaveCount - 1).coerceAtLeast(0)
            }
        }
    }

    fun applyPreset(preset: AppProfilePreset) {
        _activePreset.value = preset
        debouncedSaveJob?.cancel()
        debouncedSaveJob = null
        pendingSaveCount++
        viewModelScope.launch {
            try {
                val saved = repository.updateConfig { current ->
                    when (preset) {
                        AppProfilePreset.SANTAI -> current.copy(
                            autoDetectDuration = true,
                            fallbackIntervalSeconds = 18,
                            easingProfile = EasingProfile.ULTRA_SMOOTH,
                            swipeDurationMs = 460,
                            swipeDistancePercent = 72,
                            batteryMode = BatteryMode.ECO,
                            oledDimmerEnabled = false,
                        )
                        AppProfilePreset.CEPAT -> current.copy(
                            autoDetectDuration = true,
                            fallbackIntervalSeconds = 10,
                            easingProfile = EasingProfile.SNAPPY,
                            swipeDurationMs = 240,
                            swipeDistancePercent = 76,
                            batteryMode = BatteryMode.NORMAL,
                            oledDimmerEnabled = false,
                        )
                        AppProfilePreset.HEMAT -> current.copy(
                            autoDetectDuration = true,
                            fallbackIntervalSeconds = 16,
                            easingProfile = EasingProfile.BALANCED,
                            swipeDurationMs = 360,
                            batteryMode = BatteryMode.ULTRA_ECO,
                            pauseOnScreenOff = true,
                            overlayAutoDimIdle = true,
                            stopBelowBatteryPercent = 20,
                        )
                        AppProfilePreset.MALAM_OLED -> current.copy(
                            autoDetectDuration = true,
                            fallbackIntervalSeconds = 20,
                            easingProfile = EasingProfile.ULTRA_SMOOTH,
                            swipeDurationMs = 500,
                            batteryMode = BatteryMode.ULTRA_ECO,
                            oledDimmerEnabled = true,
                            oledDimmerPercent = 38,
                            autoStopTimerMinutes = 45,
                            darkTheme = true,
                        )
                    }
                }
                ScrollServiceState.updateConfig(saved)
            } finally {
                pendingSaveCount = (pendingSaveCount - 1).coerceAtLeast(0)
            }
        }
        _uiNotice.value = "Profil \"${preset.label}\" diterapkan"
    }

    fun toggleAutoScroll(context: Context) {
        refreshAccessibilityStatus(context)
        if (!runtime.value.isAccessibilityEnabled) {
            _uiNotice.value = "Aktifkan layanan Aksesibilitas TikScroll terlebih dahulu"
            openAccessibilitySettings(context)
            return
        }
        if (!runtime.value.isServiceConnected) {
            _uiNotice.value = "Layanan sedang bersiap, coba lagi dalam sesaat"
            return
        }
        ScrollServiceState.sendCommand(ServiceCommand.ToggleRunning)
    }

    fun sendGestureCommand(context: Context, command: ServiceCommand) {
        refreshAccessibilityStatus(context)
        if (!runtime.value.isServiceConnected) {
            _uiNotice.value = "Aktifkan Aksesibilitas TikScroll untuk mengirim gestur nyata"
            return
        }
        ScrollServiceState.sendCommand(command)
    }

    fun openAccessibilitySettings(context: Context) {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openBatteryOptimizationSettings(context: Context) {
        val intent = Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openNotificationListenerSettings(context: Context) {
        val intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        runCatching { context.startActivity(intent) }
    }

    fun openTikTokApp(context: Context) {
        val launched = TikTokPackages.launchTikTok(context)
        if (!launched) {
            _uiNotice.value = "TikTok belum terinstal di perangkat ini"
        }
    }
}
