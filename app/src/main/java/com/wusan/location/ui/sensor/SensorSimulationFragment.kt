package com.wusan.location.ui.sensor

import android.os.Bundle
import android.os.SystemClock
import android.view.View
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.lifecycle.lifecycleScope
import com.wusan.location.R
import com.wusan.location.databinding.FragmentSensorSimulationBinding
import com.wusan.location.ui.sensor.SensorSimulation.Scene
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class SensorSimulationFragment : Fragment(R.layout.fragment_sensor_simulation) {
    private var binding: FragmentSensorSimulationBinding? = null
    private var scene = Scene.STILL
    private var shakeAmplitude = SensorSimulation.DEFAULT_SHAKE_AMPLITUDE
    private var turnRate = SensorSimulation.DEFAULT_TURN_RATE
    private var elapsedBeforeStart = 0L
    private var startedAt: Long? = null
    private var playback: Job? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        scene = Scene.entries.firstOrNull { it.name == savedInstanceState?.getString(STATE_SCENE) }
            ?: Scene.STILL
        elapsedBeforeStart = savedInstanceState?.getLong(STATE_ELAPSED) ?: 0L
        shakeAmplitude = savedInstanceState?.getFloat(
            STATE_SHAKE_AMPLITUDE, SensorSimulation.DEFAULT_SHAKE_AMPLITUDE,
        ) ?: SensorSimulation.DEFAULT_SHAKE_AMPLITUDE
        turnRate = savedInstanceState?.getFloat(
            STATE_TURN_RATE, SensorSimulation.DEFAULT_TURN_RATE,
        ) ?: SensorSimulation.DEFAULT_TURN_RATE
    }

    override fun onViewCreated(view: View, savedInstanceState: Bundle?) {
        val ui = FragmentSensorSimulationBinding.bind(view)
        binding = ui
        ui.sensorSceneGroup.check(when (scene) {
            Scene.STILL -> R.id.sensor_scene_still
            Scene.SHAKE -> R.id.sensor_scene_shake
            Scene.TURN -> R.id.sensor_scene_turn
        })
        ui.sensorSceneGroup.setOnCheckedChangeListener { _, checkedId ->
            val next = when (checkedId) {
                R.id.sensor_scene_still -> Scene.STILL
                R.id.sensor_scene_shake -> Scene.SHAKE
                R.id.sensor_scene_turn -> Scene.TURN
                else -> return@setOnCheckedChangeListener
            }
            if (scene != next) {
                scene = next
                reset()
            }
        }
        ui.sensorPlayback.setOnClickListener {
            if (startedAt == null) startPlayback() else pausePlayback()
        }
        ui.sensorReset.setOnClickListener { reset() }
        ui.sensorShakeAmplitude.value = shakeAmplitude
        ui.sensorShakeAmplitude.setLabelFormatter {
            getString(R.string.sensor_simulation_shake_amplitude, it)
        }
        ui.sensorShakeAmplitude.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                shakeAmplitude = value
                reset()
            }
        }
        ui.sensorTurnRate.value = turnRate
        ui.sensorTurnRate.setLabelFormatter {
            getString(R.string.sensor_simulation_turn_rate, it.toInt())
        }
        ui.sensorTurnRate.addOnChangeListener { _, value, fromUser ->
            if (fromUser) {
                turnRate = value
                reset()
            }
        }
        renderControls()
        render()
    }

    private fun elapsedMillis(): Long {
        val currentRun = startedAt?.let { SystemClock.elapsedRealtime() - it } ?: 0L
        return elapsedBeforeStart + currentRun
    }

    private fun startPlayback() {
        startedAt = SystemClock.elapsedRealtime()
        renderControls()
        playback = viewLifecycleOwner.lifecycleScope.launch {
            while (isActive) {
                render()
                delay(100L)
            }
        }
    }

    private fun pausePlayback() {
        elapsedBeforeStart = elapsedMillis()
        startedAt = null
        playback?.cancel()
        playback = null
        renderControls()
        render()
    }

    private fun reset() {
        elapsedBeforeStart = 0
        if (startedAt != null) startedAt = SystemClock.elapsedRealtime()
        renderControls()
        render()
    }

    private fun renderControls() {
        val ui = binding ?: return
        val running = startedAt != null
        ui.sensorShakeControls.isVisible = scene == Scene.SHAKE
        ui.sensorTurnControls.isVisible = scene == Scene.TURN
        ui.sensorShakeAmplitude.isEnabled = !running
        ui.sensorTurnRate.isEnabled = !running
        ui.sensorShakeLabel.text = getString(R.string.sensor_simulation_shake_amplitude, shakeAmplitude)
        ui.sensorTurnLabel.text = getString(R.string.sensor_simulation_turn_rate, turnRate.toInt())
        ui.sensorPlayback.setText(when {
            running -> R.string.sensor_simulation_pause
            elapsedBeforeStart > 0L -> R.string.sensor_simulation_resume
            else -> R.string.sensor_simulation_start
        })
    }

    private fun render() {
        val ui = binding ?: return
        val elapsed = elapsedMillis()
        val sample = SensorSimulation.sample(scene, elapsed, shakeAmplitude, turnRate)
        ui.sensorElapsed.text = getString(R.string.sensor_simulation_elapsed, elapsed / 1000.0)
        ui.sensorAccelerationValue.text = getString(
            R.string.sensor_simulation_axes, sample.accelerationX, sample.accelerationY, sample.accelerationZ,
        )
        ui.sensorAngularVelocityValue.text = getString(
            R.string.sensor_simulation_axes, 0.0, 0.0, sample.angularVelocityZ,
        )
        ui.sensorHeadingValue.text = getString(R.string.sensor_simulation_degrees, sample.headingDegrees)
    }

    override fun onStop() {
        pausePlayback()
        super.onStop()
    }

    override fun onSaveInstanceState(outState: Bundle) {
        outState.putString(STATE_SCENE, scene.name)
        outState.putLong(STATE_ELAPSED, elapsedMillis())
        outState.putFloat(STATE_SHAKE_AMPLITUDE, shakeAmplitude)
        outState.putFloat(STATE_TURN_RATE, turnRate)
        super.onSaveInstanceState(outState)
    }

    override fun onDestroyView() {
        binding = null
        super.onDestroyView()
    }

    private companion object {
        const val STATE_SCENE = "sensor_scene"
        const val STATE_ELAPSED = "sensor_elapsed_millis"
        const val STATE_SHAKE_AMPLITUDE = "sensor_shake_amplitude"
        const val STATE_TURN_RATE = "sensor_turn_rate"
    }
}
