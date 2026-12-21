package com.example.service

import android.graphics.Rect
import android.view.accessibility.AccessibilityNodeInfo
import com.example.data.DetectionSource
import com.example.data.VideoDetectionSnapshot
import kotlin.math.abs

/**
 * Multi-layer video duration detector built specifically for short-video players like TikTok:
 *
 * 1. MediaSessionManager (EXACT millisecond duration + position + play/pause state)
 * 2. Rich time-pair & contentDescription parsing ("00:12 / 00:45", "12 of 45 seconds", "H:MM:SS")
 * 3. Deep SeekBar / ProgressBar / custom scrub bar rangeInfo + velocity EMA estimation
 * 4. Automatic Loop-Reset Detection (catches videos that silently wrap back to 0:00)
 * 5. Safe Smart Fallback when no signal is exposed (e.g., photo carousels)
 */
class VideoDurationDetector {

    private var lastProgressFraction: Float = -1f
    private var lastProgressTimestampMs: Long = 0L
    private var smoothedDurationMs: Long = 0L
    private var lastSnapshotSignature: String = ""
    private var staleProgressCount: Int = 0
    private var lastSource: DetectionSource = DetectionSource.NONE
    private var pendingWrapTicks: Int = 0
    private var lastTimeTextPosMs: Long = -1L

    private var lastMediaPosMs: Long = -1L
    private var lastMediaDurationMs: Long = -1L
    private var lastMediaTitle: String = ""
    private var lastMediaWrapPending: Int = 0
    private var lastMediaSpeed: Float = 1.0f
    private var lastMediaSampleMs: Long = 0L

    private val timePairRegex = Regex(
        """(\d{1,2}:\d{2}(?::\d{2})?)\s*(?:/|of|dari|•|-|\|)\s*(\d{1,2}:\d{2}(?::\d{2})?)""",
        RegexOption.IGNORE_CASE,
    )
    private val singleTimeRegex = Regex("""^\s*(\d{1,2}:\d{2}(?::\d{2})?)\s*$""")
    private val percentRegex = Regex("""\b(\d{1,3})\s*%""")
    private val secPairRegex = Regex(
        """(\d{1,3})\s*(?:s|sec|secs|detik|dtk)?\s*(?:of|dari|/)\s*(\d{1,3})\s*(?:s|sec|secs|detik|dtk)""",
        RegexOption.IGNORE_CASE,
    )

    private val pauseKeywords = listOf("putar", "play", "lanjutkan", "resume", "paused", "dijeda")
    private val liveKeywords = listOf("siaran langsung", "live now", "tap to watch live", "live")
    private val barHints = listOf("seek", "progress", "scrub", "timeline", "duration", "video_bar", "slider")

    fun resetTracking() {
        lastProgressFraction = -1f
        lastProgressTimestampMs = 0L
        smoothedDurationMs = 0L
        staleProgressCount = 0
        lastSnapshotSignature = ""
        lastSource = DetectionSource.NONE
        pendingWrapTicks = 0
        lastTimeTextPosMs = -1L
        lastMediaPosMs = -1L
        lastMediaDurationMs = -1L
        lastMediaTitle = ""
        lastMediaWrapPending = 0
        lastMediaSpeed = 1.0f
        lastMediaSampleMs = 0L
    }

