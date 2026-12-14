package com.overdrive.app.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.sin

/** Coordinates and timing from CommsCord-Site/hero.js, in the original artwork's pixels. */
internal object PassengerMotion {
    const val WIDTH = 1774
    const val HEIGHT = 887
    const val LEFT = 357
    const val TOP = 22
    const val RIGHT = 972
    const val BOTTOM = 519
    const val COLUMNS = 24
    const val ROWS = 32
    const val STEPS = 12

    fun wrap(value: Double, period: Int): Float {
        val remainder = value % period
        return (if (remainder < 0) remainder + period else remainder).toFloat()
    }

    private fun smooth(start: Double, end: Double, value: Double): Double {
        val t = ((value - start) / (end - start)).coerceIn(0.0, 1.0)
        return t * t * (3 - 2 * t)
    }

    fun poseAt(seconds: Double): Int {
        val beat = floor(seconds * 24) / 24 / .78
        val phase = beat % 1
        val dip = smooth(.04, .38, phase) * (1 - smooth(.43, .94, phase))
        return (STEPS * dip * (.88 + .12 * cos(PI * beat / 2))).roundToInt()
    }

    // Follow the illustrated collar so the head rotates as one piece and the hoodie stays put.
    private val columns = intArrayOf(357, 411, 456, 506, 550, 580, 610, 640, 672, 698, 722, 750, 785, 825, 906, 972)
    private val neckline = intArrayOf(470, 470, 457, 447, 442, 442, 452, 462, 476, 493, 469, 454, 470, 483, 468, 450)

    fun poseVertices(step: Int): FloatArray {
        val dip = step.toDouble() / STEPS
        val sine = sin(.081 * dip)
        val cosine = cos(.081 * dip)
        val vertices = FloatArray(2 * (COLUMNS + 1) * (ROWS + 1))
        for (column in 0..COLUMNS) {
            val x = LEFT + column * (RIGHT - LEFT).toDouble() / COLUMNS
            val i = columns.indexOfFirst { it >= x }.coerceAtLeast(1)
            val fraction = (x - columns[i - 1]) / (columns[i] - columns[i - 1])
            val collar = neckline[i - 1] + fraction * (neckline[i] - neckline[i - 1])
            val across = smooth(357.0, 411.0, x) * (1 - smooth(906.0, 972.0, x))
            for (row in 0..ROWS) {
                val y = TOP + row * (BOTTOM - TOP).toDouble() / ROWS
                val weight = across * (1 - smooth(collar - 36, collar - 5, y))
                val dx = x - 687
                val dy = y - 465
                val index = 2 * (row * (COLUMNS + 1) + column)
                vertices[index] = (x + weight * ((cosine - 1) * dx - sine * dy)).toFloat()
                vertices[index + 1] = (y + weight * (sine * dx + (cosine - 1) * dy + 5 * dip)).toFloat()
            }
        }
        return vertices
    }
}
