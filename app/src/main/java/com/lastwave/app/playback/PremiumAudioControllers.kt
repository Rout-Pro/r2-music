package com.lastwave.app.playback

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import com.lastwave.app.data.local.SettingsPreferences
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/**
 * Premium audio controllers (v2.6.2), both opt-in and off by default:
 *
 * - Head-tracking-like spatial: the rotation-vector sensor's azimuth,
 *   relative to where it was when enabled, pans the R2 spatial stage
 *   ([R2FxSettings.headPan]) so the sound field feels anchored while the
 *   phone turns. This is phone-motion tracking, not earbud head tracking;
 *   the Settings copy says so honestly. The sensor is registered only
 *   while the toggle is on, at UI delay, and unregistered on toggle off.
 * - Smart EQ auto: an [AudioDeviceCallback] watches the output route and
 *   switches the clarity profile (speaker / earbuds-wired / USB DAC)
 *   through the same preference the manual picker writes, so the native
 *   engine's existing settings collector applies it. No polling.
 */
object PremiumAudioControllers {

    @Volatile private var started = false

    fun start(context: Context, settings: SettingsPreferences, scope: CoroutineScope) {
        if (started) return
        started = true
        val appContext = context.applicationContext
        scope.launch {
            settings.settings
                .map { it.headTrackingSpatialEnabled }
                .distinctUntilChanged()
                .collect { enabled -> HeadTracking.setEnabled(appContext, enabled) }
        }
        scope.launch {
            settings.settings
                .map { it.smartEqAutoEnabled }
                .distinctUntilChanged()
                .collect { enabled -> SmartEq.setEnabled(appContext, settings, scope, enabled) }
        }
    }

    private object HeadTracking : SensorEventListener {
        private var sensorManager: SensorManager? = null
        private var baselineAzimuth: Float? = null
        private var smoothedPan = 0f

        @Synchronized
        fun setEnabled(context: Context, enabled: Boolean) {
            R2FxSettings.headTrackingEnabled = enabled
            if (!enabled) {
                sensorManager?.unregisterListener(this)
                sensorManager = null
                baselineAzimuth = null
                smoothedPan = 0f
                R2FxSettings.headPan = 0f
                return
            }
            if (sensorManager != null) return
            val manager = context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager
                ?: return
            val sensor = manager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR) ?: return
            sensorManager = manager
            baselineAzimuth = null
            manager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_UI)
        }

        override fun onSensorChanged(event: SensorEvent?) {
            if (event == null || event.sensor?.type != Sensor.TYPE_ROTATION_VECTOR) return
            val rotation = FloatArray(9)
            SensorManager.getRotationMatrixFromVector(rotation, event.values)
            val orientation = FloatArray(3)
            SensorManager.getOrientation(rotation, orientation)
            val azimuth = orientation[0]
            val baseline = baselineAzimuth ?: azimuth.also { baselineAzimuth = it }
            var delta = azimuth - baseline
            // Wrap to -PI..PI so crossing north does not slam the pan.
            while (delta > Math.PI) delta -= (2 * Math.PI).toFloat()
            while (delta < -Math.PI) delta += (2 * Math.PI).toFloat()
            // ~60 degrees of turn = full pan, counter to the turn so the
            // stage feels anchored in the room.
            val target = (-delta / 1.05f).coerceIn(-1f, 1f)
            smoothedPan += (target - smoothedPan) * 0.18f
            R2FxSettings.headPan = smoothedPan
        }

        override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
    }

    private object SmartEq {
        private var callback: AudioDeviceCallback? = null
        @Volatile private var lastPreset = -1

        @Synchronized
        fun setEnabled(
            context: Context,
            settings: SettingsPreferences,
            scope: CoroutineScope,
            enabled: Boolean,
        ) {
            val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
                ?: return
            if (!enabled) {
                callback?.let { audioManager.unregisterAudioDeviceCallback(it) }
                callback = null
                lastPreset = -1
                return
            }
            if (callback != null) return
            fun applyRoute() {
                val preset = presetForRoute(audioManager)
                if (preset == lastPreset) return
                lastPreset = preset
                scope.launch { runCatching { settings.setClarityPreset(preset) } }
            }
            val deviceCallback = object : AudioDeviceCallback() {
                override fun onAudioDevicesAdded(addedDevices: Array<out AudioDeviceInfo>?) =
                    applyRoute()

                override fun onAudioDevicesRemoved(removedDevices: Array<out AudioDeviceInfo>?) =
                    applyRoute()
            }
            callback = deviceCallback
            audioManager.registerAudioDeviceCallback(
                deviceCallback,
                Handler(Looper.getMainLooper()),
            )
            applyRoute()
        }

        /** ClarityPresets indices: 1 Speaker, 2 Headphone, 3 DAC. */
        private fun presetForRoute(audioManager: AudioManager): Int {
            val outputs = runCatching {
                audioManager.getDevices(AudioManager.GET_DEVICES_OUTPUTS).toList()
            }.getOrDefault(emptyList())
            val types = outputs.map { it.type }
            return when {
                types.any { it == AudioDeviceInfo.TYPE_USB_DEVICE ||
                    it == AudioDeviceInfo.TYPE_USB_HEADSET ||
                    it == AudioDeviceInfo.TYPE_USB_ACCESSORY } -> 3
                types.any { it == AudioDeviceInfo.TYPE_BLUETOOTH_A2DP ||
                    it == AudioDeviceInfo.TYPE_BLE_HEADSET ||
                    it == AudioDeviceInfo.TYPE_BLE_SPEAKER ||
                    it == AudioDeviceInfo.TYPE_WIRED_HEADPHONES ||
                    it == AudioDeviceInfo.TYPE_WIRED_HEADSET } -> 2
                else -> 1
            }
        }
    }
}