    fun inspect(
        root: AccessibilityNodeInfo?,
        maxNodes: Int,
        mediaSession: MediaSessionReading? = null,
        nowMs: Long = System.currentTimeMillis(),
    ): VideoDetectionSnapshot {
        val scanResult = scanAccessibilityTree(root, maxNodes)

        // LAYER 1: Exact MediaSession from Android's MediaSessionManager
        if (mediaSession != null && mediaSession.durationMs >= 2_500L) {
            val totalMs = mediaSession.durationMs
            val posMs = mediaSession.positionMs.coerceIn(0L, totalMs)
            val fraction = (posMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            val speed = mediaSession.playbackSpeed.coerceIn(0.25f, 4.0f)

            val sameVideo = if (mediaSession.title.isNotBlank() && lastMediaTitle.isNotBlank()) {
                mediaSession.title == lastMediaTitle && abs(totalMs - lastMediaDurationMs) <= 250L
            } else {
                lastMediaDurationMs > 0L && abs(totalMs - lastMediaDurationMs) <= 250L
            }

            // Distinguish real end-of-video loop wrap from user manually scrubbing backward
            val rawWrap = sameVideo && isLikelyLoopWrap(
                previousPosMs = lastMediaPosMs,
                currentPosMs = posMs,
                totalMs = totalMs,
            )
            val strongJump = sameVideo &&
                lastMediaPosMs >= (totalMs - 1_000L).coerceAtLeast((totalMs * 0.95f).toLong()) &&
                posMs <= 1_000L

            val wrappedLoop = confirmWrap(
                rawWrap = rawWrap,
                strongJump = strongJump,
                mediaLevel = true,
            )

            // Detect manual/external switch to a new video via title or duration change
            val videoChanged = (mediaSession.title.isNotBlank() &&
                lastMediaTitle.isNotBlank() &&
                mediaSession.title != lastMediaTitle) ||
                (lastMediaDurationMs > 0L && abs(totalMs - lastMediaDurationMs) > 600L)

            val elapsedWallMs = if (lastMediaSampleMs > 0L) (nowMs - lastMediaSampleMs).coerceAtLeast(0L) else 0L
            val seekAdjusted = sameVideo && !videoChanged && !rawWrap && isLikelySeekJump(
                previousPosMs = lastMediaPosMs,
                currentPosMs = posMs,
                elapsedWallMs = elapsedWallMs,
                playbackSpeed = speed,
            )
            val speedChanged = sameVideo && abs(speed - lastMediaSpeed) >= 0.08f

            if (videoChanged) {
                resetNonMediaState()
                lastMediaWrapPending = 0
            } else if (seekAdjusted || speedChanged) {
                staleProgressCount = 0
            }

            val remainingMs = computeWallClockRemainingMs(
                totalMs = totalMs,
                currentPosMs = posMs,
                playbackSpeed = speed,
            )

            lastMediaPosMs = posMs
            lastMediaDurationMs = totalMs
            lastMediaTitle = mediaSession.title
            lastMediaSpeed = speed
            lastMediaSampleMs = nowMs
            smoothedDurationMs = totalMs
            lastSource = DetectionSource.MEDIA_SESSION

            return VideoDetectionSnapshot(
                detectedDurationMs = totalMs,
                currentPositionMs = posMs,
                progressFraction = fraction,
                remainingMs = remainingMs,
                playbackSpeed = speed,
                seekAdjusted = seekAdjusted || speedChanged,
                source = if (wrappedLoop) DetectionSource.LOOP_DETECT else DetectionSource.MEDIA_SESSION,
                isVideoPaused = mediaSession.isExplicitlyPaused || scanResult.foundPauseCue,
                isCommentOrInputOpen = scanResult.foundCommentOrInput,
                isLiveStream = scanResult.foundLiveCue,
                loopDetected = wrappedLoop,
                hasExactDuration = true,
                nodesScanned = scanResult.visited,
                packageName = mediaSession.packageName.ifBlank { scanResult.packageName },
            )
        }

        // LAYER 1b: MediaSession without metadata duration — still useful for loop detection & exact play/pause
        val mediaLoopDetected = if (mediaSession != null) {
            val rawWrap = lastMediaPosMs >= 4_500L &&
                mediaSession.positionMs <= 1_200L &&
                mediaSession.isPlaying
            val strongJump = lastMediaPosMs >= 8_000L &&
                mediaSession.positionMs <= 900L &&
                mediaSession.isPlaying
            val wrapped = confirmWrap(rawWrap = rawWrap, strongJump = strongJump, mediaLevel = true)
            lastMediaPosMs = mediaSession.positionMs
            lastMediaTitle = mediaSession.title
            lastMediaDurationMs = mediaSession.durationMs
            wrapped
        } else {
            lastMediaWrapPending = 0
            false
        }

        val mediaPausedFlag = mediaSession?.isExplicitlyPaused ?: false
        val activeMediaSpeed = mediaSession?.playbackSpeed?.coerceIn(0.25f, 4.0f) ?: 1.0f

        // LAYER 2: Explicit time pair ("00:12 / 00:45", "12 of 45 seconds", etc.)
        val timePair = scanResult.detectedTimePair ?: pairAlignedTimestamps(scanResult.standaloneTimes)
        if (timePair != null) {
            val (posMs, totalMs) = timePair
            val fraction = (posMs.toFloat() / totalMs.toFloat()).coerceIn(0f, 1f)
            val prevTime = lastProgressTimestampMs
            if (lastSource != DetectionSource.TIME_TEXT) {
                resetNonMediaState()
                lastSource = DetectionSource.TIME_TEXT
            }
            val elapsedWallMs = if (prevTime > 0L) (nowMs - prevTime).coerceAtLeast(0L) else 0L
            val rawWrap = isLikelyLoopWrap(lastTimeTextPosMs, posMs, totalMs)
            val strongJump = lastProgressFraction >= 0.95f && fraction <= 0.10f
            val wrappedLoop = confirmWrap(rawWrap = rawWrap, strongJump = strongJump, mediaLevel = false)
            val seekAdjusted = !rawWrap && isLikelySeekJump(
                previousPosMs = lastTimeTextPosMs,
                currentPosMs = posMs,
                elapsedWallMs = elapsedWallMs,
                playbackSpeed = activeMediaSpeed,
            )
            if (seekAdjusted) {
                staleProgressCount = 0
                lastProgressTimestampMs = nowMs
                lastSnapshotSignature = String.format(java.util.Locale.US, "%.3f", fraction)
            } else {
                updateStaleState(fraction, nowMs)
            }
            lastTimeTextPosMs = posMs
            lastProgressFraction = fraction
            smoothedDurationMs = totalMs

            val remainingMs = computeWallClockRemainingMs(
                totalMs = totalMs,
                currentPosMs = posMs,
                playbackSpeed = activeMediaSpeed,
            )

            return VideoDetectionSnapshot(
                detectedDurationMs = totalMs,
                currentPositionMs = posMs,
                progressFraction = fraction,
                remainingMs = remainingMs,
                playbackSpeed = activeMediaSpeed,
                seekAdjusted = seekAdjusted,
                source = if (wrappedLoop) DetectionSource.LOOP_DETECT else DetectionSource.TIME_TEXT,
                isVideoPaused = mediaPausedFlag || scanResult.foundPauseCue || staleProgressCount >= 5,
                isCommentOrInputOpen = scanResult.foundCommentOrInput,
                isLiveStream = scanResult.foundLiveCue,
                loopDetected = wrappedLoop || mediaLoopDetected,
                hasExactDuration = true,
                nodesScanned = scanResult.visited,
                packageName = scanResult.packageName,
            )
        }

        // LAYER 3: SeekBar / ProgressBar / percentage description + speed-adaptive velocity estimation
        val detectedProgress = scanResult.detectedSeekProgress
        if (detectedProgress != null) {
            if (lastSource != DetectionSource.SEEKBAR_RANGE && lastSource != DetectionSource.ESTIMATED_PROGRESS) {
                resetNonMediaState()
                lastSource = DetectionSource.SEEKBAR_RANGE
            }
            val previousProgress = lastProgressFraction
            val previousTime = lastProgressTimestampMs
            val dt = if (previousTime > 0L) (nowMs - previousTime).coerceAtLeast(0L) else 0L
            val dp = if (previousProgress >= 0f) detectedProgress - previousProgress else 0f

            // True end-of-video wrap only happens from >= 92% back to <= 10%
            val rawWrap = previousProgress >= 0.92f && detectedProgress <= 0.10f
            val strongJump = previousProgress >= 0.96f && detectedProgress <= 0.08f
            val wrappedLoop = confirmWrap(rawWrap = rawWrap, strongJump = strongJump, mediaLevel = false)

            // Detect manual scrub/skip (large jump forward or backward that cannot be normal playback)
            val seekAdjusted = !wrappedLoop && previousProgress >= 0f && dt in 1L..3_000L && (
                dp <= -0.05f || (dp >= 0.18f && smoothedDurationMs > 0L && dp > (dt.toFloat() / smoothedDurationMs) * 3.8f)
                )

            if (wrappedLoop) {
                smoothedDurationMs = 0L
                staleProgressCount = 0
                lastProgressFraction = detectedProgress
                lastProgressTimestampMs = nowMs
            } else if (seekAdjusted) {
                // Keep valid duration estimate so countdown jumps straight to the new remaining time
                staleProgressCount = 0
                lastProgressFraction = detectedProgress
                lastProgressTimestampMs = nowMs
            } else if (!rawWrap && previousProgress >= 0f && previousTime > 0L) {
                if (dt in 200L..12_000L && dp > 0.006f) {
                    val estimatedTotal = (dt / dp).toLong().coerceIn(3_000L, 600_000L)
                    smoothedDurationMs = when {
                        smoothedDurationMs == 0L -> estimatedTotal
                        // Adapt aggressively when playback speed changes (e.g. 2x / 1.5x / 0.5x)!
                        abs(estimatedTotal - smoothedDurationMs) > (smoothedDurationMs * 0.22f) ->
                            ((smoothedDurationMs * 0.20f) + (estimatedTotal * 0.80f)).toLong()
                        else ->
                            ((smoothedDurationMs * 0.55f) + (estimatedTotal * 0.45f)).toLong()
                    }
                    staleProgressCount = 0
                } else if (abs(dp) <= 0.002f && dt >= 900L) {
                    staleProgressCount++
                }
                lastProgressFraction = detectedProgress
                lastProgressTimestampMs = nowMs
            } else if (previousProgress < 0f || previousTime == 0L) {
                lastProgressFraction = detectedProgress
                lastProgressTimestampMs = nowMs
            }

            val totalMs = smoothedDurationMs
            val currentMs = if (totalMs > 0L) (totalMs * detectedProgress).toLong() else 0L
            // Note: Layer 3 velocity already measures effective wall-clock duration at current playback speed
            val remainingMs = if (totalMs > 0L) (totalMs - currentMs).coerceAtLeast(0L) else 0L
            lastSource = if (totalMs > 0L) DetectionSource.ESTIMATED_PROGRESS else DetectionSource.SEEKBAR_RANGE

            return VideoDetectionSnapshot(
                detectedDurationMs = totalMs,
                currentPositionMs = currentMs,
                progressFraction = detectedProgress,
                remainingMs = remainingMs,
                playbackSpeed = activeMediaSpeed,
                seekAdjusted = seekAdjusted,
                source = when {
                    wrappedLoop -> DetectionSource.LOOP_DETECT
                    totalMs > 0L -> DetectionSource.ESTIMATED_PROGRESS
                    else -> DetectionSource.SEEKBAR_RANGE
                },
                isVideoPaused = mediaPausedFlag || scanResult.foundPauseCue || staleProgressCount >= 5,
                isCommentOrInputOpen = scanResult.foundCommentOrInput,
                isLiveStream = scanResult.foundLiveCue,
                loopDetected = wrappedLoop || mediaLoopDetected,
                hasExactDuration = totalMs > 0L,
                nodesScanned = scanResult.visited,
                packageName = scanResult.packageName,
            )
        }

        // LAYER 4: Loop-only detection via MediaSession without total metadata
        if (mediaLoopDetected) {
            lastSource = DetectionSource.LOOP_DETECT
            return VideoDetectionSnapshot(
                detectedDurationMs = (mediaSession?.positionMs ?: 0L),
                currentPositionMs = (mediaSession?.positionMs ?: 0L),
                progressFraction = 1f,
                remainingMs = 0L,
                source = DetectionSource.LOOP_DETECT,
                isVideoPaused = mediaPausedFlag || scanResult.foundPauseCue,
                isCommentOrInputOpen = scanResult.foundCommentOrInput,
                isLiveStream = scanResult.foundLiveCue,
                loopDetected = true,
                hasExactDuration = false,
                nodesScanned = scanResult.visited,
                packageName = scanResult.packageName,
            )
        }

        // LAYER 5: Smart Fallback (also shows live MediaSession elapsed time if available)
        lastSource = DetectionSource.SMART_FALLBACK
        val elapsedMediaPos = mediaSession?.positionMs ?: 0L
        return VideoDetectionSnapshot(
            detectedDurationMs = 0L,
            currentPositionMs = elapsedMediaPos,
            progressFraction = 0f,
            remainingMs = 0L,
            source = DetectionSource.SMART_FALLBACK,
            isVideoPaused = mediaPausedFlag || scanResult.foundPauseCue,
            isCommentOrInputOpen = scanResult.foundCommentOrInput,
            isLiveStream = scanResult.foundLiveCue,
            loopDetected = false,
            hasExactDuration = false,
            nodesScanned = scanResult.visited,
            packageName = scanResult.packageName,
        )
    }

    private fun resetNonMediaState() {
        lastProgressFraction = -1f
        lastProgressTimestampMs = 0L
        smoothedDurationMs = 0L
        staleProgressCount = 0
        lastSnapshotSignature = ""
        pendingWrapTicks = 0
        lastTimeTextPosMs = -1L
    }

    private fun confirmWrap(rawWrap: Boolean, strongJump: Boolean, mediaLevel: Boolean): Boolean {
        if (!rawWrap) {
            if (mediaLevel) lastMediaWrapPending = 0 else pendingWrapTicks = 0
            return false
        }
        if (strongJump) {
            if (mediaLevel) lastMediaWrapPending = 0 else pendingWrapTicks = 0
            return true
        }
        return if (mediaLevel) {
            lastMediaWrapPending++
            if (lastMediaWrapPending >= 2) {
                lastMediaWrapPending = 0
                true
            } else {
                false
            }
        } else {
            pendingWrapTicks++
            if (pendingWrapTicks >= 2) {
                pendingWrapTicks = 0
                true
            } else {
                false
            }
        }
    }

    internal enum class EndDecision {
        NONE,
        WAIT_CONFIRM_END,
        SCROLL_NOW_LOOP,
        SCROLL_NOW_EXACT,
        SCROLL_NOW_FALLBACK,
        SCROLL_NOW_MAX_WAIT,
    }

    internal data class TimedBounds(
        val timeMs: Long,
        val centerY: Int,
        val centerX: Int,
    )

    private data class TreeScanResult(
        val packageName: String = "",
        val visited: Int = 0,
        val detectedSeekProgress: Float? = null,
        val detectedTimePair: Pair<Long, Long>? = null,
        val standaloneTimes: List<TimedBounds> = emptyList(),
        val foundCommentOrInput: Boolean = false,
        val foundPauseCue: Boolean = false,
        val foundLiveCue: Boolean = false,
    )

    private fun scanAccessibilityTree(
        root: AccessibilityNodeInfo?,
        maxNodes: Int,
    ): TreeScanResult {
        if (root == null) return TreeScanResult()

        // Force AccessibilityInteractionClient to refresh stale cached nodes
        // so hidden Smart Panel mode always reads the live video frame
        runCatching { root.refresh() }

        val packageName = root.packageName?.toString().orEmpty()
        var visited = 0
        var rawVisited = 0
        val hardCap = maxNodes * 4
        var detectedSeekProgress: Float? = null
        var detectedTimePair: Pair<Long, Long>? = null
        val standaloneTimes = mutableListOf<TimedBounds>()
        var foundCommentOrInput = false
        var foundPauseCue = false
        var foundLiveCue = false
        val bounds = Rect()

        val queue = ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)

        while (queue.isNotEmpty() && visited < maxNodes && rawVisited < hardCap) {
            val node = queue.removeFirst()
            rawVisited++

            val className = node.className?.toString().orEmpty()
            val text = node.text?.toString()?.trim().orEmpty()
            val desc = node.contentDescription?.toString()?.trim().orEmpty()
            val viewId = node.viewIdResourceName?.lowercase().orEmpty()
            val isVisible = node.isVisibleToUser
            val hasRange = node.rangeInfo != null

            // Don't exhaust maxNodes budget on empty wrapper containers exposed by flagIncludeNotImportantViews
            val isMeaningful = text.isNotEmpty() || desc.isNotEmpty() || viewId.isNotEmpty() || hasRange
            if (isMeaningful) {
                visited++
            }

            if (className.contains("EditText", ignoreCase = true) && node.isFocused && isVisible) {
                foundCommentOrInput = true
            }

            if (isVisible &&
                (viewId.contains("comment_container") || viewId.contains("comment_list"))
            ) {
                foundCommentOrInput = true
            }

            val isLikelyBar = className.contains("SeekBar", ignoreCase = true) ||
                className.contains("ProgressBar", ignoreCase = true) ||
                barHints.any { viewId.contains(it) }

            // Inspect text AND contentDescription for duration patterns
            val candidates = listOf(text, desc)
            for (raw in candidates) {
                if (raw.isEmpty()) continue
                val lower = raw.lowercase()

                if (!foundCommentOrInput && isVisible && raw.length < 48 &&
                    (lower.contains("tambahkan komentar") || lower.contains("add comment"))
                ) {
                    foundCommentOrInput = true
                }
                if (!foundLiveCue && isVisible && raw.length <= 20 &&
                    (raw.equals("LIVE", ignoreCase = true) || liveKeywords.any { lower == it })
                ) {
                    foundLiveCue = true
                }

                if (detectedTimePair == null && raw.length in 5..36) {
                    detectedTimePair = parseTimePair(raw)
                }

                // Separate check so 5-char timestamps like "00:15" are never skipped!
                if (detectedTimePair == null && isVisible && standaloneTimes.size < 6 && raw.length in 4..8) {
                    singleTimeRegex.find(raw)?.let { match ->
                        parseTimeToMs(match.groupValues[1])
                            .takeIf { it in 1_000L..300_000L }
                            ?.let { timeMs ->
                                node.getBoundsInScreen(bounds)
                                standaloneTimes.add(
                                    TimedBounds(
                                        timeMs = timeMs,
                                        centerY = bounds.centerY(),
                                        centerX = bounds.centerX(),
                                    ),
                                )
                            }
                    }
                }

                // Percentage matching strictly limited to real SeekBar/ProgressBar widgets
                // or nodes whose viewId explicitly references a scrub/progress bar (never plain captions)
                if (detectedSeekProgress == null && isLikelyBar) {
                    percentRegex.find(raw)?.groupValues?.get(1)?.toIntOrNull()?.let { pct ->
                        if (pct in 1..100) {
                            detectedSeekProgress = pct / 100f
                        }
                    }
                }
            }

            if (!foundPauseCue && isVisible && desc.length in 3..16 &&
                pauseKeywords.any { desc.equals(it, ignoreCase = true) }
            ) {
                foundPauseCue = true
            }

            // RangeInfo on SeekBar, ProgressBar, or any custom scrub widget
            if (detectedSeekProgress == null) {
                if (isLikelyBar) {
                    runCatching { node.refresh() }
                }
                val range = node.rangeInfo
                if (range != null && range.max > range.min) {
                    if (isLikelyBar || range.max >= 100f) {
                        node.getBoundsInScreen(bounds)
                        val isWideEnough = bounds.width() <= 0 || bounds.width() > 140
                        if (isWideEnough) {
                            val fraction = ((range.current - range.min) / (range.max - range.min))
                                .coerceIn(0f, 1f)
                            if (fraction > 0.001f || range.max >= 100f) {
                                detectedSeekProgress = fraction
                            }
                        }
                    }
                }
            }

            val childCount = node.childCount
            for (i in 0 until childCount) {
                if (rawVisited + queue.size >= hardCap) break
                node.getChild(i)?.let { queue.add(it) }
            }
        }

        return TreeScanResult(
            packageName = packageName,
            visited = visited,
            detectedSeekProgress = detectedSeekProgress,
            detectedTimePair = detectedTimePair,
            standaloneTimes = standaloneTimes,
            foundCommentOrInput = foundCommentOrInput,
            foundPauseCue = foundPauseCue,
            foundLiveCue = foundLiveCue,
        )
    }

