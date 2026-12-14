package com.overdrive.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.overdrive.app.R
import com.overdrive.app.model.DriveMode

@Composable
internal fun SettingsScreen(
    mode: DriveMode?,
    wide: Boolean,
    trackAccess: Boolean,
    locationEnabled: Boolean,
    precise: Boolean,
    notifications: Boolean,
    onOpenMaps: () -> Unit,
    onEnableMusic: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
) {
    ScreenBody(CommsCordTab.Settings, mode, wide) {
        Panes(wide, first = {
            Column {
                CommsCordLabel(R.string.settings_device_setup, Modifier.padding(vertical = 8.dp))
                SettingsRow(DriveIcon.Music, R.string.settings_track_detection,
                    stringResource(if (trackAccess) R.string.track_access_on else R.string.track_permission), onEnableMusic)
                SettingsRow(DriveIcon.Pin, R.string.settings_device_location,
                    stringResource(if (locationEnabled) R.string.location_on else R.string.location_off), onLocationSettings)
                SettingsRow(DriveIcon.Settings, R.string.app_permissions,
                    stringResource(
                        R.string.permission_detail,
                        stringResource(if (precise) R.string.location_allowed else R.string.location_required),
                        stringResource(if (notifications) R.string.notifications_on else R.string.notifications_off),
                    ), onAppSettings)
            }
        }, second = {
            Column {
                CommsCordLabel(R.string.settings_road_data, Modifier.padding(vertical = 8.dp))
                SettingsRow(DriveIcon.Map, R.string.offline_maps, stringResource(R.string.settings_offline_maps_detail), onOpenMaps)
                Spacer(Modifier.height(16.dp))
                DriveHint(DriveIcon.Info, R.string.settings_discord_visibility, R.string.settings_discord_visibility_detail)
            }
        })
    }
}

@Composable
private fun SettingsRow(icon: DriveIcon, label: Int, detail: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(role = Role.Button, onClick = onClick).heightIn(min = 66.dp).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Symbol(icon, CommsCordCobalt)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Symbol(DriveIcon.Right, CommsCordCobalt)
    }
    HorizontalDivider()
}
