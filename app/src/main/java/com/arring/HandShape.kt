package com.arring

import kotlin.math.sqrt

class Bone(val from: Vec3, val to: Vec3, val radius: Float)

object HandShape {
    private const val SETBACK = 1.3f
    private val OTHER_BONES = listOf(
        Triple(0, 5, 1.15f), Triple(0, 9, 1.15f), Triple(0, 13, 1.15f), Triple(0, 17, 1.05f),
        Triple(5, 6, 1.05f), Triple(6, 7, 0.95f), Triple(7, 8, 0.85f),
        Triple(9, 10, 1.05f), Triple(10, 11, 0.95f), Triple(11, 12, 0.85f),
        Triple(17, 18, 0.9f), Triple(18, 19, 0.8f), Triple(19, 20, 0.72f),
        Triple(2, 3, 1.15f), Triple(3, 4, 1f),
    )

    fun bones(joints: List<Vec3>, radius: Float): List<Bone> {
        val setback = Vec3(0f, 0f, -SETBACK * radius)
        val base = joints[13] - (joints[14] - joints[13]) * 0.25f
        return listOf(
            Bone(base, joints[14], radius * 0.97f),
            Bone(joints[14], joints[15], radius * 0.91f),
            Bone(joints[15], joints[16], radius * 0.83f),
        ) + OTHER_BONES.map { (from, to, width) ->
            Bone(joints[from] + setback, joints[to] + setback, radius * width)
        }
    }

    fun hides(bones: List<Bone>, point: Vec3): Boolean = bones.any { bone ->
        val dx = bone.to.x - bone.from.x
        val dy = bone.to.y - bone.from.y
        val lengthSquared = (dx * dx + dy * dy).coerceAtLeast(1e-6f)
        val t = (((point.x - bone.from.x) * dx + (point.y - bone.from.y) * dy) / lengthSquared).coerceIn(0f, 1f)
        val nearest = bone.from + (bone.to - bone.from) * t
        val offX = point.x - nearest.x
        val offY = point.y - nearest.y
        val room = bone.radius * bone.radius - offX * offX - offY * offY
        room > 0f && nearest.z + sqrt(room) > point.z
    }
}
