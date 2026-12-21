package com.example.service

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import kotlin.math.sqrt

/**
 * Battery-friendly shake detector using SENSOR_DELAY_NORMAL.
 * Registered only while auto-scroll is actively running.
 */
class ShakePauseDetector(
    context: Context,
    private val onShake: () -> Unit,
) : SensorEventListener {

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val accelerometer: Sensor? = sensorManager?.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)
    private var isRegistered = false
    private var lastShakeTimeMs = 0L
    private var firstPeakTimeMs = 0L
    private var thresholdG = 2.15f

    init {
        updateSensitivity(1.15f)
    }

    fun updateSensitivity(sensitivityMultiplier: Float) {
        // Higher multiplier = firmer shake needed (lower = more sensitive)
        thresholdG = 1.65f + (sensitivityMultiplier.coerceIn(0.6f, 1.8f) - 0.6f) * 1.15f
    }

    fun start() {
        if (isRegistered || sensorManager == null || accelerometer == null) return
        firstPeakTimeMs = 0L
        isRegistered = sensorManager.registerListener(
            this,
            accelerometer,
            SensorManager.SENSOR_DELAY_NORMAL,
        )
    }

    fun stop() {
        if (!isRegistered || sensorManager == null) return
        sensorManager.unregisterListener(this)
        isRegistered = false
        firstPeakTimeMs = 0L
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event?.sensor?.type != Sensor.TYPE_ACCELEROMETER) return
        val x = event.values[0] / SensorManager.GRAVITY_EARTH
        val y = event.values[1] / SensorManager.GRAVITY_EARTH
        val z = event.values[2] / SensorManager.GRAVITY_EARTH
        val gForce = sqrt(x * x + y * y + z * z)
        val now = System.currentTimeMillis()
        if (gForce < thresholdG || now - lastShakeTimeMs <= 1_200L) return

        if (firstPeakTimeMs == 0L || now - firstPeakTimeMs > 700L) {
            firstPeakTimeMs = now
        } else if (now - firstPeakTimeMs >= 120L) {
            firstPeakTimeMs = 0L
            lastShakeTimeMs = now
            onShake()
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
