package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.ScreenRotation
import androidx.compose.material.icons.rounded.TouchApp
import androidx.compose.material.icons.rounded.VolumeDown
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.ScrollConfig
import com.example.data.ServiceRuntimeState
import com.example.service.ServiceCommand
import com.example.ui.components.AutoScrollSimulatorCard
import com.example.ui.components.GlassSurfaceCard
import com.example.ui.components.SectionHeader
import com.example.ui.components.SettingSliderRow
import com.example.ui.components.SettingToggleRow
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.RosePulse
import kotlin.math.roundToInt

@Composable
fun GestureScreen(
    config: ScrollConfig,
    runtime: ServiceRuntimeState,
    onUpdateConfig: ((ScrollConfig) -> ScrollConfig) -> Unit,
    onSendGestureCommand: (ServiceCommand) -> Unit,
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
                text = "Gestur & Overlay",
                style = MaterialTheme.typography.headlineMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                text = "Dukungan gestur tambahan, tombol volume & kontrol melayang",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // Live Interactive Smooth-Scroll Simulator
        AutoScrollSimulatorCard(config = config)

        // Direct Hardware/Accessibility Gesture Trigger Bar
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.TouchApp,
                title = "Uji Gestur Langsung",
                subtitle = "Terakhir: ${runtime.lastGestureLabel}",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(12.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedButton(
                    onClick = { onSendGestureCommand(ServiceCommand.ScrollPrevious) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gesture_test_prev"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Atas")
                }
                OutlinedButton(
                    onClick = { onSendGestureCommand(ServiceCommand.ScrollNext) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gesture_test_next"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Bawah")
                }
                Button(
                    onClick = { onSendGestureCommand(ServiceCommand.TriggerLike) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("gesture_test_like"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = RosePulse),
                ) {
                    Icon(Icons.Rounded.Favorite, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Suka")
                }
            }
        }

        // Extra Gestures Config
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.ScreenRotation,
                title = "Gestur Tambahan Cerdas",
                subtitle = "Navigasi tanpa repot menyentuh layar",
                tint = RosePulse,
            )
            Spacer(Modifier.height(10.dp))

            SettingToggleRow(
                leadingIcon = Icons.Rounded.ScreenRotation,
                title = "Goyangkan untuk Jeda",
                description = "Goyangkan ponsel perlahan untuk menjeda auto scroll seketika",
                checked = config.shakeToPauseEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(shakeToPauseEnabled = checked) } },
                testTag = "toggle_shake_pause",
            )

            SettingSliderRow(
                title = "Sensitivitas Goyangan",
                subtitle = "Kiri lebih sensitif, kanan butuh goyangan lebih mantap",
                valueLabel = when {
                    config.shakeSensitivity < 0.9f -> "Lembut"
                    config.shakeSensitivity > 1.35f -> "Mantap"
                    else -> "Normal"
                },
                value = config.shakeSensitivity,
                valueRange = 0.6f..1.8f,
                enabled = config.shakeToPauseEnabled,
                onValueChange = { v -> onUpdateConfig { it.copy(shakeSensitivity = v) } },
                testTag = "slider_shake_sensitivity",
            )

            SettingToggleRow(
                leadingIcon = Icons.Rounded.VolumeDown,
                title = "Tombol Volume untuk Scroll",
                description = "Volume Bawah = Berikutnya, Volume Atas = Sebelumnya (di TikTok)",
                checked = config.volumeKeyScrollEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(volumeKeyScrollEnabled = checked) } },
                testTag = "toggle_volume_scroll",
            )

            SettingToggleRow(
                leadingIcon = Icons.Rounded.Favorite,
                title = "Auto-Like (Ketuk 2x)",
                description = "Berikan suka otomatis secara berkala dengan jeda alami",
                checked = config.autoLikeEnabled,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(autoLikeEnabled = checked) } },
                testTag = "toggle_auto_like",
            )

            SettingSliderRow(
                title = "Frekuensi Auto-Like",
                subtitle = "Kirim ketuk 2x otomatis setiap beberapa video",
                valueLabel = "Tiap ${config.autoLikeEveryN} video",
                value = config.autoLikeEveryN.toFloat(),
                valueRange = 1f..12f,
                steps = 10,
                enabled = config.autoLikeEnabled,
                onValueChange = { v -> onUpdateConfig { it.copy(autoLikeEveryN = v.roundToInt()) } },
                testTag = "slider_auto_like_freq",
            )
        }

        // Smart Panel Always-On Edge Handle Settings
        GlassSurfaceCard {
            SectionHeader(
                icon = Icons.Rounded.Layers,
                title = "Smart Panel Melayang (Tepi Layar)",
                subtitle = "Bisa disembunyikan jadi pegangan tipis & selalu aktif",
                tint = CyanPulse,
            )
            Spacer(Modifier.height(12.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Button(
                    onClick = { onSendGestureCommand(ServiceCommand.ExpandPanel) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("smart_panel_open_button"),
                    shape = RoundedCornerShape(14.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                ) {
                    Text("Buka Panel")
                }
                OutlinedButton(
                    onClick = { onSendGestureCommand(ServiceCommand.HidePanelToHandle) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("smart_panel_hide_button"),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Text("Sembunyikan")
                }
            }

            Spacer(Modifier.height(10.dp))

            SettingToggleRow(
                title = "Aktifkan Smart Panel",
                description = "Pegangan tipis di tepi layar — ketuk atau geser ke dalam untuk membuka",
                checked = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(showFloatingController = checked) } },
                testTag = "toggle_floating_overlay",
            )
            SettingToggleRow(
                title = "Selalu Aktif (Jangan Hilang)",
                description = "Pertahankan pegangan Smart Panel di semua layar selama layar menyala",
                checked = config.alwaysKeepOverlayVisible,
                enabled = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(alwaysKeepOverlayVisible = checked) } },
                testTag = "toggle_always_keep_overlay",
            )
            SettingToggleRow(
                title = "Posisi Pegangan di Tepi Kanan",
                description = if (config.overlayEdgeRight) "Saat ini menempel di tepi kanan layar" else "Saat ini menempel di tepi kiri layar",
                checked = config.overlayEdgeRight,
                enabled = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(overlayEdgeRight = checked) } },
                testTag = "toggle_overlay_edge_side",
            )
            SettingToggleRow(
                title = "Sembunyikan Otomatis ke Tepi",
                description = "Tutup panel kembali jadi garis tipis setelah 6 detik tidak disentuh",
                checked = config.overlayAutoCollapsePanel,
                enabled = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(overlayAutoCollapsePanel = checked) } },
                testTag = "toggle_overlay_auto_collapse",
            )
            SettingToggleRow(
                title = "Redup Otomatis Saat Diam",
                description = "Turunkan kecerahan pegangan saat tidak disentuh agar nyaman menonton",
                checked = config.overlayAutoDimIdle,
                enabled = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(overlayAutoDimIdle = checked) } },
                testTag = "toggle_overlay_auto_dim",
            )
            SettingToggleRow(
                title = "Mode Panel Ringkas",
                description = "Sembunyikan tombol interval cepat agar ukuran panel lebih kecil",
                checked = config.overlayCompactMode,
                enabled = config.showFloatingController,
                onCheckedChange = { checked -> onUpdateConfig { it.copy(overlayCompactMode = checked) } },
                testTag = "toggle_overlay_compact",
            )
            SettingSliderRow(
                title = "Opasitas Smart Panel",
                valueLabel = "${config.overlayOpacityPercent}%",
                value = config.overlayOpacityPercent.toFloat(),
                valueRange = 45f..100f,
                enabled = config.showFloatingController,
                onValueChange = { v -> onUpdateConfig { it.copy(overlayOpacityPercent = v.roundToInt()) } },
                testTag = "slider_overlay_opacity",
            )
        }

        Spacer(Modifier.height(12.dp))
    }
}
