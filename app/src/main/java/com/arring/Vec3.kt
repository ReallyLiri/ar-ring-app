package com.arring

import kotlin.math.sqrt

data class Vec3(val x: Float, val y: Float, val z: Float) {
    val length get() = sqrt(dot(this))

    operator fun plus(o: Vec3) = Vec3(x + o.x, y + o.y, z + o.z)
    operator fun minus(o: Vec3) = Vec3(x - o.x, y - o.y, z - o.z)
    operator fun times(k: Float) = Vec3(x * k, y * k, z * k)

    fun dot(o: Vec3) = x * o.x + y * o.y + z * o.z
    fun cross(o: Vec3) = Vec3(y * o.z - z * o.y, z * o.x - x * o.z, x * o.y - y * o.x)
    fun normalized() = this * (1f / length)

    fun perpendicularTo(unitAxis: Vec3): Vec3? {
        val rest = this - unitAxis * dot(unitAxis)
        return if (rest.length < 1e-6f) null else rest.normalized()
    }
}
