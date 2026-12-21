package com.example

import com.example.data.EasingProfile
import com.example.data.TikTokPackages
import com.example.service.ScrollGestureEngine
import com.example.service.VideoDurationDetector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TikScrollLogicTest {

    @Test
    fun parseTimeToMs_handlesValidAndInvalidFormats() {
        assertEquals(15_000L, VideoDurationDetector.parseTimeToMs("00:15"))
        assertEquals(75_000L, VideoDurationDetector.parseTimeToMs("1:15"))
        assertEquals(3_661_000L, VideoDurationDetector.parseTimeToMs("1:01:01"))
        assertEquals(0L, VideoDurationDetector.parseTimeToMs("12:99"))
        assertEquals(0L, VideoDurationDetector.parseTimeToMs("invalid"))
    }

    @Test
    fun pairAlignedTimestamps_pairsSameRowAndRejectsUnrelatedCaptions() {
        val unrelated = listOf(
            VideoDurationDetector.TimedBounds(timeMs = 12_000L, centerY = 1800, centerX = 120),
            VideoDurationDetector.TimedBounds(timeMs = 180_000L, centerY = 900, centerX = 240),
        )
        assertNull(VideoDurationDetector.pairAlignedTimestamps(unrelated))

        val aligned = listOf(
            VideoDurationDetector.TimedBounds(timeMs = 180_000L, centerY = 900, centerX = 240),
            VideoDurationDetector.TimedBounds(timeMs = 12_000L, centerY = 1810, centerX = 100),
            VideoDurationDetector.TimedBounds(timeMs = 45_000L, centerY = 1825, centerX = 950),
        )
        assertEquals(12_000L to 45_000L, VideoDurationDetector.pairAlignedTimestamps(aligned))
    }

    @Test
    fun parseTimePair_parsesCommonFormats() {
        val detector = VideoDurationDetector()
        assertEquals(12_000L to 45_000L, detector.parseTimePair("00:12 / 00:45"))
        assertEquals(8_000L to 30_000L, detector.parseTimePair("8 dari 30 detik"))
        assertEquals(5_000L to 20_000L, detector.parseTimePair("5 of 20 sec"))
        assertNull(detector.parseTimePair("50:00 / 10:00"))
        assertNull(detector.parseTimePair("promo 50%"))
    }

    @Test
    fun tikTokPackages_matchesOfficialPackagesAndExcludesHelpers() {
        assertTrue(TikTokPackages.isTikTok("com.zhiliaoapp.musically"))
        assertTrue(TikTokPackages.isTikTok("com.ss.android.ugc.trill"))
        assertTrue(TikTokPackages.isTikTok("com.zhiliaoapp.musically.go"))
        assertFalse(TikTokPackages.isTikTok("com.aistudio.tikscroll.kvnrtx"))
        assertFalse(TikTokPackages.isTikTok("com.example.tiktokdownloader"))
        assertFalse(TikTokPackages.isTikTok("com.android.systemui"))
    }

    @Test
    fun applyEasing_clampsAndPreservesEndpoints() {
        for (profile in EasingProfile.entries) {
            assertEquals(0f, ScrollGestureEngine.applyEasing(-0.5f, profile), 0.0001f)
            assertEquals(0f, ScrollGestureEngine.applyEasing(0f, profile), 0.0001f)
            assertEquals(1f, ScrollGestureEngine.applyEasing(1f, profile), 0.0001f)
            assertEquals(1f, ScrollGestureEngine.applyEasing(1.5f, profile), 0.0001f)
        }
        assertEquals(0.5f, ScrollGestureEngine.applyEasing(0.5f, EasingProfile.ULTRA_SMOOTH), 0.0001f)
        assertEquals(0.5f, ScrollGestureEngine.applyEasing(0.5f, EasingProfile.SNAPPY), 0.0001f)
    }

    @Test
    fun computeWallClockRemainingMs_adaptsToPlaybackSpeed() {
        assertEquals(20_000L, VideoDurationDetector.computeWallClockRemainingMs(60_000L, 40_000L, 1.0f))
        assertEquals(10_000L, VideoDurationDetector.computeWallClockRemainingMs(60_000L, 40_000L, 2.0f))
        assertEquals(13_333L, VideoDurationDetector.computeWallClockRemainingMs(60_000L, 40_000L, 1.5f))
        assertEquals(40_000L, VideoDurationDetector.computeWallClockRemainingMs(60_000L, 40_000L, 0.5f))
    }

    @Test
    fun loopWrap_distinguishesEndWrapFromManualRewind() {
        // Real loop: near end of 30s video jumping back to 0.5s
        assertTrue(VideoDurationDetector.isLikelyLoopWrap(previousPosMs = 28_500L, currentPosMs = 500L, totalMs = 30_000L))
        // Manual rewind from middle (15s) back to 1s must NOT trigger loop
        assertFalse(VideoDurationDetector.isLikelyLoopWrap(previousPosMs = 15_000L, currentPosMs = 1_000L, totalMs = 30_000L))
        // Manual rewind from near end (28.5s) back to 6s must NOT trigger loop
        assertFalse(VideoDurationDetector.isLikelyLoopWrap(previousPosMs = 28_500L, currentPosMs = 6_000L, totalMs = 30_000L))
    }

    @Test
    fun seekJump_detectsForwardSkipAndBackwardScrubOnly() {
        // Normal playback: 1s elapsed at 1x speed
        assertFalse(VideoDurationDetector.isLikelySeekJump(10_000L, 11_000L, 1_000L, 1.0f))
        // Fast playback at 2x speed: 1s elapsed, +2s video progress
        assertFalse(VideoDurationDetector.isLikelySeekJump(10_000L, 12_000L, 1_000L, 2.0f))
        // Forward scrub/skip: jumped +15s in 1s wall time
        assertTrue(VideoDurationDetector.isLikelySeekJump(10_000L, 25_000L, 1_000L, 1.0f))
        // Backward scrub/rewind: jumped from 30s to 12s
        assertTrue(VideoDurationDetector.isLikelySeekJump(30_000L, 12_000L, 1_000L, 1.0f))
    }

    @Test
    fun loopWrap_rejectsEarlyGlitchAt85Percent() {
        // Rewind/glitch from 85% (25.5s of 30s) must NOT trigger loop wrap
        assertFalse(VideoDurationDetector.isLikelyLoopWrap(previousPosMs = 25_500L, currentPosMs = 1_000L, totalMs = 30_000L))
    }

    @Test
    fun evaluateEndOfVideoScroll_neverCutsOffExactVideoEarly() {
        // 60s video at 96% (2.4s left) MUST NOT scroll early
        assertEquals(
            VideoDurationDetector.EndDecision.NONE,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.MEDIA_SESSION,
                detectedDurationMs = 60_000L,
                progressFraction = 0.96f,
                remainingMs = 2_400L,
                endBufferMs = 350,
                currentVideoWatchMs = 57_600L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
        // Even with stale saved endBufferMs=350, waitForFullVideoEnd=true ignores it at 250ms remaining
        assertEquals(
            VideoDurationDetector.EndDecision.NONE,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.MEDIA_SESSION,
                detectedDurationMs = 60_000L,
                progressFraction = 0.996f,
                remainingMs = 250L,
                endBufferMs = 350,
                currentVideoWatchMs = 59_750L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
        // Only waits finish grace once remainingMs hits 0
        assertEquals(
            VideoDurationDetector.EndDecision.WAIT_CONFIRM_END,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.MEDIA_SESSION,
                detectedDurationMs = 60_000L,
                progressFraction = 1.0f,
                remainingMs = 0L,
                endBufferMs = 350,
                currentVideoWatchMs = 60_000L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
    }

    @Test
    fun evaluateEndOfVideoScroll_protectsActiveSeekBarFromFallbackAndNoisyEstimate() {
        // Active SeekBar at 45% must NOT be cut off when watch time exceeds 15s fallback
        assertEquals(
            VideoDurationDetector.EndDecision.NONE,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.SEEKBAR_RANGE,
                detectedDurationMs = 0L,
                progressFraction = 0.45f,
                remainingMs = 0L,
                endBufferMs = 0,
                currentVideoWatchMs = 20_000L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
        // Frozen SeekBar at 0% (photo slideshow) still falls back safely after fallbackMs
        assertEquals(
            VideoDurationDetector.EndDecision.SCROLL_NOW_FALLBACK,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.SEEKBAR_RANGE,
                detectedDurationMs = 0L,
                progressFraction = 0.0f,
                remainingMs = 0L,
                endBufferMs = 0,
                currentVideoWatchMs = 16_000L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
        // Noisy ESTIMATED_PROGRESS reporting remainingMs=0 at 75% MUST NOT scroll early
        assertEquals(
            VideoDurationDetector.EndDecision.NONE,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.ESTIMATED_PROGRESS,
                detectedDurationMs = 30_000L,
                progressFraction = 0.75f,
                remainingMs = 0L,
                endBufferMs = 0,
                currentVideoWatchMs = 22_000L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
        // ESTIMATED_PROGRESS at 99.4% enters finish grace
        assertEquals(
            VideoDurationDetector.EndDecision.WAIT_CONFIRM_END,
            VideoDurationDetector.evaluateEndOfVideoScroll(
                autoDetectDuration = true,
                waitForFullVideoEnd = true,
                scrollOnLoopReset = true,
                source = com.example.data.DetectionSource.ESTIMATED_PROGRESS,
                detectedDurationMs = 30_000L,
                progressFraction = 0.994f,
                remainingMs = 0L,
                endBufferMs = 0,
                currentVideoWatchMs = 30_000L,
                fallbackMs = 15_000L,
                maxWaitMs = 120_000L,
                loopDetected = false,
                postSwipeSettled = true,
            ),
        )
    }
}
