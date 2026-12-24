package com.arring

import android.graphics.Bitmap
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

class FingerFit(val width: Float, val offset: Float, val confidence: Float)

class FingerEdges {
    private var pixels = IntArray(0)
    private val red = Array(ROWS) { FloatArray(COLUMNS) }
    private val green = Array(ROWS) { FloatArray(COLUMNS) }
    private val blue = Array(ROWS) { FloatArray(COLUMNS) }
    private val strength = Array(ROWS) { FloatArray(COLUMNS) }
    private val edge = FloatArray(COLUMNS)

    fun find(bitmap: Bitmap, center: Vec3, axis: Vec3, expectedRadius: Float, expectedWidth: Float): FingerFit? {
        val flatLength = sqrt(axis.x * axis.x + axis.y * axis.y)
        if (flatLength < MIN_FLAT_AXIS || expectedRadius < MIN_RADIUS) return null
        val alongX = axis.x / flatLength
        val alongY = -axis.y / flatLength
        if (!sample(bitmap, center, alongX, alongY, expectedRadius)) return null
        measureStrength()
        combineRows()
        return bestPair(expectedWidth)
    }

    private fun sample(bitmap: Bitmap, center: Vec3, alongX: Float, alongY: Float, unit: Float): Boolean {
        val middleX = center.x + bitmap.width / 2f
        val middleY = bitmap.height / 2f - center.y
        val reachX = (abs(alongY) * REACH + abs(alongX) * HALF_LENGTH) * unit
        val reachY = (abs(alongX) * REACH + abs(alongY) * HALF_LENGTH) * unit
        val left = floor(middleX - reachX).toInt().coerceAtLeast(0)
        val top = floor(middleY - reachY).toInt().coerceAtLeast(0)
        val right = ceil(middleX + reachX).toInt().coerceAtMost(bitmap.width - 1)
        val bottom = ceil(middleY + reachY).toInt().coerceAtMost(bitmap.height - 1)
        val width = right - left + 1
        val height = bottom - top + 1
        if (width < 2 || height < 2) return false
        if (pixels.size < width * height) pixels = IntArray(width * height)
        bitmap.getPixels(pixels, 0, width, left, top, width, height)

        for (row in 0 until ROWS) {
            val along = rowPosition(row) * unit
            for (column in 0 until COLUMNS) {
                val across = columnPosition(column) * unit
                val x = (middleX + alongX * along - alongY * across - left).coerceIn(0f, width - 1.001f)
                val y = (middleY + alongY * along + alongX * across - top).coerceIn(0f, height - 1.001f)
                val x0 = x.toInt()
                val y0 = y.toInt()
                val fx = x - x0
                val fy = y - y0
                val a = pixels[y0 * width + x0]
                val b = pixels[y0 * width + x0 + 1]
                val c = pixels[(y0 + 1) * width + x0]
                val d = pixels[(y0 + 1) * width + x0 + 1]
                fun channel(shift: Int): Float {
                    val upper = (a shr shift and 255) * (1f - fx) + (b shr shift and 255) * fx
                    val lower = (c shr shift and 255) * (1f - fx) + (d shr shift and 255) * fx
                    return upper * (1f - fy) + lower * fy
                }
                red[row][column] = channel(16)
                green[row][column] = channel(8)
                blue[row][column] = channel(0)
            }
        }
        return true
    }

    private fun measureStrength() {
        for (row in 0 until ROWS) {
            val r = red[row]
            val g = green[row]
            val b = blue[row]
            fun smooth(line: FloatArray, at: Int) = (line[at - 1] + line[at] + line[at + 1]) / 3f
            fun step(line: FloatArray, at: Int) =
                (smooth(line, at + 2) + smooth(line, at + 3) - smooth(line, at - 2) - smooth(line, at - 3)) / 2f
            fun light(at: Int) = (smooth(r, at) + smooth(g, at) + smooth(b, at)) / 3f
            for (column in BORDER until COLUMNS - BORDER) {
                val dr = step(r, column)
                val dg = step(g, column)
                val db = step(b, column)
                val crease = min(light(column - CREASE_REACH), light(column + CREASE_REACH)) - light(column)
                strength[row][column] =
                    max(sqrt(dr * dr + dg * dg + db * db), CREASE_WEIGHT * crease).coerceAtMost(MAX_STRENGTH)
            }
        }
    }

    private fun combineRows() {
        for (column in 0 until COLUMNS) {
            var best = 0f
            for (tilt in -3..3) {
                var sum = 0f
                for (row in 0 until ROWS) {
                    val shifted = column + (tilt * 0.1f * rowPosition(row) / COLUMN_STEP).roundToInt()
                    if (shifted in 0 until COLUMNS) sum += strength[row][shifted]
                }
                best = max(best, sum / ROWS)
            }
            edge[column] = best / (best + HALF_STRENGTH)
        }
    }

    private fun bestPair(expectedWidth: Float): FingerFit {
        var bestScore = Float.NEGATIVE_INFINITY
        var best = FingerFit(expectedWidth, 0f, 0f)
        for (left in 0 until COLUMNS) {
            val leftAt = columnPosition(left)
            if (leftAt < -MAX_EDGE || leftAt > -MIN_EDGE) continue
            for (right in left + 1 until COLUMNS) {
                val rightAt = columnPosition(right)
                if (rightAt < MIN_EDGE || rightAt > MAX_EDGE) continue
                val width = (rightAt - leftAt) / 2f
                val offset = (rightAt + leftAt) / 2f
                val widthCost = ln(width / expectedWidth) / WIDTH_SPREAD
                val offsetCost = offset / OFFSET_SPREAD
                val score = edge[left] + edge[right] - widthCost * widthCost - offsetCost * offsetCost
                if (score > bestScore) {
                    bestScore = score
                    best = FingerFit(width, offset, min(edge[left], edge[right]))
                }
            }
        }
        return best
    }

    private fun columnPosition(column: Int) = -REACH + column * COLUMN_STEP

    private fun rowPosition(row: Int) = HALF_LENGTH * (2f * row / (ROWS - 1) - 1f)

    private companion object {
        const val COLUMNS = 141
        const val ROWS = 11
        const val REACH = 2.5f
        const val COLUMN_STEP = 2f * REACH / (COLUMNS - 1)
        const val HALF_LENGTH = 0.4f
        const val BORDER = 7
        const val CREASE_REACH = 5
        const val CREASE_WEIGHT = 5f
        const val MAX_STRENGTH = 200f
        const val HALF_STRENGTH = 40f
        const val WIDTH_SPREAD = 0.5f
        const val OFFSET_SPREAD = 0.7f
        const val MIN_EDGE = 0.2f
        const val MAX_EDGE = 2.2f
        const val MIN_FLAT_AXIS = 0.35f
        const val MIN_RADIUS = 6f
    }
}
