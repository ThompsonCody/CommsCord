package com.overdrive.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.overdrive.app.R
import com.overdrive.app.discord.DiscordPresenceStatus
import com.overdrive.app.discord.discordTrack
import com.overdrive.app.discord.formatDiscordActivity
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.formatDuration
import kotlin.math.roundToInt

@Composable
internal fun DriveScreen(
    state: DriveState,
    discordStatus: DiscordPresenceStatus,
    trackAccessGranted: Boolean,
    onDemo: () -> Unit,
    onSpeedChanged: (Int) -> Unit,
    onShareSpeedChanged: (Boolean) -> Unit,
    onShareMappedLimitChanged: (Boolean) -> Unit,
    onShareRoadNameChanged: (Boolean) -> Unit,
    onShareMusicChanged: (Boolean) -> Unit,
    onEnableSpeed: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
    onEnableMusic: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var showReadings by rememberSaveable(state.mode) { mutableStateOf(false) }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        DiscordPreview(state, discordStatus)
        if (state.isActive) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                CommsCordLabel(R.string.current_road)
                Text(
                    state.currentRoadName ?: stringResource(R.string.road_name_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (state.mode == DriveMode.Live && state.currentRoadName != null) RoadMapAttribution()
            }
        }
        Column {
            CommsCordLabel(R.string.activity_fields, Modifier.padding(bottom = 4.dp))
            SharingOption(R.string.share_speed, state.shareSpeed, onShareSpeedChanged)
            if (state.mode == DriveMode.Live && state.shareSpeed && state.gps !is SpeedUpdate.Reading) {
                FieldHelp {
                    LocationHelp(state.gps, onEnableSpeed, onLocationSettings, onAppSettings)
                }
            }
            HorizontalDivider(color = CommsCordLine)
            SharingOption(R.string.share_mapped_limit, state.shareMappedLimit, onShareMappedLimitChanged)
            if (state.mode == DriveMode.Live && state.shareMappedLimit && state.mappedLimitKmh == null) {
                FieldHelp {
                    SupportingText(
                        if (state.gps is SpeedUpdate.Reading) R.string.mapped_limit_unavailable
                        else R.string.mapped_limit_waiting_for_location,
                    )
                }
            }
            HorizontalDivider(color = CommsCordLine)
            SharingOption(R.string.share_road_name, state.shareRoadName, onShareRoadNameChanged)
            HorizontalDivider(color = CommsCordLine)
            SharingOption(R.string.share_music, state.shareMusic, onShareMusicChanged)
            if (state.shareMusic && state.mode != DriveMode.Demo) {
                if (!trackAccessGranted || state.music == MusicStatus.AccessRequired) {
                    FieldHelp { TrackAccessHelp(onEnableMusic) }
                } else if (state.mode == DriveMode.Live && state.music == MusicStatus.Unavailable) {
                    FieldHelp { SupportingText(R.string.nothing_playing) }
                }
            }
        }
        if (state.isActive) {
            val expansionState = stringResource(
                if (showReadings) R.string.device_readings_expanded else R.string.device_readings_collapsed,
            )
            TextButton(
                onClick = { showReadings = !showReadings },
                modifier = Modifier.semantics { stateDescription = expansionState },
                contentPadding = PaddingValues(0.dp),
            ) {
                Text(
                    stringResource(R.string.device_readings_disclosure),
                    modifier = Modifier.padding(end = 8.dp).rotate(if (showReadings) 90f else 0f)
                        .semantics { hideFromAccessibility() },
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(stringResource(R.string.device_readings), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (showReadings) {
                DriveMetrics(state, onSpeedChanged, onEnableSpeed, onLocationSettings, onAppSettings)
                if (state.mode == DriveMode.Live && (!state.shareMusic || state.music is MusicStatus.Playing)) {
                    MusicSection(state.music, onEnableMusic)
                }
            }
        } else {
            TextButton(onClick = onDemo, contentPadding = PaddingValues(0.dp)) {
                Text(stringResource(R.string.try_demo))
            }
        }
    }
}

@Composable
internal fun DriveAction(
    mode: DriveMode?,
    discordStatus: DiscordPresenceStatus,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val buttonSize = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    if (mode == null) {
        Button(onClick = onStart, modifier = buttonSize, shape = CommsCordCutCorners) {
            val label = if (discordStatus == DiscordPresenceStatus.Unavailable) R.string.start_session else R.string.start_discord_session
            Text(stringResource(label), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
        }
    } else {
        Button(
            onClick = onStop,
            modifier = buttonSize,
            shape = CommsCordCutCorners,
            colors = ButtonDefaults.buttonColors(
                containerColor = CommsCordAmber,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
            val label = if (mode == DriveMode.Demo) R.string.end_demo else R.string.end_session
            Text(stringResource(label), fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun DriveMetrics(
    state: DriveState,
    onSpeedChanged: (Int) -> Unit,
    onEnableSpeed: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
) {
    Surface(shape = CommsCordCutCorners, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.fillMaxWidth().padding(18.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.speed), style = MaterialTheme.typography.labelLarge)
                Text(
                    formatDuration(state.elapsedSeconds),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    fontFamily = CommsCordMono,
                )
            }
            val speed = state.speedKmh
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (speed == null) stringResource(R.string.speed_missing) else stringResource(R.string.speed_value, speed),
                    style = MaterialTheme.typography.displayLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(stringResource(R.string.speed_units), color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            val mappedLimit = state.mappedLimitKmh
            if (mappedLimit != null) {
                Text(
                    stringResource(R.string.mapped_limit_value, mappedLimit),
                    style = MaterialTheme.typography.titleSmall,
                )
            } else if (state.gps is SpeedUpdate.Reading) {
                SupportingText(R.string.mapped_limit_unavailable)
            }
            if (state.mode == DriveMode.Live && mappedLimit != null && state.currentRoadName == null) {
                RoadMapAttribution()
            }
            if (state.mode == DriveMode.Demo) {
                val sliderLabel = stringResource(R.string.speed_slider)
                Slider(
                    value = state.sampleSpeedKmh.toFloat(),
                    onValueChange = { onSpeedChanged(it.roundToInt()) },
                    valueRange = 0f..120f,
                    modifier = Modifier.semantics { contentDescription = sliderLabel },
                )
            } else if (!state.shareSpeed) {
                LocationHelp(state.gps, onEnableSpeed, onLocationSettings, onAppSettings)
            }
        }
    }
}

@Composable
private fun RoadMapAttribution() {
    val credit = stringResource(R.string.road_map_credit)
    val style = SpanStyle(textDecoration = TextDecoration.Underline)
    Text(
        text = buildAnnotatedString {
            withLink(LinkAnnotation.Url("https://www.openstreetmap.org/copyright", TextLinkStyles(style = style))) {
                append(credit)
            }
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun DiscordPreview(state: DriveState, status: DiscordPresenceStatus) {
    val activity = LocalResources.current.formatDiscordActivity(state)
    val (title, detail) = when {
        state.mode == DriveMode.Demo -> R.string.discord_preview_only to R.string.discord_demo_detail
        status == DiscordPresenceStatus.Unavailable -> R.string.discord_preview_only to R.string.discord_not_connected
        state.mode == null -> R.string.discord_idle to R.string.discord_idle_detail
        status == DiscordPresenceStatus.Sending -> R.string.discord_sending to null
        status == DiscordPresenceStatus.Accepted -> R.string.discord_update_accepted to null
        status == DiscordPresenceStatus.Failed -> R.string.discord_update_failed to R.string.discord_failed
        else -> R.string.discord_waiting to null
    }
    val accent = when (title) {
        R.string.discord_sending, R.string.discord_update_accepted -> CommsCordAmber
        R.string.discord_update_failed -> MaterialTheme.colorScheme.error
        else -> CommsCordCobalt
    }
    val border = if (accent == CommsCordCobalt) CommsCordLine else accent.copy(alpha = 0.6f)
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CommsCordCutCorners,
        border = BorderStroke(1.dp, border),
        color = MaterialTheme.colorScheme.surface,
    ) {
        Column(Modifier.padding(1.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(accent.copy(alpha = 0.10f))
                    .semantics { liveRegion = LiveRegionMode.Polite }
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(9.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.size(6.dp).rotate(45f).background(accent))
                Text(
                    stringResource(title),
                    style = MaterialTheme.typography.labelLarge,
                    fontFamily = CommsCordMono,
                    fontWeight = FontWeight.SemiBold,
                    color = accent,
                )
            }
            HorizontalDivider(color = CommsCordLine)
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                CommsCordLabel(R.string.preview_heading)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Surface(
                        modifier = Modifier.size(62.dp),
                        border = BorderStroke(1.dp, CommsCordLine),
                        color = Color.Transparent,
                    ) {
                        ArtworkImage(activity.artwork, Modifier.fillMaxSize(), stringResource(activity.artwork.label))
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(activity.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        Text(activity.details, style = MaterialTheme.typography.bodyMedium)
                        activity.track?.let { track ->
                            Text(
                                track,
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 3,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        activity.elapsedLabel?.let { elapsed ->
                            Text(
                                elapsed,
                                style = MaterialTheme.typography.bodySmall,
                                fontFamily = CommsCordMono,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }
            if (detail != null) {
                HorizontalDivider(color = CommsCordLine)
                Box(Modifier.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    SupportingText(detail)
                }
            }
        }
    }
}

@Composable
private fun FieldHelp(content: @Composable () -> Unit) {
    Column(Modifier.padding(bottom = 8.dp)) { content() }
}

@Composable
private fun LocationHelp(
    gps: SpeedUpdate,
    onEnableSpeed: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
) {
    when (gps) {
        SpeedUpdate.PermissionRequired -> {
            SupportingText(R.string.location_rationale)
            TextButton(onClick = onEnableSpeed) { Text(stringResource(R.string.enable_speed)) }
            TextButton(onClick = onAppSettings) { Text(stringResource(R.string.app_permissions)) }
        }
        SpeedUpdate.LocationOff -> {
            SupportingText(R.string.gps_off)
            TextButton(onClick = onLocationSettings) { Text(stringResource(R.string.location_settings)) }
        }
        SpeedUpdate.WaitingForFix -> SupportingText(R.string.gps_waiting)
        SpeedUpdate.Unavailable -> SupportingText(R.string.gps_unavailable)
        is SpeedUpdate.Reading -> Unit
    }
}

@Composable
private fun TrackAccessHelp(onEnableMusic: () -> Unit) {
    SupportingText(R.string.music_access_rationale)
    TextButton(onClick = onEnableMusic, contentPadding = PaddingValues(0.dp)) {
        Text(stringResource(R.string.enable_music))
    }
}

@Composable
private fun MusicSection(music: MusicStatus, onEnableMusic: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(R.string.now_playing)
        when (music) {
            MusicStatus.AccessRequired -> TrackAccessHelp(onEnableMusic)
            MusicStatus.Unavailable -> SupportingText(R.string.nothing_playing)
            is MusicStatus.Playing -> TrackText(music)
        }
    }
}

@Composable
private fun TrackText(track: MusicStatus.Playing) {
    Text(
        LocalResources.current.discordTrack(track),
        style = MaterialTheme.typography.bodyMedium,
    )
}

@Composable
private fun SharingOption(label: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .heightIn(min = 48.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = Color(0xFF225788),
                checkedBorderColor = CommsCordCobalt,
                checkedThumbColor = MaterialTheme.colorScheme.onSurface,
                uncheckedBorderColor = MaterialTheme.colorScheme.outline,
            ),
        )
    }
}

@Composable
private fun SectionTitle(label: Int) {
    Text(stringResource(label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
}

@Composable
private fun SupportingText(label: Int) {
    Text(
        stringResource(label),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Preview(showBackground = true, widthDp = 360, heightDp = 800)
@Composable
private fun DriveScreenPreview() {
    CommsCordTheme {
        DriveScreen(
            state = DriveState(shareMappedLimit = true).start(DriveMode.Demo, 0),
            discordStatus = DiscordPresenceStatus.Unavailable,
            trackAccessGranted = false,
            onDemo = {},
            onSpeedChanged = {},
            onShareSpeedChanged = {},
            onShareMappedLimitChanged = {},
            onShareRoadNameChanged = {},
            onShareMusicChanged = {},
            onEnableSpeed = {},
            onLocationSettings = {},
            onAppSettings = {},
            onEnableMusic = {},
        )
    }
}
