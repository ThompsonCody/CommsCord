package com.overdrive.app.ui

import android.content.res.Resources
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.BitmapShader
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.RadialGradient
import android.graphics.Shader
import androidx.core.graphics.withSave
import androidx.core.graphics.withTranslation
import com.overdrive.app.R
import com.overdrive.app.ui.PassengerMotion.BOTTOM
import com.overdrive.app.ui.PassengerMotion.HEIGHT
import com.overdrive.app.ui.PassengerMotion.LEFT
import com.overdrive.app.ui.PassengerMotion.RIGHT
import com.overdrive.app.ui.PassengerMotion.TOP
import com.overdrive.app.ui.PassengerMotion.WIDTH
import com.overdrive.app.ui.PassengerMotion.wrap
import kotlin.math.floor

/** One local, layered scene for the app header. No device readings or Discord artwork are inputs. */
internal class PassengerPainter(resources: Resources) {
    private val brightness = ColorMatrixColorFilter(ColorMatrix().apply { setScale(1.29f, 1.29f, 1.36f, 1f) })
    private val image = Paint(Paint.FILTER_BITMAP_FLAG).apply { colorFilter = brightness }
    private val highway = Paint(image).apply {
        shader = BitmapShader(
            BitmapFactory.decodeResource(resources, R.drawable.passenger_highway),
            Shader.TileMode.MIRROR, Shader.TileMode.CLAMP,
        )
    }
    private val cabin: Bitmap
    private val driver: Bitmap
    private val poses = Array(PassengerMotion.STEPS + 1, PassengerMotion::poseVertices)

