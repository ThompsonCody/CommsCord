package com.overdrive.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.overdrive.app.R
import com.overdrive.app.model.DriveMode
import kotlin.random.Random

@Composable
internal fun PassengerHeader(tab: CommsCordTab, mode: DriveMode?, glance: Boolean = false, wide: Boolean = false) {
    val live = tab == CommsCordTab.Live
    val active = mode == DriveMode.Live
    val title = if (!live) tab.label else when (mode) {
        DriveMode.Live -> R.string.drive_active
        DriveMode.Demo -> R.string.demo_drive
        null -> R.string.discord_idle
    }
    val height = when {
        glance -> 214.dp
        wide -> 150.dp
        live -> 114.dp
        else -> 104.dp
    }
    Box(Modifier.fillMaxWidth().heightIn(min = height)) {
        PassengerScene(tab, active, glance, wide, Modifier.matchParentSize())
        Column(
            Modifier.padding(horizontal = 18.dp, vertical = 14.dp).align(Alignment.CenterStart),
            verticalArrangement = Arrangement.spacedBy(if (glance) 115.dp else 17.dp),
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                DoubleSlash(CommsCordCobalt, Modifier.size(width = 26.dp, height = 16.dp))
                Text(
                    stringResource(R.string.app_name), fontFamily = CommsCordGeist,
                    fontWeight = FontWeight.Bold, fontSize = 21.sp, letterSpacing = (-0.7).sp,
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (live) {
                    val accent = if (active) CommsCordAmber else CommsCordCobalt
                    Canvas(Modifier.size(18.dp)) {
                        drawCircle(accent.copy(alpha = .15f))
                        drawCircle(accent, radius = 5.dp.toPx())
                    }
                }
                Text(
                    stringResource(title), Modifier.semantics { heading() },
                    style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold,
                    fontSize = if (glance) 31.sp else 27.sp, lineHeight = 34.sp, letterSpacing = (-.8).sp,
                )
            }
        }
    }
}

// The website's two local layers share a 1774 × 887 canvas. Keep the rain and lamps
// behind the glass, and the decorative scene separate from the Discord image.
@Composable
private fun PassengerScene(
    tab: CommsCordTab, active: Boolean, glance: Boolean, wide: Boolean, modifier: Modifier,
) {
    val road = ImageBitmap.imageResource(R.drawable.passenger_highway)
    val cabin = ImageBitmap.imageResource(R.drawable.passenger_cabin)
    val navy = MaterialTheme.colorScheme.background
    val fontScale = LocalDensity.current.fontScale
    Box(modifier.drawWithCache {
        val dashboard = tab == CommsCordTab.Settings
        val width = when {
            glance -> maxOf(size.width * 1.12f, size.height * 1.95f)
            wide -> minOf(size.width * .89f, 530.dp.toPx())
            dashboard -> size.width * .97f
            else -> size.width * .89f
        }
        val scale = width / road.width
        val left = when {
            dashboard -> size.width - width
            tab == CommsCordTab.Artwork -> size.width - width
            glance -> (size.width - width) * .22f
            wide -> size.width - width * .96f
            else -> size.width * .29f
        }
        val top = when {
            dashboard -> size.height * .52f - width * .25f
            tab == CommsCordTab.Artwork -> size.height * .58f - width * .21f
            glance -> size.height * .53f - width * .25f
            else -> size.height * .46f - width * .173f
        }
        val fadeStart = if (glance) .02f else (.37f * fontScale).coerceIn(.32f, .81f)
        val fadeEnd = if (glance) .46f else (fadeStart + .25f).coerceAtMost(.99f)
        val shade = Brush.horizontalGradient(
            fadeStart to navy.copy(alpha = if (glance) .47f else 1f), fadeEnd to navy.copy(alpha = 0f),
        )
        val edges = Brush.verticalGradient(
            0f to navy, .16f to navy.copy(alpha = 0f), (if (glance) .60f else .78f) to navy.copy(alpha = 0f), 1f to navy,
        )
        val random = Random(1582)
        val drops = List(108) {
            val start = Offset(random.nextFloat() * 1080f + 690f, random.nextFloat() * 520f)
            start to start + Offset(-8f, 10f + random.nextFloat() * 26f)
        }
        val lamps = listOf(953f, 1044f, 1155f, 1300f, 1480f, 1620f).mapIndexed { index, x ->
            val point = Offset(x + if (active) 23f else 0f, if (index % 2 == 0) 320f else 206f)
            val light = if ((index % 3 == 0) == active) Color(0xFFFFB061) else Color(0xFFA5CAFF)
            point to Brush.radialGradient(listOf(light, light.copy(alpha = .22f), Color.Transparent), point, 65f)
        }
        val glass = Brush.radialGradient(
            listOf(Color(0x554F70DE), Color.Transparent), Offset(1240f, 335f), 470f,
        )
        val light = Brush.radialGradient(
            listOf(if (active) Color(0x44FF9954) else Color(0x337775EA), Color.Transparent),
            Offset(809f, 280f), 260f,
        )
        val brightness = ColorFilter.colorMatrix(ColorMatrix().apply { setToScale(1.29f, 1.29f, 1.36f, 1f) })
        onDrawBehind {
            clipRect {
                withTransform({ translate(left, top); scale(scale, scale, Offset.Zero) }) {
                    drawImage(road, Offset(0f, -125f), colorFilter = brightness)
                    drawCircle(glass, 470f, Offset(1240f, 335f))
                    lamps.forEach { (point, glow) ->
                        drawLine(Color(0xFF263450), point, point.copy(y = 455f), 5f)
                        drawCircle(glow, 65f, point)
                        drawLine(Color(0xFFFFF2DF), point - Offset(10f, 0f), point + Offset(10f, 0f), 6f)
                    }
                    if (active) drawLine(Color(0xCCFF9464), Offset(1050f, 380f), Offset(1290f, 380f), 4f)
                    drops.forEach { (start, end) -> drawLine(Color(0x63CCE2FF), start, end, 2f) }
                    if (tab != CommsCordTab.Artwork) {
                        drawImage(cabin, colorFilter = brightness)
                        drawCircle(light, 260f, Offset(809f, 280f))
                    }
                }
                drawRect(shade)
                drawRect(edges)
            }
        }
    })
}
