package com.arring

import android.graphics.Bitmap
import androidx.core.graphics.createBitmap

class Frame(val bitmap: Bitmap, val pose: RingPose?)

class FrameExchange {
    private val free = ArrayDeque<Bitmap>()
    private var pending: Frame? = null

    @Synchronized
    fun acquire(width: Int, height: Int): Bitmap {
        free.removeAll { it.width != width || it.height != height }
        return free.removeFirstOrNull() ?: createBitmap(width, height)
    }

    @Synchronized
    fun publish(frame: Frame) {
        pending?.let { free.addLast(it.bitmap) }
        pending = frame
    }

    @Synchronized
    fun take(): Frame? = pending.also { pending = null }

    @Synchronized
    fun release(bitmap: Bitmap) {
        free.addLast(bitmap)
    }
}