    init {
        // Assemble the fixed layer once, leaving an opening for the moving head and neck.
        val mutable = BitmapFactory.Options().apply { inMutable = true }
        cabin = BitmapFactory.decodeResource(resources, R.drawable.passenger_cabin_fill, mutable)
        val body = BitmapFactory.decodeResource(resources, R.drawable.passenger_driver)
        driver = Bitmap.createBitmap(body, LEFT, TOP, RIGHT - LEFT, BOTTOM - TOP)
        val fixed = Canvas(cabin)
        fixed.withSave {
            clipOutRect(LEFT, TOP, RIGHT, BOTTOM)
            drawBitmap(body, 0f, 0f, null)
        }

        // The steering version has the original hands. Crossfade where the sleeves overlap.
        val grips = BitmapFactory.decodeResource(resources, R.drawable.passenger_cabin, mutable)
        val mask = Paint().apply {
            shader = LinearGradient(1040f, 0f, 1200f, 0f, Color.TRANSPARENT, Color.BLACK, Shader.TileMode.CLAMP)
            xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_IN)
        }
        Canvas(grips).drawPaint(mask)
        mask.xfermode = PorterDuffXfermode(PorterDuff.Mode.DST_OUT)
        fixed.drawPaint(mask)
        fixed.drawBitmap(grips, 0f, 0f, Paint().apply { xfermode = PorterDuffXfermode(PorterDuff.Mode.ADD) })
        cabin.prepareToDraw()
        driver.prepareToDraw()
    }

    private val blue = Lamp(0xFF374968.toInt(), 0xFFE3F1FF.toInt(), 0x91BFFF)
    private val amber = Lamp(0xFF554D68.toInt(), 0xFFFFEBC6.toInt(), 0xFFAB56)
    private val rain = makeRain()
    private val mirrorTint = Paint().apply { color = 0xC70E1528.toInt() }
    private val mirrors = Path().apply {
        moveTo(1295f, 479f)
        lineTo(1307f, 461f)
        lineTo(1326f, 452f)
        lineTo(1369f, 448f)
        lineTo(1374f, 478f)
        lineTo(1353f, 493f)
        lineTo(1314f, 512f)
        lineTo(1295f, 514f)
        close()
        moveTo(1581f, 115f)
        lineTo(1595f, 87f)
        lineTo(1652f, 63f)
        lineTo(1774f, 12f)
        lineTo(1774f, 109f)
        lineTo(1603f, 171f)
        lineTo(1580f, 169f)
        close()
    }

    fun draw(canvas: Canvas, seconds: Double) = with(canvas) {
        // The skyline moves slowly while the near guardrail passes quickly.
        roadBand(0f, 587f, seconds * 44)
        roadBand(587f, HEIGHT.toFloat(), seconds * 567)
        // Keep Live's warm and cool points of light in the smaller phone crop.
        repeat(12) { i ->
            val x = wrap(1065 + i * 202 - seconds * 94, 12 * 202) - 102
            (if (i % 2 == 1) amber else blue).draw(this, x, 417f, .4f)
        }
        repeat(6) { i ->
            val x = wrap(1196 + i * 576 - seconds * 428, 6 * 576) - 130
            (if (i % 2 == 0) amber else blue).draw(this, x, 456f, if (i % 2 == 1) .83f else .95f)
        }
        for (drop in rain) {
            val distance = seconds * drop.speed
            val x = wrap(drop.x - distance * .39, WIDTH + 160) - 80
            val y = wrap(drop.y + distance, 670) - 70
            if (x < 448 || y > 519) continue
            drawLine(x, y, x - drop.length * .39f, y + drop.length, drop.paint)
        }
        drawPath(mirrors, mirrorTint)
        drawBitmap(cabin, 0f, 0f, image)
        drawBitmapMesh(
            driver, PassengerMotion.COLUMNS, PassengerMotion.ROWS,
            poses[PassengerMotion.poseAt(seconds)], 0, null, 0, image,
        )
    }

    private fun Canvas.roadBand(top: Float, bottom: Float, distance: Double) {
        val offset = floor(wrap(distance, WIDTH * 2))
        withTranslation(-offset, -131f) { drawRect(offset, top, offset + WIDTH, bottom, highway) }
    }

    private class Lamp(metalColor: Int, coreColor: Int, glow: Int) {
        private val pole = Paint().apply { color = 0xFF171E36.toInt() }
        private val metal = Paint().apply { color = metalColor }
        private val core = Paint().apply { color = coreColor }
        private val reflection = Paint().apply { color = glow or 0x2B000000 }
        private val halo = Paint().apply {
            shader = RadialGradient(
                0f, 4f, 65f,
                intArrayOf(glow or 0xFF000000.toInt(), glow or 0x68000000, glow),
                floatArrayOf(0f, .29f, 1f), Shader.TileMode.CLAMP,
            )
        }

        fun draw(canvas: Canvas, x: Float, base: Float, size: Float) {
            if (x < 380 || x > WIDTH + 90) return
            val distant = size < .7f
            val fixture = x - 23 * size
            canvas.withTranslation(fixture, base - 278 * size) {
                val glowScale = if (distant) .76f else 1f
                withSave {
                    scale(glowScale, glowScale)
                    halo.alpha = if (distant) 210 else 255
                    drawCircle(0f, 4f, 65f, halo)
                }
                drawRect(22 * size, 3f, 27 * size, 279 * size, pole)
                drawRect(22 * size, 5f, 24 * size, 279 * size, metal)
                drawRect(-6f, 0f, 24 * size, 5f, metal)
                drawRect(-9 * glowScale, 4f, 11 * glowScale, 9f, core)
                drawRect(-3f, 8f, 5f, 10f, core)
            }
            if (!distant) {
                canvas.drawRect(fixture - 17, base + 32, fixture + 17, base + 35, reflection)
                canvas.drawRect(fixture - 11, base + 45, fixture + 11, base + 49, reflection)
                canvas.drawRect(fixture - 28, base + 63, fixture + 28, base + 65, reflection)
            }
        }
    }

    private class Drop(val x: Double, val y: Double, val speed: Double, val length: Float, val paint: Paint)

    private fun makeRain(): Array<Drop> {
        // The website uses this seed so its raindrops have stable spacing and depth.
        var seed = 93641
        fun next(): Double {
            seed = seed * 1664525 + 1013904223
            return seed.toUInt().toDouble() / 4294967296.0
        }
        return Array(170) {
            val depth = next()
            Drop(
                next() * (WIDTH + 160), next() * 670, 255 + depth * 485, (10 + 30 * depth * next()).toFloat(),
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = 0xFFAABFE8.toInt()
                    alpha = ((.14 + depth * .29) * 255).toInt()
                    strokeWidth = (1.05 + 1.7 * depth).toFloat()
                    strokeCap = Paint.Cap.ROUND
                },
            )
        }
    }
}
