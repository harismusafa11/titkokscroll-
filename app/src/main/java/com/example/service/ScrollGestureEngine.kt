package com.example.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.os.Build
import android.view.WindowManager
import com.example.data.EasingProfile
import kotlin.math.pow
import kotlin.random.Random

/**
 * Dispatches human-like curved swipe and double-tap gestures via AccessibilityService
 * using cubic bezier easing profiles so video transitions feel completely smooth.
 */
class ScrollGestureEngine(private val service: AccessibilityService) {

    private fun screenSize(): Pair<Float, Float> {
        val wm = service.getSystemService(WindowManager::class.java)
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && wm != null) {
            val bounds = wm.currentWindowMetrics.bounds
            bounds.width().toFloat() to bounds.height().toFloat()
        } else {
            val dm = service.resources.displayMetrics
            dm.widthPixels.toFloat() to dm.heightPixels.toFloat()
        }
    }

    fun performSwipeUp(
        durationMs: Long,
        distancePercent: Int,
        easing: EasingProfile,
        naturalJitter: Boolean,
        onComplete: ((Boolean) -> Unit)? = null,
    ) {
        val (w, h) = screenSize()
        if (w <= 0f || h <= 0f) {
            onComplete?.invoke(false)
            return
        }
        val ratio = (distancePercent.coerceIn(45, 86)) / 100f
        val startY = h * (0.5f + ratio / 2f).coerceAtMost(0.88f)
        val endY = h * (0.5f - ratio / 2f).coerceAtLeast(0.12f)
        val centerX = w * 0.50f
        val jitterX = if (naturalJitter) Random.nextFloat() * 34f - 17f else 0f
        val driftX = if (naturalJitter) Random.nextFloat() * 26f - 13f else 0f

        val path = buildSmoothPath(
            startX = centerX + jitterX,
            startY = startY,
            endX = centerX + jitterX + driftX,
            endY = endY,
            easing = easing,
        )
        dispatchPath(path, durationMs.coerceIn(160L, 900L), onComplete)
    }

    fun performSwipeDown(
        durationMs: Long,
        distancePercent: Int,
        easing: EasingProfile,
        naturalJitter: Boolean,
        onComplete: ((Boolean) -> Unit)? = null,
    ) {
        val (w, h) = screenSize()
        if (w <= 0f || h <= 0f) {
            onComplete?.invoke(false)
            return
        }
        val ratio = (distancePercent.coerceIn(45, 86)) / 100f
        val startY = h * (0.5f - ratio / 2f).coerceAtLeast(0.14f)
        val endY = h * (0.5f + ratio / 2f).coerceAtMost(0.86f)
        val centerX = w * 0.50f
        val jitterX = if (naturalJitter) Random.nextFloat() * 30f - 15f else 0f

        val path = buildSmoothPath(
            startX = centerX + jitterX,
            startY = startY,
            endX = centerX + jitterX,
            endY = endY,
            easing = easing,
        )
        dispatchPath(path, durationMs.coerceIn(160L, 900L), onComplete)
    }

    fun performDoubleTapLike(onComplete: ((Boolean) -> Unit)? = null) {
        val (w, h) = screenSize()
        if (w <= 0f || h <= 0f) {
            onComplete?.invoke(false)
            return
        }
        val tapX = w * (0.46f + Random.nextFloat() * 0.08f)
        val tapY = h * (0.44f + Random.nextFloat() * 0.08f)

        val tapPath1 = Path().apply { moveTo(tapX, tapY) }
        val tapPath2 = Path().apply { moveTo(tapX + 3f, tapY + 2f) }

        val stroke1 = GestureDescription.StrokeDescription(tapPath1, 0L, 45L)
        val stroke2 = GestureDescription.StrokeDescription(tapPath2, 110L, 45L)

        val gesture = GestureDescription.Builder()
            .addStroke(stroke1)
            .addStroke(stroke2)
            .build()

        val dispatched = runCatching {
            service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        onComplete?.invoke(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        onComplete?.invoke(false)
                    }
                },
                null,
            )
        }.getOrElse { false }
        if (!dispatched) {
            onComplete?.invoke(false)
        }
    }

    private fun buildSmoothPath(
        startX: Float,
        startY: Float,
        endX: Float,
        endY: Float,
        easing: EasingProfile,
    ): Path {
        val path = Path()
        val steps = 18
        path.moveTo(startX, startY)
        for (i in 1..steps) {
            val linearT = i.toFloat() / steps.toFloat()
            val easedT = applyEasing(linearT, easing)
            val x = startX + (endX - startX) * easedT
            val y = startY + (endY - startY) * easedT
            path.lineTo(x, y)
        }
        return path
    }

    private fun dispatchPath(
        path: Path,
        durationMs: Long,
        onComplete: ((Boolean) -> Unit)?,
    ) {
        val stroke = GestureDescription.StrokeDescription(path, 0L, durationMs)
        val gesture = GestureDescription.Builder()
            .addStroke(stroke)
            .build()

        val dispatched = runCatching {
            service.dispatchGesture(
                gesture,
                object : AccessibilityService.GestureResultCallback() {
                    override fun onCompleted(gestureDescription: GestureDescription?) {
                        onComplete?.invoke(true)
                    }

                    override fun onCancelled(gestureDescription: GestureDescription?) {
                        onComplete?.invoke(false)
                    }
                },
                null,
            )
        }.getOrElse { false }
        if (!dispatched) {
            onComplete?.invoke(false)
        }
    }

    companion object {
        fun applyEasing(t: Float, easing: EasingProfile): Float {
            val clamped = t.coerceIn(0f, 1f)
            return when (easing) {
                EasingProfile.ULTRA_SMOOTH -> {
                    if (clamped < 0.5f) {
                        4f * clamped * clamped * clamped
                    } else {
                        1f - (-2f * clamped + 2f).pow(3) / 2f
                    }
                }
                EasingProfile.BALANCED -> {
                    1f - (1f - clamped) * (1f - clamped)
                }
                EasingProfile.SNAPPY -> clamped
            }
        }
    }
}
