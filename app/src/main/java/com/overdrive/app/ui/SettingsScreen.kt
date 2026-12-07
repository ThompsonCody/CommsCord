package com.overdrive.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.overdrive.app.R

@Composable
internal fun SettingsScreen(
    onOpenMaps: () -> Unit,
    onEnableMusic: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier.fillMaxWidth().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp),
    ) {
        SettingsGroup(R.string.settings_discord_visibility) {
            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = CommsCordCutCorners,
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            ) {
                Text(
                    stringResource(R.string.settings_discord_visibility_detail),
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        SettingsGroup(R.string.settings_device_setup) {
            SettingsRow(R.string.settings_track_detection, R.string.settings_track_detail, onEnableMusic)
            SettingsRow(R.string.settings_device_location, R.string.settings_location_detail, onLocationSettings)
            SettingsRow(R.string.app_permissions, R.string.settings_permissions_detail, onAppSettings)
        }
        SettingsGroup(R.string.settings_road_data) {
            SettingsRow(R.string.offline_maps, R.string.settings_offline_maps_detail, onOpenMaps)
        }
    }
}

@Composable
private fun SettingsGroup(@StringRes label: Int, content: @Composable () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        CommsCordSectionLabel(label)
        content()
    }
}

@Composable
private fun SettingsRow(@StringRes label: Int, @StringRes detail: Int, onClick: () -> Unit) {
    Surface(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().semantics { role = Role.Button },
        shape = CommsCordCutCorners,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(stringResource(label), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(detail),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            SettingsChevron()
        }
    }
}

@Composable
private fun SettingsChevron() {
    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    Canvas(Modifier.size(16.dp)) {
        val startX = size.width * if (isRtl) 0.7f else 0.3f
        val endX = size.width - startX
        val tip = Offset(endX, center.y)
        drawLine(CommsCordCobalt, Offset(startX, size.height * 0.2f), tip, strokeWidth = 1.5.dp.toPx())
        drawLine(CommsCordCobalt, tip, Offset(startX, size.height * 0.8f), strokeWidth = 1.5.dp.toPx())
    }
}
