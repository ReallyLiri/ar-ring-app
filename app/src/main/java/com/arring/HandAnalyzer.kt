package com.arring

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import android.os.SystemClock
import androidx.camera.core.ImageAnalysis
import androidx.camera.core.ImageProxy
import com.google.mediapipe.framework.image.BitmapImageBuilder

class HandAnalyzer(
    context: Context,
    private val frames: FrameExchange,
    private val onFrame: (handVisible: Boolean) -> Unit,
) : ImageAnalysis.Analyzer {
    @Volatile
    var mirrored = false

    private val detector = HandDetector(context)
    private val picker = RightHandPicker()
    private val tracker = RingTracker()
    private val paint = Paint().apply { isFilterBitmap = false }
    private var lastTimeMs = 0L

    override fun analyze(image: ImageProxy) {
        val upright = image.use { toUpright(it) }
        val timeMs = maxOf(SystemClock.uptimeMillis(), lastTimeMs + 1)
        lastTimeMs = timeMs

        val result = detector.detect(BitmapImageBuilder(upright).build(), timeMs)
        val hands = result.landmarks().mapIndexed { i, landmarks ->
            DetectedHand(
                image = landmarks.map {
                    Vec3((it.x() - 0.5f) * upright.width, (0.5f - it.y()) * upright.height, 0f)
                },
                world = result.worldLandmarks()[i].map { Vec3(it.x(), -it.y(), -it.z()) },
                isRight = (result.handedness()[i].first().categoryName() == "Right") != mirrored,
            )
        }
        detector.report(onlyRightHand = hands.size == 1 && hands[0].isRight)
        val hand = picker.pick(hands, reach = upright.width * 0.2f, timeMs = timeMs)
        val pose = if (hand == null) {
            tracker.reset()
            null
        } else {
            tracker.track(
                image = hand.image,
                world = hand.world,
                looksLikeRightHand = !mirrored,
                imageHeight = upright.height,
                timeMs = timeMs,
            )
        }
        frames.publish(Frame(upright, pose))
        onFrame(pose != null)
    }

    fun close() {
        detector.close()
    }

    private fun toUpright(image: ImageProxy): Bitmap {
        val raw = image.toBitmap()
        val rotation = image.imageInfo.rotationDegrees
        val quarterTurn = rotation % 180 != 0
        val width = if (quarterTurn) raw.height else raw.width
        val height = if (quarterTurn) raw.width else raw.height
        val matrix = Matrix().apply {
            postTranslate(-raw.width / 2f, -raw.height / 2f)
            postRotate(rotation.toFloat())
            if (mirrored) postScale(-1f, 1f)
            postTranslate(width / 2f, height / 2f)
        }
        val upright = frames.acquire(width, height)
        Canvas(upright).drawBitmap(raw, matrix, paint)
        raw.recycle()
        return upright
    }
}
