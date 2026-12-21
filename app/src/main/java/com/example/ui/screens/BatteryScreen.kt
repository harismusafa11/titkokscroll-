package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.BatteryAlert
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.BrightnessLow
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.EnergySavingsLeaf
import androidx.compose.material.icons.rounded.ScreenLockPortrait
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.BatteryMode
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSliderRow
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatSleepMinutes
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MintEco
import kotlin.math.roundToInt

private val sleepTimerOptions = listOf(0, 15, 30, 45, 60, 90)

@Composable
fun BatteryScreen(
    config: ScrollConfig,
    runtime: ServiceRuntimeState,
    onUpdateConfig: ((ScrollConfig) -> ScrollConfig) -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column {
            Text(
                text = "Hemat Baterai",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Pemindaian adaptif, timer tidur & peredup OLED malam",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Device Battery Live Summary
        GlassSurfaceCard(
            borderColor = MintEco.copy(alpha = 0.4f),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (runtime.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatterySaver,
                        contentDescription = null,
                        tint = MintEco,
                        modifier = Modifier.size(32.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column {
                        Text(
                            text = "${runtime.batteryPercent}%",
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = buildString {
                                append(if (runtime.isCharging) "Sedang mengisi daya" else "Mode baterai")
                                if (runtime.isSystemPowerSaveMode) append(" • Penghemat Sistem Aktif")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                StatusBadgePill(
                    text = "Hemat ~${config.batteryMode.estimatedSavingPercent}%",
                    dotColor = MintEco,
                )
            }
        }

        // Adaptive Polling Modes
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.EnergySavingsLeaf,
                title = "Mode Pemindaian Adaptif",
                subtitle = "Mengurangi pemrosesan CPU & penelusuran layar",
                tint = MintEco,
            )
            Spacer(Modifier.height(14.dp))

            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                BatteryMode.entries.forEach { mode ->
                    val selected = config.batteryMode == mode
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onUpdateConfig { it.copy(batteryMode = mode) } }
                            .testTag("battery_mode_${mode.name.lowercase()}"),
                        shape = RoundedCornerShape(16.dp),
                        color = if (selected) {
                            MintEco.copy(alpha = 0.14f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MintEco else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = mode.label,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = if (selected) MintEco else MaterialTheme.colorScheme.onSurface,
                                        fontWeight = FontWeight.Bold,
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(
                                        text = "• Maks ${mode.maxNodesToScan} node",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = mode.description,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            if (selected) {
                                Icon(
                                    imageVector = Icons.Rounded.CheckCircle,
                                    contentDescription = "Mode terpilih",
                                    tint = MintEco,
                                    modifier = Modifier.size(22.dp),
                                )
                            } else {
                                Text(
                                    text = "~${mode.estimatedSavingPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Auto-Stop Sleep Timer & Low Battery Safety
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.Bedtime,
                title = "Timer Tidur & Pengaman Daya",
                subtitle = if (runtime.sleepTimerRemainingSeconds > 0L) {
                    "Sisa timer aktif: ${formatSleepMinutes(runtime.sleepTimerRemainingSeconds)}"
                } else {
                    "Berhenti otomatis agar baterai aman saat ketiduran"
                },
                tint = AmberWarn,
            )
            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                sleepTimerOptions.forEach { minutes ->
                    val selected = config.autoStopTimerMinutes == minutes
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onUpdateConfig { it.copy(autoStopTimerMinutes = minutes) } }
                            .testTag("sleep_timer_$minutes"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            AmberWarn.copy(alpha = 0.18f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) AmberWarn else MaterialTheme.colorScheme.outline.copy(alpha = 0.45f),
                        ),
                    ) {
                        Text(
                            text = if (minutes == 0) "Mati" else "${minutes} m",
                            style = MaterialTheme.typography.labelLarge,
                            color = if (selected) AmberWarn else MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                        )
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            SettingSliderRow(
                title = "Berhenti Saat Baterai Rendah",
                subtitle = if (config.stopBelowBatteryPercent == 0) "Nonaktif" else "Otomatis berhenti di bawah ambang ini",
                valueLabel = if (config.stopBelowBatteryPercent == 0) "Mati" else "${config.stopBelowBatteryPercent}%",
                value = config.stopBelowBatteryPercent.toFloat(),
                valueRange = 0f..35f,
                steps = 6,
                onValueChange = { v -> onUpdateConfig { it.copy(stopBelowBatteryPercent = (v / 5f).roundToInt() * 5) } },
                testTag = "slider_low_battery_stop",
            )

            SettingToggleRow(
                leadingIcon = Icons.Rounded.ScreenLockPortrait,
                title = "Jeda Otomatis Saat Layar Mati",
                description = "Hentikan pemindaian sementara saat layar terkunci (lanjut lagi saat layar menyala)",
                checked = config.pauseOnScreenOff,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(pauseOnScreenOff = checked) } },
                testTag = "toggle_pause_screen_off",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.CheckCircle,
                title = "Lanjut Otomatis Setelah Terputus",
                description = "Tetap nyala otomatis jika sistem sempat menyegarkan layanan aksesibilitas",
                checked = config.autoResumeOnReconnect,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(autoResumeOnReconnect = checked) } },
                testTag = "toggle_auto_resume_reconnect",
            )
        }

        // OLED Night Dimmer Card
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.BrightnessLow,
                title = "Peredup Layar Malam OLED",
                subtitle = "Mengurangi silau & konsumsi piksel layar AMOLED saat menonton malam",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(10.dp))

            SettingToggleRow(
                leadingIcon = Icons.Rounded.BatteryAlert,
                title = "Aktifkan Lapisan Redup OLED",
                description = "Filter hitam transparan lembut tanpa menghalangi sentuhan",
                checked = config.oledDimmerEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(oledDimmerEnabled = checked) } },
                testTag = "toggle_oled_dimmer",
            )

            SettingSliderRow(
                title = "Intensitas Redup",
                subtitle = "Hemat mata & baterai tanpa menyilaukan",
                valueLabel = "${config.oledDimmerPercent}%",
                value = config.oledDimmerPercent.toFloat(),
                valueRange = 10f..65f,
                enabled = config.oledDimmerEnabled,
                onValueChange = { v -> onUpdateConfig { it.copy(oledDimmerPercent = v.roundToInt()) } },
                testTag = "slider_oled_dimmer",
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}
