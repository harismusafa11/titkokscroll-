package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AccessibilityNew
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SwipeVertical
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.AppProfilePreset
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import com.example.ui.components.CountdownProgressRing
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatDurationMs
import com.example.ui.components.formatSleepMinutes
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MintEco
import com.example.ui.theme.RosePulse

@Composable
fun HomeScreen(
    config: ScrollConfig,
    runtime: ServiceRuntimeState,
    activePreset: AppProfilePreset?,
    onToggleAutoScroll: () -> Unit,
    onOpenAccessibilitySettings: () -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
    onOpenBatteryOptimizationSettings: () -> Unit,
    onOpenTikTok: () -> Unit,
    onSelectPreset: (AppProfilePreset) -> Unit,
    onToggleTheme: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scrollState = rememberScrollState()

    Column(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(scrollState)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        // Header bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column {
                Text(
                    text = stringResource(R.string.app_name),
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                )
                Text(
                    text = "Gulir otomatis akurat & hemat baterai",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            IconButton(
                onClick = onToggleTheme,
                modifier = Modifier.testTag("theme_toggle_button"),
            ) {
                Icon(
                    imageVector = if (config.darkTheme) Icons.Rounded.LightMode else Icons.Rounded.DarkMode,
                    contentDescription = if (config.darkTheme) "Ganti ke tema terang" else "Ganti ke tema gelap OLED",
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Hero Control Card with OLED silk light artwork
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(28.dp),
            color = Color(0xFF0A0D14),
            border = BorderStroke(
                1.dp,
                if (runtime.isAutoScrollRunning) CyanPulse.copy(alpha = 0.55f)
                else MaterialTheme.colorScheme.outline.copy(alpha = 0.65f),
            ),
            tonalElevation = 4.dp,
        ) {
            Box(modifier = Modifier.fillMaxWidth()) {
                Image(
                    painter = painterResource(id = R.drawable.img_scroll_hero_1797767460492),
                    contentDescription = stringResource(R.string.cd_app_hero),
                    contentScale = ContentScale.Crop,
                    alpha = 0.48f,
                    modifier = Modifier.matchParentSize(),
                )
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(
                            Brush.verticalGradient(
                                listOf(
                                    Color(0xB8090B10),
                                    Color(0xE0090B10),
                                ),
                            ),
                        ),
                )

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(20.dp),
                ) {
                    val (statusText, statusColor) = when {
                        !runtime.isAccessibilityEnabled -> "Perlu Aksesibilitas" to AmberWarn
                        runtime.isAutoScrollRunning && runtime.pauseReason != null -> "Jeda Otomatis" to AmberWarn
                        runtime.isAutoScrollRunning -> "Aktif Berjalan" to MintEco
                        runtime.isServiceConnected -> "Siap Digunakan" to CyanPulse
                        else -> "Menunggu Layanan" to Color(0xFF94A3B8)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        StatusBadgePill(text = statusText, dotColor = statusColor)
                        Surface(
                            shape = CircleShape,
                            color = Color.White.copy(alpha = 0.1f),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(
                                    imageVector = if (runtime.isCharging) Icons.Rounded.BatteryChargingFull else Icons.Rounded.BatterySaver,
                                    contentDescription = "Status baterai",
                                    tint = MintEco,
                                    modifier = Modifier.size(14.dp),
                                )
                                Spacer(Modifier.width(4.dp))
                                Text(
                                    text = "${runtime.batteryPercent}%",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = Color.White,
                                )
                            }
                        }
                    }

                    Spacer(Modifier.height(18.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val totalMs = runtime.countdownTotalMs.coerceAtLeast(1_000L)
                        val progress = when {
                            !runtime.isAutoScrollRunning -> 0f
                            config.autoDetectDuration && runtime.detection.detectedDurationMs > 0L ->
                                runtime.detection.progressFraction.coerceIn(0f, 1f)
                            else -> 1f - (runtime.countdownRemainingMs.toFloat() / totalMs.toFloat())
                        }
                        val speed = runtime.detection.playbackSpeed
                        val hasCustomSpeed = kotlin.math.abs(speed - 1.0f) >= 0.08f

                        CountdownProgressRing(
                            progress = progress,
                            isActive = runtime.isAutoScrollRunning,
                            size = 86.dp,
                            strokeWidth = 7.dp,
                        ) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(
                                    text = if (runtime.isAutoScrollRunning) {
                                        val dispSec = if (runtime.countdownRemainingMs > 0L) {
                                            (runtime.countdownRemainingMs + 999L) / 1_000L
                                        } else {
                                            0L
                                        }
                                        "${dispSec}d"
                                    } else {
                                        "${config.fallbackIntervalSeconds}d"
                                    },
                                    style = MaterialTheme.typography.titleLarge,
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                )
                                Text(
                                    text = when {
                                        hasCustomSpeed -> "${String.format(java.util.Locale.US, "%.1f", speed)}x"
                                        config.autoDetectDuration -> "AUTO"
                                        else -> "TETAP"
                                    },
                                    style = MaterialTheme.typography.labelSmall,
                                    color = CyanPulse,
                                )
                            }
                        }

                        Spacer(Modifier.width(16.dp))

                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = runtime.statusMessage,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Kurva ${config.easingProfile.label} • ${config.swipeDurationMs} md\nMode ${config.batteryMode.label} (hemat ~${config.batteryMode.estimatedSavingPercent}%)",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFFCBD5E1),
                            )
                        }
                    }

                    Spacer(Modifier.height(20.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Button(
                            onClick = onToggleAutoScroll,
                            modifier = Modifier
                                .weight(1.25f)
                                .height(50.dp)
                                .testTag("hero_start_pause_button"),
                            shape = RoundedCornerShape(16.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (runtime.isAutoScrollRunning) RosePulse else CyanPulse,
                                contentColor = if (runtime.isAutoScrollRunning) Color.White else Color(0xFF041416),
                            ),
                        ) {
                            Icon(
                                imageVector = if (runtime.isAutoScrollRunning) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (runtime.isAutoScrollRunning) "Jeda" else "Mulai Scroll",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                            )
                        }

                        OutlinedButton(
                            onClick = onOpenTikTok,
                            modifier = Modifier
                                .weight(1f)
                                .height(50.dp)
                                .testTag("open_tiktok_button"),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.28f)),
                            colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = "TikTok",
                                style = MaterialTheme.typography.labelLarge,
                            )
                        }
                    }
                }
            }
        }

        // Accessibility permission guide banner (when not yet enabled)
        if (!runtime.isAccessibilityEnabled) {
            GlassSurfaceCard(
                borderColor = AmberWarn.copy(alpha = 0.55f),
                containerColor = MaterialTheme.colorScheme.surface,
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.WarningAmber,
                        contentDescription = null,
                        tint = AmberWarn,
                        modifier = Modifier.size(26.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Aktifkan Layanan Aksesibilitas",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Diperlukan untuk mendeteksi durasi video otomatis, mengirim gestur mulus, dan menampilkan kontrol melayang.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenAccessibilitySettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("enable_accessibility_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AmberWarn,
                        contentColor = Color(0xFF1F1604),
                    ),
                ) {
                    Icon(Icons.Rounded.AccessibilityNew, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Buka Pengaturan Aksesibilitas", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Exact MediaSession Duration Access Banner
        if (!runtime.isNotificationListenerEnabled) {
            GlassSurfaceCard(
                borderColor = MintEco.copy(alpha = 0.5f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Timer,
                        contentDescription = null,
                        tint = MintEco,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Deteksi Durasi Eksak (MediaSession)",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Aktifkan Akses Notifikasi agar aplikasi bisa membaca durasi asli video TikTok per milidetik. Tidak membaca isi pesan.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onOpenNotificationListenerSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("enable_media_session_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintEco,
                        contentColor = Color(0xFF041D14),
                    ),
                ) {
                    Text("Aktifkan Deteksi Eksak", style = MaterialTheme.typography.labelLarge)
                }
            }
        }

        // Prevent Android from silently killing TikScroll in the background
        if (!runtime.isIgnoringBatteryOptimizations) {
            GlassSurfaceCard(
                borderColor = CyanPulse.copy(alpha = 0.45f),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.BatterySaver,
                        contentDescription = null,
                        tint = CyanPulse,
                        modifier = Modifier.size(24.dp),
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Izinkan Berjalan Tanpa Dibatasi",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Cegah sistem mematikan TikScroll & Smart Panel saat Anda membuka TikTok lama.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
                Spacer(Modifier.height(10.dp))
                OutlinedButton(
                    onClick = onOpenBatteryOptimizationSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("allow_unrestricted_battery_button"),
                    shape = RoundedCornerShape(14.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.6f)),
                ) {
                    Text(
                        text = "Matikan Pembatasan Baterai",
                        color = MaterialTheme.colorScheme.primary,
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Quick Profile Presets
        Column {
            Text(
                text = "Profil Cepat",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AppProfilePreset.entries.forEach { preset ->
                    val selected = activePreset == preset
                    val presetIcon = when (preset) {
                        AppProfilePreset.SANTAI -> Icons.Rounded.AutoAwesome
                        AppProfilePreset.CEPAT -> Icons.Rounded.Speed
                        AppProfilePreset.HEMAT -> Icons.Rounded.BatterySaver
                        AppProfilePreset.MALAM_OLED -> Icons.Rounded.DarkMode
                    }
                    Surface(
                        modifier = Modifier
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(18.dp))
                            .clickable { onSelectPreset(preset) }
                            .testTag("preset_${preset.name.lowercase()}"),
                        shape = RoundedCornerShape(18.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.6f),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(
                                imageVector = presetIcon,
                                contentDescription = null,
                                tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(Modifier.width(10.dp))
                            Column {
                                Text(
                                    text = preset.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = preset.subtitle,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Live Detection Telemetry Card
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.Timer,
                title = "Telemetri Durasi Video",
                subtitle = "Sumber aktif: ${runtime.detection.source.label}",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                TelemetryBox(
                    label = "Durasi",
                    value = if (runtime.detection.detectedDurationMs > 0L) {
                        formatDurationMs(runtime.detection.detectedDurationMs)
                    } else {
                        "${config.fallbackIntervalSeconds} dtk"
                    },
                    modifier = Modifier.weight(1f),
                )
                TelemetryBox(
                    label = "Progres",
                    value = "${(runtime.detection.progressFraction * 100).toInt()}%",
                    modifier = Modifier.weight(1f),
                )
                TelemetryBox(
                    label = "Timer Tidur",
                    value = if (runtime.sleepTimerRemainingSeconds > 0L) {
                        formatSleepMinutes(runtime.sleepTimerRemainingSeconds)
                    } else if (config.autoStopTimerMinutes > 0) {
                        "${config.autoStopTimerMinutes} m"
                    } else {
                        "Mati"
                    },
                    modifier = Modifier.weight(1f),
                )
            }
        }

        // Session & Readiness Bento Grid
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatMiniCard(
                icon = Icons.Rounded.SwipeVertical,
                label = "Total Digulir",
                value = runtime.stats.totalScrolledAllTime.toString(),
                caption = "Sesi ini: ${runtime.stats.videosScrolled}",
                accent = CyanPulse,
                modifier = Modifier.weight(1f),
            )
            StatMiniCard(
                icon = Icons.Rounded.CheckCircle,
                label = "Deteksi Akurat",
                value = runtime.stats.autoDetectionsHit.toString(),
                caption = "Auto durasi berhasil",
                accent = MintEco,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatMiniCard(
                icon = Icons.Rounded.Favorite,
                label = "Auto-Like",
                value = runtime.stats.likesSent.toString(),
                caption = if (config.autoLikeEnabled) "Tiap ${config.autoLikeEveryN} video" else "Nonaktif",
                accent = RosePulse,
                modifier = Modifier.weight(1f),
            )
            StatMiniCard(
                icon = Icons.Rounded.BatterySaver,
                label = "Hemat Daya",
                value = "~${config.batteryMode.estimatedSavingPercent}%",
                caption = config.batteryMode.label,
                accent = MintEco,
                modifier = Modifier.weight(1f),
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun TelemetryBox(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(vertical = 12.dp, horizontal = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun StatMiniCard(
    icon: ImageVector,
    label: String,
    value: String,
    caption: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    GlassSurfaceCard(modifier = modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = accent,
                modifier = Modifier.size(18.dp),
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.displaySmall,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
