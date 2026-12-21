package com.arring

import android.content.Context
import com.google.mediapipe.framework.image.MPImage
import com.google.mediapipe.tasks.core.BaseOptions
import com.google.mediapipe.tasks.vision.core.RunningMode
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarker.HandLandmarkerOptions
import com.google.mediapipe.tasks.vision.handlandmarker.HandLandmarkerResult

class HandDetector(private val context: Context) {
    private val searching = lazy { create(hands = 2) }
    private val following = lazy { create(hands = 1) }
    private var isFollowing = false
    private var streak = 0

    fun detect(image: MPImage, timeMs: Long): HandLandmarkerResult =
        (if (isFollowing) following else searching).value.detectForVideo(image, timeMs)

    fun report(onlyRightHand: Boolean) {
        streak = if (onlyRightHand == isFollowing) 0 else streak + 1
        if (streak >= if (isFollowing) FRAMES_TO_SEARCH else FRAMES_TO_FOLLOW) {
            isFollowing = !isFollowing
            streak = 0
        }
    }

    fun close() {
        for (landmarker in listOf(searching, following)) {
            if (landmarker.isInitialized()) landmarker.value.close()
        }
    }

    private fun create(hands: Int) = HandLandmarker.createFromOptions(
        context,
        HandLandmarkerOptions.builder()
            .setBaseOptions(BaseOptions.builder().setModelAssetPath("hand_landmarker.task").build())
            .setRunningMode(RunningMode.VIDEO)
            .setNumHands(hands)
            .build(),
    )

    private companion object {
        const val FRAMES_TO_FOLLOW = 8
        const val FRAMES_TO_SEARCH = 3
    }
}
