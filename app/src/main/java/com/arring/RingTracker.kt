package com.arring

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

class RingPose(
    val center: Vec3,
    val axis: Vec3,
    val up: Vec3,
    val radius: Float,
    val bones: List<Bone>,
)

class RingTracker {
    private val palmFilter = OneEuroFilter(minCutoff = 1f, beta = 40f, speedFloor = 0.03f)
    private val jointFilter = OneEuroFilter(minCutoff = 1.2f, beta = 12f, speedFloor = 0.02f)
    private val upFilter = OneEuroFilter(minCutoff = 0.4f, beta = 1.5f, speedFloor = 0.15f)
    private val radiusFilter = OneEuroFilter(minCutoff = 0.3f, beta = 3f, speedFloor = 0.02f)
    private var lastTimeMs = 0L

    fun reset() {
        palmFilter.reset()
        jointFilter.reset()
        upFilter.reset()
        radiusFilter.reset()
    }

    fun track(image: List<Vec3>, world: List<Vec3>, looksLikeRightHand: Boolean, imageHeight: Int, timeMs: Long): RingPose? {
        val scale = pixelsPerMeter(image, world) ?: return null
        val rawJoints = image.indices.map {
            Vec3(image[it].x, image[it].y, (world[it].z - world[RING_MCP].z) * scale)
        }
        val rawBone = rawJoints[RING_PIP] - rawJoints[RING_MCP]
        if (rawBone.length < 1f) return null

        val across = (world[MIDDLE_MCP] + world[RING_MCP]) * 0.5f - world[INDEX_MCP]
        val palmSide = rawBone.normalized().cross(across)
        val rawUp = (if (looksLikeRightHand) palmSide * -1f else palmSide)
            .perpendicularTo(rawBone.normalized()) ?: return null

        val rawRadius = FINGER_RADIUS_METERS * scale

        val dt = ((timeMs - lastTimeMs) / 1000f).coerceIn(0.001f, 0.2f)
        lastTimeMs = timeMs
        val size = imageHeight.toFloat()
        val rawPalm = PALM.fold(Vec3(0f, 0f, 0f)) { sum, i -> sum + image[i] } * (1f / PALM.size)
        val palm = palmFilter.filter(floatArrayOf(rawPalm.x / size, rawPalm.y / size), dt)
            .let { Vec3(it[0], it[1], 0f) }
        val offsets = jointFilter.filter(
            rawJoints.flatMap { joint -> ((joint - rawPalm) * (1f / size)).let { listOf(it.x, it.y, it.z) } }
                .toFloatArray(),
            dt,
        )
        val joints = List(rawJoints.size) {
            (palm + Vec3(offsets[it * 3], offsets[it * 3 + 1], offsets[it * 3 + 2])) * size
        }
        val up = upFilter.filter(floatArrayOf(rawUp.x, rawUp.y, rawUp.z), dt)
        val radius = radiusFilter.filter(floatArrayOf(rawRadius / size), dt)[0] * size

        val bone = joints[RING_PIP] - joints[RING_MCP]
        if (bone.length < 1f) return null
        val axis = bone.normalized()
        return RingPose(
            center = joints[RING_MCP] + bone * POSITION_ALONG_BONE,
            axis = axis,
            up = faceCamera(
                Vec3(up[0], up[1], up[2]).perpendicularTo(axis) ?: rawUp.perpendicularTo(axis) ?: return null,
                axis,
            ),
            radius = radius,
            bones = HandShape.bones(joints, radius),
        )
    }

    private fun faceCamera(up: Vec3, axis: Vec3): Vec3 {
        val toCamera = Vec3(0f, 0f, 1f).perpendicularTo(axis) ?: return up
        val side = axis.cross(toCamera)
        val roll = atan2(up.dot(side), up.dot(toCamera))
        val t = ((abs(roll) - 0.35f) / 1.4f).coerceIn(0f, 1f)
        val eased = roll * (0.45f + 0.55f * t * t * (3f - 2f * t))
        return toCamera * cos(eased) + side * sin(eased)
    }

    private fun pixelsPerMeter(image: List<Vec3>, world: List<Vec3>): Float? {
        var imageSum = 0f
        var worldSum = 0f
        for ((i, j) in FINGER_BONES) {
            val a = image[i] - image[j]
            val b = world[i] - world[j]
            imageSum += a.x * a.x + a.y * a.y
            worldSum += b.x * b.x + b.y * b.y
        }
        return if (worldSum < 1e-8f || imageSum < 1f) null else sqrt(imageSum / worldSum)
    }

    private companion object {
        const val POSITION_ALONG_BONE = 0.68f
        const val FINGER_RADIUS_METERS = 0.0071f
        const val INDEX_MCP = 5
        const val MIDDLE_MCP = 9
        const val RING_MCP = 13
        const val RING_PIP = 14
        const val PINKY_MCP = 17
        val PALM = listOf(0, 5, 9, 13, 17)
        val FINGER_BONES = listOf(5, 9, 13, 17).flatMap { listOf(it to it + 1, it + 1 to it + 2, it + 2 to it + 3) }
    }
}
