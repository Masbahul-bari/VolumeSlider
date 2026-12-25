package com.edgevolume.slider

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log

/**
 * Double-tap to wake. Apps get no touch events while the screen is off, but many phones have a
 * low-power "tap" sensor that the system uses for "Tap to check phone" (on Pixel:
 * com.google.sensor.single_touch). We listen to it ourselves while the screen is off and turn
 * the screen on only when two taps arrive close together.
 */
class TapWakeDetector(private val context: Context) {

    companion object {
        private const val TAG = "TapWake"
        private const val DOUBLE_TAP_WINDOW_MS = 700L

        /** Known vendor tap sensor types, best first. */
        private val TAP_SENSOR_TYPES = listOf(
            "com.google.sensor.single_touch",
            "com.google.sensor.double_touch",
            "android.sensor.double_tap",
            "com.samsung.sensor.double_tap",
        )

        fun findTapSensor(context: Context): Sensor? {
            val sm = context.getSystemService(SensorManager::class.java) ?: return null
            val all = sm.getSensorList(Sensor.TYPE_ALL)
            for (type in TAP_SENSOR_TYPES) {
                all.firstOrNull { it.stringType == type && it.isWakeUpSensor }?.let { return it }
            }
            return all.firstOrNull {
                it.isWakeUpSensor && it.name.contains("tap", ignoreCase = true)
            }
        }
    }

    private val sensorManager = context.getSystemService(SensorManager::class.java)
    private val power = context.getSystemService(PowerManager::class.java)
    private val sensor = findTapSensor(context)
    private val oneShot = sensor?.reportingMode == Sensor.REPORTING_MODE_ONE_SHOT
    private var listening = false
    private var lastTapTime = 0L

    private val triggerListener = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent) {
            onTap()
            // One-shot sensors disarm after each event; re-arm for the second tap.
            if (listening) sensorManager.requestTriggerSensor(this, sensor)
        }
    }

    private val eventListener = object : SensorEventListener {
        override fun onSensorChanged(event: SensorEvent) = onTap()
        override fun onAccuracyChanged(s: Sensor?, accuracy: Int) {}
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> startListening()
                Intent.ACTION_SCREEN_ON -> stopListening()
            }
        }
    }

    val isSupported: Boolean get() = sensor != null

    fun start() {
        if (sensor == null) {
            Log.w(TAG, "No tap sensor on this device; double-tap to wake unavailable")
            return
        }
        Log.i(TAG, "Using sensor '${sensor.name}' (${sensor.stringType}), oneShot=$oneShot")
        context.registerReceiver(
            screenReceiver,
            IntentFilter().apply {
                addAction(Intent.ACTION_SCREEN_OFF)
                addAction(Intent.ACTION_SCREEN_ON)
            }
        )
        if (!power.isInteractive) startListening()
    }

    fun stop() {
        if (sensor == null) return
        runCatching { context.unregisterReceiver(screenReceiver) }
        stopListening()
    }

    private fun startListening() {
        if (listening || sensor == null) return
        listening = true
        lastTapTime = 0L
        val ok = if (oneShot) sensorManager.requestTriggerSensor(triggerListener, sensor)
        else sensorManager.registerListener(eventListener, sensor, SensorManager.SENSOR_DELAY_NORMAL)
        Log.i(TAG, "Screen off: listening for taps (registered=$ok)")
    }

    private fun stopListening() {
        if (!listening) return
        listening = false
        if (oneShot) sensorManager.cancelTriggerSensor(triggerListener, sensor)
        else sensorManager.unregisterListener(eventListener)
    }

    private fun onTap() {
        val now = SystemClock.elapsedRealtime()
        val gap = now - lastTapTime
        Log.i(TAG, "Tap (gap=${if (lastTapTime == 0L) "-" else "${gap}ms"})")
        if (lastTapTime != 0L && gap < DOUBLE_TAP_WINDOW_MS) {
            lastTapTime = 0L
            wakeScreen()
        } else {
            lastTapTime = now
        }
    }

    @Suppress("DEPRECATION")
    private fun wakeScreen() {
        Log.i(TAG, "Double tap: waking screen")
        // FULL_WAKE_LOCK + ACQUIRE_CAUSES_WAKEUP is still the only app-level way to turn the
        // screen on; Android 14+ also requires the TURN_SCREEN_ON permission for it.
        power.newWakeLock(
            PowerManager.FULL_WAKE_LOCK or
                PowerManager.ACQUIRE_CAUSES_WAKEUP or
                PowerManager.ON_AFTER_RELEASE,
            "EdgeVolumeSlider:tapWake"
        ).acquire(1_000)
    }
}
