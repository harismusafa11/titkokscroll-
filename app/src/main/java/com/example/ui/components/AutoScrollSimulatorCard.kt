package com.example.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.data.EasingProfile
import com.example.data.ScrollConfig
import com.example.ui.theme.CyanPulse
import com.example.ui.theme.MintEco
import com.example.ui.theme.RosePulse
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private data class DemoClip(
    val title: String,
    val creator: String,
    val durationSec: Int,
    val accentTop: Color,
    val accentBottom: Color,
)

private val sampleClips = listOf(
    DemoClip("Timelapse Senja di Bromo", "@jejaknusantara", 6, Color(0xFF0F2D3E), Color(0xFF090D16)),
    DemoClip("Resep Kopi Susu Gula Aren", "@seduhsantai", 5, Color(0xFF351926), Color(0xFF0B0E17)),
    DemoClip("Trik Fotografi Malam HP", "@lensakita", 7, Color(0xFF10312C), Color(0xFF080C14)),
    DemoClip("Cat Lucu Main Piano", "@meongdaily", 4, Color(0xFF232042), Color(0xFF0A0D16)),
)

/**
 * Interactive simulator card allowing users to preview and feel their configured
 * smooth scroll curve, automatic duration detection, and double-tap heart gesture
 * right inside the app before jumping to TikTok.
 */
