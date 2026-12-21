package com.example.service

import android.content.ComponentName
import android.content.Context
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import com.example.data.TikTokPackages

/**
 * Optional local-only NotificationListenerService used EXCLUSIVELY to access
 * Android's MediaSessionManager.getActiveSessions() for reading TikTok's exact
 * video duration (METADATA_KEY_DURATION), playback position, and play/pause state.
 * Never reads, stores, or transmits any notification text or messages.
 */
class MediaDurationListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        super.onListenerConnected()
        ScrollServiceState.updateRuntime {
            it.copy(isNotificationListenerEnabled = true)
        }
    }

    override fun onListenerDisconnected() {
        super.onListenerDisconnected()
        ScrollServiceState.updateRuntime {
            it.copy(
                isNotificationListenerEnabled = false,
                isMediaSessionActive = false,
            )
        }
    }

    companion object {
        /**
         * Queries Android's MediaSessionManager for an active TikTok media controller
         * and computes the live extrapolated playback position in milliseconds.
         */
        fun queryActiveTikTokSession(
            context: Context,
            onlyTikTok: Boolean,
        ): MediaSessionReading? {
            if (!ScrollServiceState.isNotificationListenerEnabled(context)) {
                return null
            }
            val manager = context.getSystemService(MediaSessionManager::class.java) ?: return null
            val component = ComponentName(context, MediaDurationListenerService::class.java)
            val controllers: List<MediaController> = runCatching {
                manager.getActiveSessions(component)
            }.getOrElse {
                return null
            }

            if (controllers.isEmpty()) return null

            val chosen = if (onlyTikTok) {
                controllers.firstOrNull { TikTokPackages.isTikTok(it.packageName) }
            } else {
                controllers.firstOrNull { TikTokPackages.isTikTok(it.packageName) }
                    ?: controllers.firstOrNull {
                        it.playbackState?.state == PlaybackState.STATE_PLAYING
                    }
                    ?: controllers.firstOrNull()
            } ?: return null

            val state = runCatching { chosen.playbackState }.getOrNull() ?: return null
            if (state.state == PlaybackState.STATE_NONE) return null
            val metadata = runCatching { chosen.metadata }.getOrNull()
            val durationMs = metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION)?.takeIf { it > 0L } ?: 0L
            val isPlaying = state.state == PlaybackState.STATE_PLAYING ||
                state.state == PlaybackState.STATE_FAST_FORWARDING
            val isExplicitlyPaused = state.state == PlaybackState.STATE_PAUSED ||
                state.state == PlaybackState.STATE_STOPPED
            val speed = when {
                state.playbackSpeed in 0.25f..4.0f -> state.playbackSpeed
                state.state == PlaybackState.STATE_FAST_FORWARDING -> 2.0f
                else -> 1.0f
            }

            val nowElapsed = SystemClock.elapsedRealtime()
            val lastUpdateElapsed = state.lastPositionUpdateTime
            val rawDelta = if (isPlaying && lastUpdateElapsed > 0L && nowElapsed >= lastUpdateElapsed) {
                ((nowElapsed - lastUpdateElapsed) * speed).toLong()
            } else {
                0L
            }
            val deltaElapsed = rawDelta.coerceIn(0L, if (durationMs > 0L) durationMs else 600_000L)
            val livePosMs = (state.position.coerceAtLeast(0L) + deltaElapsed).let { raw ->
                if (durationMs > 0L) raw.coerceIn(0L, durationMs) else raw
            }

            val title = metadata?.getString(MediaMetadata.METADATA_KEY_TITLE).orEmpty()

            return MediaSessionReading(
                packageName = chosen.packageName.orEmpty(),
                durationMs = durationMs,
                positionMs = livePosMs,
                playbackSpeed = speed,
                isPlaying = isPlaying,
                isExplicitlyPaused = isExplicitlyPaused,
                capturedAtElapsedMs = nowElapsed,
                title = title,
            )
        }
    }
}
