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
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.MotionDurationScale
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.overdrive.app.R
import com.overdrive.app.model.DriveMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext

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
        else -> 114.dp
    }
    Box(Modifier.fillMaxWidth().heightIn(min = height)) {
        PassengerScene(glance, wide, Modifier.matchParentSize())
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

// Keep the loaded artwork and playback position above the tab-specific scroll containers.
private class PassengerPlayback(val painter: PassengerPainter) {
    var seconds by mutableDoubleStateOf(0.0)

    suspend fun play() {
        var last = withFrameNanos { it }
        while (currentCoroutineContext().isActive) {
            val now = withFrameNanos { it }
            val delta = now - last
            // Match the website's frame limit and avoid jumping ahead after a slow frame.
            if (delta >= 26_000_000L) {
                seconds += delta.coerceAtMost(80_000_000L) / 1_000_000_000.0
                last = now
            }
        }
    }
}

private val LocalPlayback = staticCompositionLocalOf<PassengerPlayback?> { null }

@Composable
internal fun ProvidePassengerScene(content: @Composable () -> Unit) {
    val resources = LocalResources.current
    val playback by produceState<PassengerPlayback?>(null, resources) {
        value = withContext(Dispatchers.Default) { PassengerPlayback(PassengerPainter(resources)) }
    }
    CompositionLocalProvider(LocalPlayback provides playback, content = content)
}

@Composable
private fun PassengerScene(glance: Boolean, wide: Boolean, modifier: Modifier) {
    val playback = LocalPlayback.current ?: return
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    var visible by remember { mutableStateOf(false) }
    LaunchedEffect(playback, visible, lifecycle) {
        if (!visible) return@LaunchedEffect
        val motion = currentCoroutineContext()[MotionDurationScale]
        lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            snapshotFlow { motion?.scaleFactor != 0f }.collectLatest { enabled ->
                if (enabled) playback.play()
            }
        }
    }

    val navy = MaterialTheme.colorScheme.background
    val fontScale = LocalDensity.current.fontScale
    // Only this decorative layer reads the clock. The controls and Discord preview stay still.
    Box(modifier.onGloballyPositioned { visible = !it.boundsInWindow().isEmpty }.graphicsLayer().drawWithCache {
        val width = when {
            glance -> maxOf(size.width * 1.12f, size.height * 1.95f)
            wide -> minOf(size.width * .89f, 530.dp.toPx())
            else -> size.width * .89f
        }
        val scale = width / PassengerMotion.WIDTH
        val left = when {
            glance -> (size.width - width) * .22f
            wide -> size.width - width * .96f
            else -> size.width * .29f
        }
        val top = if (glance) size.height * .53f - width * .25f else size.height * .46f - width * .173f
        val fadeStart = if (glance) .02f else (.37f * fontScale).coerceIn(.32f, .81f)
        val fadeEnd = if (glance) .46f else (fadeStart + .25f).coerceAtMost(.99f)
        val shade = Brush.horizontalGradient(
            fadeStart to navy.copy(alpha = if (glance) .47f else 1f), fadeEnd to navy.copy(alpha = 0f),
        )
        val edges = Brush.verticalGradient(
            0f to navy, .16f to navy.copy(alpha = 0f), (if (glance) .60f else .78f) to navy.copy(alpha = 0f), 1f to navy,
        )
        val glass = Brush.radialGradient(
            listOf(Color(0x334F70DE), Color.Transparent), Offset(1240f, 335f), 470f,
        )
        val light = Brush.radialGradient(
            listOf(Color(0x337775EA), Color.Transparent), Offset(809f, 280f), 260f,
        )
        onDrawBehind {
            clipRect {
                withTransform({ translate(left, top); scale(scale, scale, Offset.Zero) }) {
                    playback.painter.draw(drawContext.canvas.nativeCanvas, playback.seconds)
                    drawCircle(glass, 470f, Offset(1240f, 335f))
                    drawCircle(light, 260f, Offset(809f, 280f))
                }
                drawRect(shade)
                drawRect(edges)
            }
        }
    })
}
