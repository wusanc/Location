package com.wusan.location.ui.sensor

import kotlin.math.PI
import kotlin.math.sin

/** Samples use device coordinates with the phone flat and the screen facing up. */
internal object SensorSimulation {
    enum class Scene { STILL, SHAKE, TURN }

    data class Sample(
        val accelerationX: Double = 0.0,
        val accelerationY: Double = 0.0,
        val accelerationZ: Double = STANDARD_GRAVITY,
        val angularVelocityZ: Double = 0.0,
        val headingDegrees: Double = 0.0,
    )

    private const val STANDARD_GRAVITY = 9.80665
    private const val SHAKE_FREQUENCY_HZ = 2.0
    const val DEFAULT_SHAKE_AMPLITUDE = 4f
    const val DEFAULT_TURN_RATE = 30f

    fun sample(
        scene: Scene,
        elapsedMillis: Long,
        shakeAmplitude: Float,
        turnRate: Float,
    ): Sample {
        val seconds = elapsedMillis / 1000.0
        return when (scene) {
            Scene.STILL -> Sample()
            Scene.SHAKE -> Sample(
                accelerationX = shakeAmplitude * sin(2 * PI * SHAKE_FREQUENCY_HZ * seconds),
            )
            Scene.TURN -> Sample(
                // Device Z points out of the screen, so clockwise rotation is negative.
                angularVelocityZ = -turnRate * PI / 180.0,
                headingDegrees = (seconds * turnRate) % 360.0,
            )
        }
    }
}
