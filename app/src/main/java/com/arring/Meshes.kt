package com.arring

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sign
import kotlin.math.sin

class MeshBuilder {
    private val data = ArrayList<Float>()

    fun vertex(position: Vec3, normal: Vec3) {
        data += listOf(position.x, position.y, position.z, normal.x, normal.y, normal.z)
    }

    fun grid(rows: Int, columns: Int, at: (Int, Int) -> Pair<Vec3, Vec3>) {
        for (row in 0 until rows) {
            for (column in 0 until columns) {
                val corners = listOf(
                    at(row, column), at(row + 1, column), at(row + 1, column + 1),
                    at(row, column), at(row + 1, column + 1), at(row, column + 1),
                )
                for ((position, normal) in corners) vertex(position, normal)
            }
        }
    }

    fun build() = data.toFloatArray()
}

private fun turn(step: Int, steps: Int) = 2f * PI.toFloat() * step / steps

object RingDesign {
    private const val BAND_HALF_THICKNESS = 0.07f
    private const val BAND_HALF_WIDTH = 0.3675f
    private const val BAND_SQUARENESS = 0.85f

    fun band(): FloatArray = MeshBuilder().apply { band() }.build()

    private fun MeshBuilder.band() {
        val segments = 96
        val profileSteps = 24
        grid(segments, profileSteps) { segment, step ->
            val around = turn(segment, segments)
            val angle = turn(step, profileSteps)
            val outward = cos(angle).let { sign(it) * abs(it).pow(BAND_SQUARENESS) }
            val along = sin(angle).let { sign(it) * abs(it).pow(BAND_SQUARENESS) }
            val power = 2f / BAND_SQUARENESS - 1f
            val normalOut = sign(outward) * abs(outward).pow(power) / BAND_HALF_THICKNESS
            val normalAlong = sign(along) * abs(along).pow(power) / BAND_HALF_WIDTH
            val radius = 1f + BAND_HALF_THICKNESS * (1f + outward)
            Vec3(radius * cos(around), BAND_HALF_WIDTH * along, radius * sin(around)) to
                Vec3(normalOut * cos(around), normalAlong, normalOut * sin(around)).normalized()
        }
    }
}

object FingerShape {
    fun cylinder(): FloatArray = MeshBuilder().apply {
        grid(32, 1) { segment, end ->
            val around = turn(segment, 32)
            val side = Vec3(cos(around), 0f, sin(around))
            side + Vec3(0f, end.toFloat(), 0f) to side
        }
    }.build()

    fun sphere(): FloatArray = MeshBuilder().apply {
        grid(24, 12) { segment, step ->
            val around = turn(segment, 24)
            val polar = PI.toFloat() * step / 12
            val point = Vec3(sin(polar) * cos(around), cos(polar), sin(polar) * sin(around))
            point to point
        }
    }.build()
}
