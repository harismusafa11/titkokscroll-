package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoMode
import androidx.compose.material.icons.rounded.ChatBubbleOutline
import androidx.compose.material.icons.rounded.FilterAlt
import androidx.compose.material.icons.rounded.GraphicEq
import androidx.compose.material.icons.rounded.LiveTv
import androidx.compose.material.icons.rounded.PauseCircleOutline
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Vibration
import androidx.compose.material.icons.rounded.Waves
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.EasingProfile
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import com.example.ui.components.EasingCurvePreviewCanvas
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSliderRow
import com.example.ui.components.SettingToggleRow
import com.example.ui.components.StatusBadgePill
import com.example.ui.components.formatDurationMs
import com.example.ui.theme.AmberWarn
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MintEco
import com.example.ui.theme.RosePulse
import kotlin.math.roundToInt

@Composable
fun ControlScreen(
    config: ScrollConfig,
    runtime: ServiceRuntimeState,
    onUpdateConfig: ((ScrollConfig) -> ScrollConfig) -> Unit,
    onOpenNotificationListenerSettings: () -> Unit,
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
                text = "Kontrol & Durasi",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Atur deteksi durasi video eksak & kehalusan gulir",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Live Duration Detection Diagnostic Card
        GlassSurfaceCard(
            borderColor = if (runtime.isMediaSessionActive) {
                MintEco.copy(alpha = 0.55f)
            } else {
                MaterialTheme.colorScheme.outline.copy(alpha = 0.65f)
            },
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SectionHeader(
                    icon = Icons.Rounded.GraphicEq,
                    title = "Monitor Deteksi Langsung",
                    subtitle = "Sumber: ${runtime.detection.source.label}",
                    tint = if (runtime.isMediaSessionActive) MintEco else CyanPulse,
                    modifier = Modifier.weight(1f),
                )
                StatusBadgePill(
                    text = if (runtime.isNotificationListenerEnabled) {
                        if (runtime.isMediaSessionActive) "Eksak Aktif" else "Siap"
                    } else {
                        "Izin Belum"
                    },
                    dotColor = when {
                        runtime.isMediaSessionActive -> MintEco
                        runtime.isNotificationListenerEnabled -> CyanPulse
                        else -> AmberWarn
                    },
                )
            }

            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                DiagTile(
                    label = "Posisi",
                    value = formatDurationMs(runtime.detection.currentPositionMs),
                    modifier = Modifier.weight(1f),
                )
                DiagTile(
                    label = "Durasi",
                    value = if (runtime.detection.detectedDurationMs > 0L) {
                        formatDurationMs(runtime.detection.detectedDurationMs)
                    } else {
                        "--:--"
                    },
                    modifier = Modifier.weight(1f),
                )
                DiagTile(
                    label = "Kecepatan",
                    value = "${String.format(java.util.Locale.US, "%.1f", runtime.detection.playbackSpeed)}x",
                    modifier = Modifier.weight(0.9f),
                )
                DiagTile(
                    label = "Node",
                    value = runtime.detection.nodesScanned.toString(),
                    modifier = Modifier.weight(0.8f),
                )
            }

            if (!runtime.isNotificationListenerEnabled) {
                Spacer(Modifier.height(12.dp))
                Button(
                    onClick = onOpenNotificationListenerSettings,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .testTag("control_enable_media_session_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MintEco,
                        contentColor = Color(0xFF041D14),
                    ),
                ) {
                    Text(
                        text = "Aktifkan Akses Notifikasi (MediaSession Eksak)",
                        style = MaterialTheme.typography.labelLarge,
                    )
                }
            }
        }

        // Auto Duration Detection Card
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.AutoMode,
                title = "Deteksi Durasi Otomatis",
                subtitle = "Gabungan MediaSession + SeekBar + Teks Waktu + Loop",
                tint = RosePulse,
            )
            Spacer(Modifier.height(10.dp))

            SettingToggleRow(
                title = "Aktifkan Deteksi Durasi",
                description = "Gulir otomatis tepat saat video selesai diputar",
                checked = config.autoDetectDuration,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(autoDetectDuration = checked) } },
                testTag = "toggle_auto_detect",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.Repeat,
                title = "Gulir Saat Video Mengulang (Loop)",
                description = "Otomatis geser ke bawah jika posisi video kembali ke 0:00",
                checked = config.scrollOnLoopReset,
                enabled = config.autoDetectDuration,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(scrollOnLoopReset = checked) } },
                testTag = "toggle_scroll_on_loop",
            )

            SettingSliderRow(
                title = "Interval Pintar Cadangan",
                subtitle = "Dipakai hanya bila video/foto tidak memberi info durasi",
                valueLabel = "${config.fallbackIntervalSeconds} dtk",
                value = config.fallbackIntervalSeconds.toFloat(),
                valueRange = 5f..60f,
                onValueChange = { v -> onUpdateConfig { it.copy(fallbackIntervalSeconds = v.roundToInt()) } },
                testTag = "slider_fallback_interval",
            )

            SettingToggleRow(
                title = "Tunggu Video Benar-Benar Habis",
                description = "Anti terpotong — tunggu 100% selesai dan jeda sejenak sebelum gulir",
                checked = config.waitForFullVideoEnd,
                enabled = config.autoDetectDuration,
                onCheckedChange = { checked ->
                    onUpdateConfig {
                        it.copy(
                            waitForFullVideoEnd = checked,
                            endBufferMs = if (checked) 0 else it.endBufferMs,
                        )
                    }
                },
                testTag = "toggle_wait_full_end",
            )

            SettingSliderRow(
                title = "Jeda Sebelum Akhir Video",
                subtitle = if (config.waitForFullVideoEnd) {
                    "Nonaktif karena mode Tunggu Habis aktif"
                } else {
                    "Gulir lebih awal agar tidak sempat mengulang video"
                },
                valueLabel = if (config.waitForFullVideoEnd) "0 md" else "${config.endBufferMs} md",
                value = if (config.waitForFullVideoEnd) 0f else config.endBufferMs.toFloat(),
                valueRange = 0f..1500f,
                enabled = config.autoDetectDuration && !config.waitForFullVideoEnd,
                onValueChange = { v -> onUpdateConfig { it.copy(endBufferMs = (v / 50f).roundToInt() * 50) } },
                testTag = "slider_end_buffer",
            )

            SettingSliderRow(
                title = "Batas Tunggu Maksimal",
                subtitle = "Paksa lanjut bila video berdurasi sangat panjang",
                valueLabel = "${config.maxVideoWaitSeconds} dtk",
                value = config.maxVideoWaitSeconds.toFloat(),
                valueRange = 20f..240f,
                onValueChange = { v -> onUpdateConfig { it.copy(maxVideoWaitSeconds = (v / 5f).roundToInt() * 5) } },
                testTag = "slider_max_wait",
            )
        }

        // Smooth Speed & Easing Card
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.Speed,
                title = "Kontrol Kecepatan Mulus",
                subtitle = "Profil kurva bezier menentukan rasa geser di layar",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(14.dp))

            EasingCurvePreviewCanvas(
                easing = config.easingProfile,
                swipeDurationMs = config.swipeDurationMs,
            )

            Spacer(Modifier.height(14.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                EasingProfile.entries.forEach { profile ->
                    val selected = config.easingProfile == profile
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .clip(RoundedCornerShape(14.dp))
                            .clickable {
                                onUpdateConfig {
                                    it.copy(
                                        easingProfile = profile,
                                        swipeDurationMs = profile.defaultSwipeMs.toInt(),
                                    )
                                }
                            }
                            .testTag("easing_${profile.name.lowercase()}"),
                        shape = RoundedCornerShape(14.dp),
                        color = if (selected) {
                            MaterialTheme.colorScheme.primary.copy(alpha = 0.16f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLowest
                        },
                        border = BorderStroke(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outline.copy(alpha = 0.5f),
                        ),
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 12.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(
                                text = profile.label,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${profile.defaultSwipeMs} md",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            Spacer(Modifier.height(12.dp))

            SettingSliderRow(
                title = "Durasi Transisi Geser",
                subtitle = "Makin tinggi = gerakan makin lambat & lembut",
                valueLabel = "${config.swipeDurationMs} md",
                value = config.swipeDurationMs.toFloat(),
                valueRange = 180f..750f,
                onValueChange = { v -> onUpdateConfig { it.copy(swipeDurationMs = (v / 10f).roundToInt() * 10) } },
                testTag = "slider_swipe_duration",
            )

            SettingSliderRow(
                title = "Jarak Sapuan Layar",
                subtitle = "Persentase tinggi layar untuk berpindah video",
                valueLabel = "${config.swipeDistancePercent}%",
                value = config.swipeDistancePercent.toFloat(),
                valueRange = 50f..84f,
                onValueChange = { v -> onUpdateConfig { it.copy(swipeDistancePercent = v.roundToInt()) } },
                testTag = "slider_swipe_distance",
            )

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant, modifier = Modifier.padding(vertical = 6.dp))

            SettingToggleRow(
                leadingIcon = Icons.Rounded.Waves,
                title = "Variasi Gerakan Alami",
                description = "Sedikit variasi posisi X agar sapuan terasa natural",
                checked = config.naturalJitterEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(naturalJitterEnabled = checked) } },
                testTag = "toggle_natural_jitter",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.Vibration,
                title = "Umpan Balik Haptik",
                description = "Getaran halus saat gestur otomatis atau manual berjalan",
                checked = config.hapticFeedbackEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(hapticFeedbackEnabled = checked) } },
                testTag = "toggle_haptic",
            )
        }

        // Smart Context Guards Card
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.FilterAlt,
                title = "Pengaman Konteks Cerdas",
                subtitle = "Hindari auto scroll saat Anda sedang berinteraksi",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(10.dp))

            SettingToggleRow(
                leadingIcon = Icons.Rounded.ChatBubbleOutline,
                title = "Jeda Saat Komentar Terbuka",
                description = "Otomatis berhenti sementara ketika membaca/mengetik komentar",
                checked = config.pauseOnCommentsOrInput,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(pauseOnCommentsOrInput = checked) } },
                testTag = "toggle_pause_comments",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.PauseCircleOutline,
                title = "Jeda Saat Video Dijeda",
                description = "Jangan gulir saat Anda menahan atau menjeda video",
                checked = config.pauseOnVideoPaused,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(pauseOnVideoPaused = checked) } },
                testTag = "toggle_pause_video_paused",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.LiveTv,
                title = "Lewati Siaran LIVE",
                description = "Otomatis lewati konten siaran langsung di beranda",
                checked = config.skipLiveStreams,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(skipLiveStreams = checked) } },
                testTag = "toggle_skip_live",
            )
            SettingToggleRow(
                leadingIcon = Icons.Rounded.AutoMode,
                title = "Hanya Aktif di TikTok",
                description = "Nonaktifkan otomatis di aplikasi lain untuk hemat baterai",
                checked = config.onlyInTikTok,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(onlyInTikTok = checked) } },
                testTag = "toggle_only_tiktok",
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun DiagTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLowest)
            .padding(vertical = 10.dp, horizontal = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = value,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.Bold,
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
