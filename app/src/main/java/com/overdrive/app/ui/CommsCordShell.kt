package com.overdrive.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.overdrive.app.R
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.formatDuration
import java.util.Locale

internal enum class CommsCordTab(@get:StringRes val label: Int, val icon: DriveIcon) {
    Live(R.string.live_tab, DriveIcon.Live),
    Artwork(R.string.artwork_tab, DriveIcon.Artwork),
    Settings(R.string.settings_tab, DriveIcon.Settings),
}

@Composable
internal fun CommsCordShell(
    tab: CommsCordTab,
    state: DriveState,
    onTabChanged: (CommsCordTab) -> Unit,
    action: @Composable () -> Unit,
    content: @Composable (Boolean) -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background) {
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val rail = maxWidth >= 600.dp || (maxWidth >= 440.dp && maxHeight < 400.dp)
            val wide = maxWidth >= 680.dp && LocalDensity.current.fontScale < 1.5f
            val showTimer = state.isActive && tab != CommsCordTab.Live && maxHeight > 410.dp
            Row(Modifier.fillMaxSize()) {
                if (rail) {
                    Column(
                        Modifier.width(88.dp).verticalScroll(rememberScrollState()).selectableGroup().padding(6.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        CommsCordTab.entries.forEach { TabItem(it, tab, onTabChanged, Modifier.fillMaxWidth()) }
                    }
                    VerticalDivider(color = CommsCordLine)
                }
                Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.weight(1f).widthIn(max = if (wide) 1100.dp else 580.dp).fillMaxWidth()) {
                        ProvidePassengerScene { content(wide) }
                    }
                    Column(
                        Modifier.widthIn(max = if (wide) 1100.dp else 580.dp).fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        verticalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        if (showTimer) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    stringResource(if (state.mode == DriveMode.Demo) R.string.demo_drive else R.string.drive_active),
                                    color = CommsCordAmber, style = MaterialTheme.typography.labelMedium,
                                )
                                Text(formatDuration(state.elapsedSeconds), fontFamily = CommsCordMono, style = MaterialTheme.typography.labelMedium)
                            }
                        }
                        if (tab == CommsCordTab.Live || state.isActive) {
                            Box(Modifier.fillMaxWidth(if (wide) .49f else 1f)) { action() }
                        }
                        if (!rail) {
                            Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                CommsCordTab.entries.forEach { TabItem(it, tab, onTabChanged, Modifier.weight(1f)) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TabItem(target: CommsCordTab, tab: CommsCordTab, onChange: (CommsCordTab) -> Unit, modifier: Modifier) {
    val selected = target == tab
    val accent = if (selected) CommsCordAmber else MaterialTheme.colorScheme.onSurfaceVariant
    Surface(
        modifier = modifier, shape = RoundedCornerShape(10.dp),
        color = if (selected) CommsCordAmber.copy(alpha = .06f) else Color.Transparent,
    ) {
        Column(
            modifier = Modifier.selectable(selected, role = Role.Tab, onClick = { onChange(target) })
                .heightIn(min = 52.dp).padding(vertical = 5.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp, Alignment.CenterVertically),
        ) {
            Symbol(target.icon, accent, 20.dp)
            Text(stringResource(target.label), color = accent, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** One scrolling surface keeps the header out of the way on short windows. */
@Composable
internal fun ScreenBody(
    tab: CommsCordTab, mode: DriveMode?, wide: Boolean,
    glance: Boolean = false, scroll: ScrollState = rememberScrollState(),
    content: @Composable () -> Unit,
) {
    Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
        PassengerHeader(tab, mode, glance, wide)
        Column(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp).padding(bottom = 10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) { content() }
    }
}

@Composable
internal fun Panes(wide: Boolean, first: @Composable () -> Unit, second: @Composable () -> Unit) {
    if (wide) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { first() }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) { second() }
        }
    } else {
        first()
        second()
    }
}

@Composable
internal fun CommsCordSectionLabel(@StringRes label: Int, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Surface(
            color = Color(0xFF123465),
            border = BorderStroke(1.dp, Color(0xFF397DC7)),
            shape = CommsCordCutCorners,
        ) {
            Text(
                stringResource(label),
                modifier = Modifier.semantics { heading() }.padding(horizontal = 12.dp, vertical = 4.dp),
                color = Color(0xFFD8EAFF),
                style = MaterialTheme.typography.labelLarge,
                fontFamily = CommsCordMono,
                fontWeight = FontWeight.SemiBold,
            )
        }
        HorizontalDivider(Modifier.weight(1f), color = CommsCordLine)
    }
}

@Composable
internal fun CommsCordLabel(@StringRes label: Int, modifier: Modifier = Modifier, color: Color = CommsCordCobalt) {
    Text(
        stringResource(label).uppercase(Locale.getDefault()),
        modifier = modifier.semantics { heading() },
        style = MaterialTheme.typography.labelSmall,
        color = color,
        fontFamily = CommsCordMono,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 0.8.sp,
    )
}

@Composable
internal fun DoubleSlash(color: Color, modifier: Modifier) {
    Canvas(modifier) {
        val path = Path()
        for (offset in listOf(0f, 0.4f)) {
            path.moveTo(size.width * (0.36f + offset), 0f)
            path.lineTo(size.width * (0.6f + offset), 0f)
            path.lineTo(size.width * (0.24f + offset), size.height)
            path.lineTo(size.width * offset, size.height)
            path.close()
        }
        drawPath(path, color)
    }
}
