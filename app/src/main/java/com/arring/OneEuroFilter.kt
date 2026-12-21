package com.arring

import kotlin.math.PI
import kotlin.math.sqrt

class OneEuroFilter(private val minCutoff: Float, private val beta: Float, private val speedFloor: Float) {
    private var value: FloatArray? = null
    private var speed = FloatArray(0)

    fun reset() {
        value = null
    }

    fun filter(input: FloatArray, dt: Float): FloatArray {
        val previous = value
        if (previous == null) {
            speed = FloatArray(input.size)
            return input.copyOf().also { value = it }
        }
        val speedAlpha = alpha(1f, dt)
        var squared = 0f
        for (i in input.indices) {
            speed[i] += speedAlpha * ((input[i] - previous[i]) / dt - speed[i])
            squared += speed[i] * speed[i]
        }
        val valueAlpha = alpha(minCutoff + beta * (sqrt(squared / input.size) - speedFloor).coerceAtLeast(0f), dt)
        return FloatArray(input.size) { previous[it] + valueAlpha * (input[it] - previous[it]) }
            .also { value = it }
    }

    private fun alpha(cutoff: Float, dt: Float): Float {
        val k = 2f * PI.toFloat() * cutoff * dt
        return k / (k + 1f)
    }
}
