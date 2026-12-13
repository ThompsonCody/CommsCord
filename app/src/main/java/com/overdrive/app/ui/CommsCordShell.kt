package com.overdrive.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.overdrive.app.R
import java.util.Locale

internal enum class CommsCordTab(@get:StringRes val label: Int) {
    Live(R.string.live_tab),
    Artwork(R.string.artwork_tab),
    Settings(R.string.settings_tab),
}

@Composable
internal fun CommsCordShell(
    tab: CommsCordTab,
    onTabChanged: (CommsCordTab) -> Unit,
    action: @Composable () -> Unit,
    content: @Composable (Modifier) -> Unit,
) {
    Scaffold(
        topBar = { CommsCordHeader() },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = CommsCordLine)
                    Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        if (tab == CommsCordTab.Live) Box(Modifier.padding(bottom = 8.dp)) { action() }
                        CommsCordTabs(tab, onTabChanged)
                    }
                }
            }
        },
    ) { insets -> content(Modifier.padding(insets)) }
}

@Composable
private fun CommsCordHeader() {
    Column(Modifier.statusBarsPadding().fillMaxWidth().padding(horizontal = 16.dp)) {
        Row(
            Modifier.padding(top = 10.dp, bottom = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DoubleSlash(CommsCordCobalt, Modifier.size(width = 28.dp, height = 17.dp))
            Text(
                stringResource(R.string.app_name),
                fontFamily = CommsCordGeist,
                fontWeight = FontWeight.Bold,
                fontSize = 24.sp,
                letterSpacing = (-0.6).sp,
            )
        }
        HorizontalDivider(color = CommsCordLine)
    }
}

@Composable
private fun CommsCordTabs(tab: CommsCordTab, onTabChanged: (CommsCordTab) -> Unit) {
    Row(Modifier.fillMaxWidth().selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CommsCordTab.entries.forEach { target ->
            val selected = tab == target
            val accent = if (selected) CommsCordAmber else CommsCordCobalt
            Surface(
                modifier = Modifier.weight(1f),
                color = if (selected) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.background,
                border = if (selected) BorderStroke(1.dp, accent.copy(alpha = 0.55f)) else null,
                shape = CommsCordCutCorners,
            ) {
                Row(
                    modifier = Modifier.selectable(selected, role = Role.Tab, onClick = { onTabChanged(target) })
                        .heightIn(min = 48.dp).padding(horizontal = 6.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.spacedBy(5.dp, Alignment.CenterHorizontally),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    DoubleSlash(accent, Modifier.size(width = 12.dp, height = 10.dp))
                    Text(
                        stringResource(target.label),
                        color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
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
private fun DoubleSlash(color: Color, modifier: Modifier) {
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
