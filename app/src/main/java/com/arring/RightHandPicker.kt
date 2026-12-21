package com.arring

class DetectedHand(val image: List<Vec3>, val world: List<Vec3>, val isRight: Boolean)

class RightHandPicker {
    private var previousWrist: Vec3? = null
    private var confidence = 0f
    private var visible = false
    private var missedFrames = 0
    private var rightSinceMs: Long? = null

    fun pick(hands: List<DetectedHand>, reach: Float, timeMs: Long): DetectedHand? {
        val same = previousWrist?.let { wrist ->
            hands.minByOrNull { (it.image[0] - wrist).length }?.takeIf { (it.image[0] - wrist).length < reach }
        }
        val hand = same?.takeIf { it.isRight || confidence > HIDE_BELOW } ?: hands.firstOrNull { it.isRight }
        if (hand == null) {
            rightSinceMs = null
            if (++missedFrames > MAX_MISSED_FRAMES) reset()
            return null
        }
        missedFrames = 0
        if (hand !== same) {
            confidence = HIDE_BELOW
            visible = false
            rightSinceMs = null
        }
        previousWrist = hand.image[0]
        confidence += 0.2f * ((if (hand.isRight) 1f else 0f) - confidence)
        val since = if (hand.isRight) rightSinceMs ?: timeMs else null
        rightSinceMs = since
        if (since != null && timeMs - since >= CERTAIN_AFTER_MS) visible = true
        if (confidence < HIDE_BELOW) visible = false
        return hand.takeIf { visible }
    }

    private fun reset() {
        previousWrist = null
        confidence = 0f
        visible = false
        missedFrames = 0
    }

    private companion object {
        const val CERTAIN_AFTER_MS = 800L
        const val HIDE_BELOW = 0.4f
        const val MAX_MISSED_FRAMES = 5
    }
}
