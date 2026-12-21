package com.arring

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

enum class SpriteKind { HEART, STAR }

class Sprite(
    val kind: SpriteKind,
    val x: Float,
    val y: Float,
    val size: Float,
    val rotation: Float,
    val color: Vec3,
    val alpha: Float,
)

private const val FULL_TURN = 2f * PI.toFloat()

private fun hueColor(hue: Float, saturation: Float): Vec3 {
    fun channel(shift: Float) =
        1f - saturation + saturation * (abs((hue * 6f + shift) % 6f - 3f) - 1f).coerceIn(0f, 1f)
    return Vec3(channel(0f), channel(4f), channel(2f))
}

class HeartBubbles {
    private class Heart(random: Random) {
        val leftEdge = random.nextBoolean()
        val inset = 0.02f + 0.2f * random.nextFloat().pow(1.5f)
        val size = 0.022f + 0.04f * random.nextFloat().pow(1.5f)
        val speed = 0.14f + 0.16f * random.nextFloat()
        val sway = 0.01f + 0.025f * random.nextFloat()
        val swaySpeed = 1.2f + 1.8f * random.nextFloat()
        val phase = FULL_TURN * random.nextFloat()
        val color = hueColor(random.nextFloat(), 0.5f + 0.35f * random.nextFloat())
        var age = 0f
        val height get() = -0.05f + speed * age
    }

    private val random = Random.Default
    private val hearts = ArrayList<Heart>()
    private var untilNext = 0f

    fun update(dt: Float, spawning: Boolean) {
        hearts.forEach { it.age += dt }
        hearts.removeAll { it.height > 1.08f }
        if (!spawning) return
        untilNext -= dt
        while (untilNext <= 0f) {
            hearts += Heart(random)
            untilNext += 0.05f + 0.12f * random.nextFloat()
        }
    }

    fun sprites(viewWidth: Float, viewHeight: Float): List<Sprite> = hearts.map {
        val swing = sin(it.phase + it.age * it.swaySpeed)
        val fromEdge = it.inset + it.sway * swing
        val pulse = 1f + 0.08f * sin(it.phase + it.age * 5f)
        Sprite(
            kind = SpriteKind.HEART,
            x = (if (it.leftEdge) fromEdge else 1f - fromEdge) * viewWidth,
            y = it.height * viewHeight,
            size = it.size * viewWidth * pulse * (0.4f + 0.6f * (it.age * 2f).coerceAtMost(1f)),
            rotation = 0.3f * cos(it.phase + it.age * it.swaySpeed),
            color = it.color,
            alpha = 0.92f * ((1.02f - it.height) / 0.25f).coerceIn(0f, 1f),
        )
    }
}

object RingSparkle {
    private const val GLINTS = 5
    private const val DUST = 12
    private val GOLD = Vec3(1f, 0.84f, 0.55f)
    private val SILVER = Vec3(0.9f, 0.95f, 1f)

    fun glints(scale: Float, visibility: Float, time: Float, onBand: (Float) -> Vec3): List<Sprite> = List(GLINTS) {
        val cycle = time * (0.4f + 0.3f * hash(it, 1)) + hash(it, 2)
        val round = floor(cycle).toInt()
        val progress = cycle - round
        val spot = onBand(2.2f * (hash(it, round * 7 + 3) - 0.5f) + 0.25f * (progress - 0.5f))
        val flash = sin(PI.toFloat() * progress).pow(3)
        Sprite(
            SpriteKind.STAR,
            spot.x,
            spot.y,
            scale * (0.25f + 0.4f * hash(it, round * 7 + 5)) * (0.5f + 0.5f * flash),
            0.5f * (progress - 0.5f),
            tone(it, round),
            0.85f * flash * visibility,
        )
    }

    fun dust(x: Float, y: Float, radius: Float, visibility: Float, time: Float): List<Sprite> = List(DUST) {
        val cycle = time * (0.3f + 0.25f * hash(it, 11)) + hash(it, 12)
        val round = floor(cycle).toInt()
        val progress = cycle - round
        val around = FULL_TURN * hash(it, round * 5 + 13) + 1.2f * progress
        val distance = radius * (0.9f + 0.5f * hash(it, round * 5 + 14) + 0.9f * progress)
        val twinkle = 0.6f + 0.4f * sin(time * 14f + it * 2.4f)
        Sprite(
            SpriteKind.STAR,
            x + distance * cos(around),
            y + distance * sin(around) + 0.5f * radius * progress,
            radius * (0.14f + 0.18f * hash(it, round * 5 + 15)),
            around,
            tone(it, round),
            sin(PI.toFloat() * progress) * twinkle * visibility,
        )
    }

    private fun tone(a: Int, b: Int) = if (hash(a, b * 7 + 6) < 0.5f) GOLD else SILVER

    private fun hash(a: Int, b: Int): Float {
        val wave = sin(a * 12.9898f + b * 4.1414f + 1f) * 4375.85f
        return wave - floor(wave)
    }
}