    internal fun parseTimePair(raw: String): Pair<Long, Long>? {
        timePairRegex.find(raw)?.let { match ->
            val current = parseTimeToMs(match.groupValues[1])
            val total = parseTimeToMs(match.groupValues[2])
            if (total in 3_000L..900_000L && current in 0L..total) {
                return current to total
            }
        }
        secPairRegex.find(raw)?.let { match ->
            val curSec = match.groupValues[1].toLongOrNull() ?: 0L
            val totSec = match.groupValues[2].toLongOrNull() ?: 0L
            if (totSec in 3L..600L && curSec in 0L..totSec) {
                return (curSec * 1_000L) to (totSec * 1_000L)
            }
        }
        return null
    }

    private fun updateStaleState(fraction: Float, nowMs: Long) {
        val signature = String.format(java.util.Locale.US, "%.3f", fraction)
        if (signature == lastSnapshotSignature && lastProgressTimestampMs > 0L && nowMs - lastProgressTimestampMs > 900L) {
            staleProgressCount++
        } else {
            staleProgressCount = 0
            lastSnapshotSignature = signature
            lastProgressTimestampMs = nowMs
        }
    }

    companion object {
        internal fun computeWallClockRemainingMs(
            totalMs: Long,
            currentPosMs: Long,
            playbackSpeed: Float,
        ): Long {
            val rawRemaining = (totalMs - currentPosMs).coerceAtLeast(0L)
            val safeSpeed = playbackSpeed.coerceIn(0.25f, 4.0f)
            return (rawRemaining / safeSpeed).toLong()
        }

        /**
         * Evaluates whether the current video is genuinely finished and ready to scroll.
         * Never cuts off exact clocks early with coarse percentage thresholds, never trusts
         * noisy SeekBar velocity estimates before the bar reaches the end, and protects active
         * SeekBar videos from being cut off prematurely by the fallback timer.
         */
        internal fun evaluateEndOfVideoScroll(
            autoDetectDuration: Boolean,
            waitForFullVideoEnd: Boolean,
            scrollOnLoopReset: Boolean,
            source: DetectionSource,
            detectedDurationMs: Long,
            progressFraction: Float,
            remainingMs: Long,
            endBufferMs: Int,
            currentVideoWatchMs: Long,
            fallbackMs: Long,
            maxWaitMs: Long,
            loopDetected: Boolean,
            postSwipeSettled: Boolean,
        ): EndDecision {
            if (currentVideoWatchMs >= maxWaitMs) return EndDecision.SCROLL_NOW_MAX_WAIT
            if (!autoDetectDuration) {
                return if (currentVideoWatchMs >= fallbackMs) EndDecision.SCROLL_NOW_FALLBACK else EndDecision.NONE
            }
            if (scrollOnLoopReset && loopDetected && postSwipeSettled) {
                return EndDecision.SCROLL_NOW_LOOP
            }

            val hasDetectedTotal = detectedDurationMs >= 2_500L
            val effectiveBufferMs = if (waitForFullVideoEnd) 0 else endBufferMs.coerceAtLeast(0)
            val bufferedRemainingMs = (remainingMs - effectiveBufferMs).coerceAtLeast(0L)

            return when (source) {
                DetectionSource.MEDIA_SESSION,
                DetectionSource.TIME_TEXT,
                -> {
                    if (hasDetectedTotal && postSwipeSettled && bufferedRemainingMs <= 0L) {
                        if (waitForFullVideoEnd) EndDecision.WAIT_CONFIRM_END else EndDecision.SCROLL_NOW_EXACT
                    } else if (!hasDetectedTotal && currentVideoWatchMs >= fallbackMs) {
                        EndDecision.SCROLL_NOW_FALLBACK
                    } else {
                        EndDecision.NONE
                    }
                }
                DetectionSource.ESTIMATED_PROGRESS -> {
                    val barEndThreshold = if (waitForFullVideoEnd) 0.992f else 0.98f
                    val reachedEnd = progressFraction >= barEndThreshold ||
                        (!waitForFullVideoEnd && hasDetectedTotal && bufferedRemainingMs <= 0L && progressFraction >= 0.95f)
                    when {
                        postSwipeSettled && reachedEnd ->
                            if (waitForFullVideoEnd) EndDecision.WAIT_CONFIRM_END else EndDecision.SCROLL_NOW_EXACT
                        progressFraction <= 0.005f && currentVideoWatchMs >= fallbackMs ->
                            EndDecision.SCROLL_NOW_FALLBACK
                        else -> EndDecision.NONE
                    }
                }
                DetectionSource.SEEKBAR_RANGE -> {
                    val barEndThreshold = if (waitForFullVideoEnd) 0.992f else 0.98f
                    when {
                        postSwipeSettled && progressFraction >= barEndThreshold ->
                            if (waitForFullVideoEnd) EndDecision.WAIT_CONFIRM_END else EndDecision.SCROLL_NOW_EXACT
                        // Hold off fallback while a live SeekBar is actively advancing!
                        progressFraction <= 0.005f && currentVideoWatchMs >= fallbackMs ->
                            EndDecision.SCROLL_NOW_FALLBACK
                        else -> EndDecision.NONE
                    }
                }
                DetectionSource.LOOP_DETECT -> {
                    if (scrollOnLoopReset && postSwipeSettled) EndDecision.SCROLL_NOW_LOOP else EndDecision.NONE
                }
                DetectionSource.NONE,
                DetectionSource.SMART_FALLBACK,
                -> {
                    if (currentVideoWatchMs >= fallbackMs) EndDecision.SCROLL_NOW_FALLBACK else EndDecision.NONE
                }
            }
        }

        internal fun isLikelyLoopWrap(
            previousPosMs: Long,
            currentPosMs: Long,
            totalMs: Long,
        ): Boolean {
            if (previousPosMs < 0L || totalMs < 2_500L) return false
            val nearEndThreshold = (totalMs - 1_500L).coerceAtLeast((totalMs * 0.92f).toLong())
            return previousPosMs >= nearEndThreshold && currentPosMs <= 1_500L
        }

        internal fun isLikelySeekJump(
            previousPosMs: Long,
            currentPosMs: Long,
            elapsedWallMs: Long,
            playbackSpeed: Float,
        ): Boolean {
            if (previousPosMs < 0L || elapsedWallMs <= 0L) return false
            val deltaPos = currentPosMs - previousPosMs
            // Any backward jump larger than 1.5s is a manual rewind/scrub
            if (deltaPos <= -1_500L) return true
            // Any forward jump much faster than expected at current playback speed is a manual skip
            val expectedMaxForward = (elapsedWallMs * playbackSpeed.coerceIn(0.25f, 4.0f)).toLong() + 2_500L
            return deltaPos > expectedMaxForward
        }

        internal fun parseTimeToMs(value: String): Long {
            val parts = value.trim().split(':')
            return when (parts.size) {
                2 -> {
                    val minutes = parts[0].toLongOrNull() ?: return 0L
                    val seconds = parts[1].toLongOrNull() ?: return 0L
                    if (seconds !in 0L..59L) return 0L
                    (minutes * 60L + seconds) * 1_000L
                }
                3 -> {
                    val hours = parts[0].toLongOrNull() ?: return 0L
                    val minutes = parts[1].toLongOrNull() ?: return 0L
                    val seconds = parts[2].toLongOrNull() ?: return 0L
                    if (minutes !in 0L..59L || seconds !in 0L..59L) return 0L
                    (hours * 3600L + minutes * 60L + seconds) * 1_000L
                }
                else -> 0L
            }
        }

        /**
         * Pairs two standalone timestamps ONLY when they lie on roughly the same
         * horizontal row (within 36px vertically) so unrelated caption/comment times
         * like "10:30" are never mistakenly treated as video duration.
         */
        internal fun pairAlignedTimestamps(items: List<TimedBounds>): Pair<Long, Long>? {
            if (items.size < 2) return null
            for (i in items.indices) {
                for (j in i + 1 until items.size) {
                    val a = items[i]
                    val b = items[j]
                    if (abs(a.centerY - b.centerY) <= 36) {
                        val posMs = minOf(a.timeMs, b.timeMs)
                        val totalMs = maxOf(a.timeMs, b.timeMs)
                        if (totalMs in 3_000L..300_000L && totalMs > posMs) {
                            return posMs to totalMs
                        }
                    }
                }
            }
            return null
        }
    }
}
