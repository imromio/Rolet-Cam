package com.example.ui.components

import android.content.Context
import android.view.OrientationEventListener
import android.view.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner

/**
 * Pure orientation state describing how the physical phone is currently held.
 */
data class DeviceOrientationState(
    val targetSurfaceRotation: Int = Surface.ROTATION_0,
    val sensorUiDegrees: Float = 0f,
)

/**
 * Maps Android OrientationEventListener degrees (0..359 CW from portrait) to CameraX
 * targetRotation (Surface.ROTATION_*). Includes hysteresis when currentRotation is supplied
 * so slight tilts near 45°/135°/225°/315° don't flicker.
 */
fun sensorDegreesToSurfaceRotation(
    orientationDegrees: Int,
    currentRotation: Int = Surface.ROTATION_0,
): Int {
    if (orientationDegrees == OrientationEventListener.ORIENTATION_UNKNOWN) {
        return currentRotation
    }
    val d = ((orientationDegrees % 360) + 360) % 360
    // Hysteresis: require crossing past ±10° past the 45° midpoint before switching away
    val margin = 10
    return when (currentRotation) {
        Surface.ROTATION_0 -> when {
            d in (45 + margin) until (135 - margin) -> Surface.ROTATION_270
            d in (135 + margin) until (225 - margin) -> Surface.ROTATION_180
            d in (225 + margin) until (315 - margin) -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        Surface.ROTATION_270 -> when {
            d in (45 - margin) until (135 + margin) -> Surface.ROTATION_270
            d in (135 + margin) until 225 -> Surface.ROTATION_180
            d in 225 until 315 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        Surface.ROTATION_180 -> when {
            d in (135 - margin) until (225 + margin) -> Surface.ROTATION_180
            d in 45 until (135 - margin) -> Surface.ROTATION_270
            d in (225 + margin) until 315 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
        Surface.ROTATION_90 -> when {
            d in (225 - margin) until (315 + margin) -> Surface.ROTATION_90
            d in 45 until 135 -> Surface.ROTATION_270
            d in 135 until (225 - margin) -> Surface.ROTATION_180
            else -> Surface.ROTATION_0
        }
        else -> when (d) {
            in 45 until 135 -> Surface.ROTATION_270
            in 135 until 225 -> Surface.ROTATION_180
            in 225 until 315 -> Surface.ROTATION_90
            else -> Surface.ROTATION_0
        }
    }
}

/**
 * Signed UI rotation (degrees) needed to render an element upright relative to the physical
 * horizon when the Activity itself is locked in natural portrait orientation.
 */
fun surfaceRotationToUiDegrees(surfaceRotation: Int): Float = when (surfaceRotation) {
    Surface.ROTATION_90 -> 90f
    Surface.ROTATION_180 -> 180f
    Surface.ROTATION_270 -> -90f
    else -> 0f
}

/**
 * Normalizes any angle difference into [-180f, 180f] so icon animations take the shortest arc.
 */
fun normalizeAngle180(degrees: Float): Float {
    var result = degrees % 360f
    if (result > 180f) result -= 360f
    if (result <= -180f) result += 360f
    return result
}

/**
 * Computes the extra Compose rotation needed to keep controls and the live GPS geotag card
 * upright relative to the user — whether Android system auto-rotate is ON or OFF.
 */
fun computeRelativeUiRotation(
    targetSurfaceRotation: Int,
    displaySurfaceRotation: Int,
): Float {
    val sensorUi = surfaceRotationToUiDegrees(targetSurfaceRotation)
    val displayUi = surfaceRotationToUiDegrees(displaySurfaceRotation)
    return normalizeAngle180(sensorUi - displayUi)
}

@Composable
fun rememberDeviceOrientationState(context: Context): DeviceOrientationState {
    var targetRotation by remember { mutableIntStateOf(Surface.ROTATION_0) }
    val lifecycleOwner = LocalLifecycleOwner.current

    DisposableEffect(context, lifecycleOwner) {
        val listener = object : OrientationEventListener(context) {
            override fun onOrientationChanged(orientation: Int) {
                val next = sensorDegreesToSurfaceRotation(orientation, targetRotation)
                if (next != targetRotation) {
                    targetRotation = next
                }
            }
        }
        val canDetect = listener.canDetectOrientation()
        if (canDetect && lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)) {
            listener.enable()
        }
        val observer = LifecycleEventObserver { _, event ->
            if (!canDetect) return@LifecycleEventObserver
            when (event) {
                Lifecycle.Event.ON_START -> listener.enable()
                Lifecycle.Event.ON_STOP -> listener.disable()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            listener.disable()
        }
    }

    return DeviceOrientationState(
        targetSurfaceRotation = targetRotation,
        sensorUiDegrees = surfaceRotationToUiDegrees(targetRotation),
    )
}
