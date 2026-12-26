package com.example.sensors

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.view.Display
import android.view.Surface
import com.example.engine.Quat
import com.example.engine.Vec3

class OrientationTracker(private val context: Context) : SensorEventListener {
    private val sensorManager = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val displayManager = context.getSystemService(DisplayManager::class.java)
    private val rotationSensor: Sensor? =
        sensorManager.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
            ?: sensorManager.getDefaultSensor(Sensor.TYPE_GAME_ROTATION_VECTOR)

    private val rotMatrix = FloatArray(9)
    private val remapped = FloatArray(9)

    @Volatile
    var isAvailable: Boolean = rotationSensor != null
        private set

    @Volatile
    var hasReading: Boolean = false
        private set

    @Volatile
    var currentSensorQuat: Quat = Quat.IDENTITY
        private set

    @Volatile
    private var yawOffsetRad: Float = 0f

    @Volatile
    private var pitchOffsetRad: Float = 0f

    private var baseSensorYawLocked: Boolean = false

    fun start() {
        val sensor = rotationSensor ?: return
        sensorManager.registerListener(this, sensor, SensorManager.SENSOR_DELAY_GAME)
    }

    fun stop() {
        sensorManager.unregisterListener(this)
    }

    fun applyTouchLook(deltaX: Float, deltaY: Float) {
        yawOffsetRad -= deltaX * 0.0042f
        pitchOffsetRad = (pitchOffsetRad - deltaY * 0.0036f).coerceIn(-1.1f, 1.1f)
    }

    fun recenter() {
        yawOffsetRad = 0f
        pitchOffsetRad = 0f
        baseSensorYawLocked = false
    }

    fun getCombinedQuaternion(): Quat {
        val touchQuat = Quat.fromEulerYXZ(pitchOffsetRad, yawOffsetRad, 0f)
        return if (hasReading) {
            (touchQuat * currentSensorQuat).normalized()
        } else {
            touchQuat
        }
    }

    override fun onSensorChanged(event: SensorEvent?) {
        if (event == null) return
        if (event.sensor.type != Sensor.TYPE_ROTATION_VECTOR &&
            event.sensor.type != Sensor.TYPE_GAME_ROTATION_VECTOR
        ) return

        SensorManager.getRotationMatrixFromVector(rotMatrix, event.values)
        val rotation = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        val (axisX, axisY) = when (rotation) {
            Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
            Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
            Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
            else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
        }
        SensorManager.remapCoordinateSystem(rotMatrix, axisX, axisY, remapped)

        val xAxis = Vec3(remapped[0], remapped[3], remapped[6]).normalized()
        val yAxis = Vec3(remapped[1], remapped[4], remapped[7]).normalized()
        val zAxis = Vec3(remapped[2], remapped[5], remapped[8]).normalized()
        val raw = Quat.fromBasis(xAxis, yAxis, zAxis)

        // When holding phone upright looking forward, rotate coordinate frame so camera faces -Z
        val uprightCorrection = Quat.fromAxisAngle(Vec3.RIGHT, (-Math.PI / 2.0).toFloat())
        val corrected = (raw * uprightCorrection).normalized()

        currentSensorQuat = if (!hasReading) {
            hasReading = true
            corrected
        } else {
            currentSensorQuat.slerp(corrected, 0.35f)
        }
    }

    override fun onAccuracyChanged(sensor: Sensor?, accuracy: Int) = Unit
}
