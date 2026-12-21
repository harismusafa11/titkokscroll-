package com.example.service

import android.content.Context
import android.os.PowerManager
import android.provider.Settings
import android.text.TextUtils
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface ServiceCommand {
    data object ToggleRunning : ServiceCommand
    data object Start : ServiceCommand
    data object Pause : ServiceCommand
    data object ScrollNext : ServiceCommand
    data object ScrollPrevious : ServiceCommand
    data object TriggerLike : ServiceCommand
    data object RefreshOverlay : ServiceCommand
    data object ExpandPanel : ServiceCommand
    data object HidePanelToHandle : ServiceCommand
    data object TogglePanelExpanded : ServiceCommand
}

data class MediaSessionReading(
    val packageName: String,
    val durationMs: Long,
    val positionMs: Long,
    val playbackSpeed: Float,
    val isPlaying: Boolean,
    val isExplicitlyPaused: Boolean = false,
    val capturedAtElapsedMs: Long,
    val title: String = "",
)

object ScrollServiceState {
    private val _config = MutableStateFlow(ScrollConfig())
    val config: StateFlow<ScrollConfig> = _config.asStateFlow()

    private val _runtime = MutableStateFlow(ServiceRuntimeState())
    val runtime: StateFlow<ServiceRuntimeState> = _runtime.asStateFlow()

    private val _commands = MutableSharedFlow<ServiceCommand>(extraBufferCapacity = 24)
    val commands: SharedFlow<ServiceCommand> = _commands.asSharedFlow()

    fun updateConfig(newConfig: ScrollConfig) {
        if (_config.value == newConfig) return
        _config.value = newConfig
    }

    fun updateRuntime(transform: (ServiceRuntimeState) -> ServiceRuntimeState) {
        _runtime.update(transform)
    }

    fun sendCommand(command: ServiceCommand) {
        _commands.tryEmit(command)
    }

    fun isAccessibilityServiceEnabled(context: Context): Boolean {
        val enabledServices = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
        ) ?: return false
        val expected = "${context.packageName}/${AutoScrollAccessibilityService::class.java.name}"
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabledServices)
        while (splitter.hasNext()) {
            val component = splitter.next()
            if (component.equals(expected, ignoreCase = true) ||
                component.endsWith("/.service.AutoScrollAccessibilityService", ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    fun isNotificationListenerEnabled(context: Context): Boolean {
        val flat = Settings.Secure.getString(
            context.contentResolver,
            "enabled_notification_listeners",
        ) ?: return false
        val expected = "${context.packageName}/${MediaDurationListenerService::class.java.name}"
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(flat)
        while (splitter.hasNext()) {
            val component = splitter.next()
            if (component.equals(expected, ignoreCase = true) ||
                component.endsWith("/.service.MediaDurationListenerService", ignoreCase = true)
            ) {
                return true
            }
        }
        return false
    }

    fun isIgnoringBatteryOptimizations(context: Context): Boolean {
        val pm = context.getSystemService(PowerManager::class.java) ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }
}