@Composable
fun AutoScrollSimulatorCard(
    config: ScrollConfig,
    modifier: Modifier = Modifier,
) {
    var clipIndex by remember { mutableIntStateOf(0) }
    var clipsWatched by remember { mutableIntStateOf(0) }
    var isPlaying by remember { mutableStateOf(true) }
    var movingForward by remember { mutableStateOf(true) }
    var elapsedMs by remember { mutableLongStateOf(0L) }
    var likesCount by remember { mutableIntStateOf(0) }
    var showHeartBurst by remember { mutableStateOf(false) }
    var heartJob by remember { mutableStateOf<Job?>(null) }

    val heartScale = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()

    val currentClip = sampleClips[clipIndex]
    val targetDurationMs = if (config.autoDetectDuration) {
        currentClip.durationSec * 1_000L
    } else {
        (config.fallbackIntervalSeconds.coerceIn(3, 25)) * 1_000L
    }

    fun triggerHeart() {
        likesCount++
        showHeartBurst = true
        heartJob?.cancel()
        heartJob = scope.launch {
            heartScale.snapTo(0.4f)
            heartScale.animateTo(1.25f, animationSpec = spring(dampingRatio = 0.45f))
            delay(320L)
            heartScale.animateTo(0f, animationSpec = tween(220))
            showHeartBurst = false
        }
    }

    fun goNext() {
        movingForward = true
        elapsedMs = 0L
        clipsWatched++
        clipIndex = (clipIndex + 1) % sampleClips.size
        if (config.autoLikeEnabled && (clipsWatched % config.autoLikeEveryN.coerceAtLeast(1) == 0)) {
            scope.launch {
                delay(450L)
                triggerHeart()
            }
        }
    }

    fun goPrev() {
        movingForward = false
        elapsedMs = 0L
        clipIndex = if (clipIndex == 0) sampleClips.lastIndex else clipIndex - 1
    }

    LaunchedEffect(isPlaying, clipIndex, targetDurationMs) {
        if (!isPlaying) return@LaunchedEffect
        val stepMs = 100L
        while (elapsedMs < targetDurationMs) {
            delay(stepMs)
            elapsedMs += stepMs
        }
        goNext()
    }

    val easingCurve = when (config.easingProfile) {
        EasingProfile.ULTRA_SMOOTH -> CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
        EasingProfile.BALANCED -> FastOutSlowInEasing
        EasingProfile.SNAPPY -> LinearEasing
    }

    GlassSurfaceCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Simulator Uji Coba Mulus",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = "Ketuk 2x layar simulasi untuk menguji Auto-Like",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            StatusBadgePill(
                text = if (config.autoDetectDuration) "Deteksi Otomatis" else "Interval ${config.fallbackIntervalSeconds}d",
                dotColor = if (isPlaying) MintEco else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(14.dp))

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(188.dp)
                .clip(RoundedCornerShape(18.dp))
                .pointerInput(Unit) {
                    detectTapGestures(
                        onDoubleTap = { triggerHeart() },
                        onTap = { isPlaying = !isPlaying },
                    )
                },
        ) {
            AnimatedContent(
                targetState = clipIndex,
                transitionSpec = {
                    val dur = config.swipeDurationMs.coerceIn(180, 900)
                    if (movingForward) {
                        (slideInVertically(tween(dur, easing = easingCurve)) { it } + fadeIn(tween(dur))) togetherWith
                            (slideOutVertically(tween(dur, easing = easingCurve)) { -it } + fadeOut(tween(dur)))
                    } else {
                        (slideInVertically(tween(dur, easing = easingCurve)) { -it } + fadeIn(tween(dur))) togetherWith
                            (slideOutVertically(tween(dur, easing = easingCurve)) { it } + fadeOut(tween(dur)))
                    }
                },
                label = "sim_clip",
            ) { idx ->
                val clip = sampleClips[idx]
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(listOf(clip.accentTop, clip.accentBottom)),
                        )
                        .padding(16.dp),
                ) {
                    Column(
                        modifier = Modifier.align(Alignment.TopStart),
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = Color.Black.copy(alpha = 0.42f),
                        ) {
                            Text(
                                text = "Klip #${idx + 1}/${sampleClips.size} • ${clip.durationSec} dtk",
                                style = MaterialTheme.typography.labelSmall,
                                color = CyanPulse,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                            )
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(end = 56.dp, bottom = 10.dp),
                    ) {
                        Text(
                            text = clip.creator,
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            fontWeight = FontWeight.SemiBold,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            text = clip.title,
                            style = MaterialTheme.typography.titleMedium,
                            color = Color.White,
                        )
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomEnd)
                            .padding(bottom = 12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Favorite,
                            contentDescription = "Jumlah suka simulasi",
                            tint = if (likesCount > 0) RosePulse else Color.White.copy(alpha = 0.8f),
                            modifier = Modifier.size(22.dp),
                        )
                        Text(
                            text = likesCount.toString(),
                            style = MaterialTheme.typography.labelSmall,
                            color = Color.White,
                        )
                    }
                }
            }

            if (showHeartBurst) {
                Icon(
                    imageVector = Icons.Rounded.Favorite,
                    contentDescription = "Animasi suka",
                    tint = RosePulse,
                    modifier = Modifier
                        .size(72.dp)
                        .scale(heartScale.value)
                        .align(Alignment.Center),
                )
            }

            // OLED night dimmer preview directly inside simulator
            if (config.oledDimmerEnabled) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = (config.oledDimmerPercent / 100f).coerceIn(0f, 0.7f))),
                )
            }

            // Live video progress bar
            val progress = (elapsedMs.toFloat() / targetDurationMs.toFloat()).coerceIn(0f, 1f)
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .align(Alignment.BottomCenter),
                color = CyanPulse,
                trackColor = Color.White.copy(alpha = 0.2f),
            )
        }

        Spacer(Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = "${formatDurationMs(elapsedMs)} / ${formatDurationMs(targetDurationMs)}",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilledTonalIconButton(
                    onClick = { goPrev() },
                    modifier = Modifier.testTag("sim_prev_button"),
                ) {
                    Icon(Icons.Rounded.ArrowUpward, contentDescription = "Video simulasi sebelumnya")
                }
                FilledTonalIconButton(
                    onClick = { isPlaying = !isPlaying },
                    modifier = Modifier.testTag("sim_play_pause_button"),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                        contentDescription = if (isPlaying) "Jeda simulasi" else "Putar simulasi",
                    )
                }
                FilledTonalIconButton(
                    onClick = { goNext() },
                    modifier = Modifier.testTag("sim_next_button"),
                ) {
                    Icon(Icons.Rounded.ArrowDownward, contentDescription = "Video simulasi berikutnya")
                }
            }
        }
    }
}
