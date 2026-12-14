package com.overdrive.app.ui

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.overdrive.app.R
import com.overdrive.app.discord.DiscordDelivery
import com.overdrive.app.discord.DiscordPresenceStatus
import com.overdrive.app.discord.discordTrack
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.formatDuration
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun DriveScreen(
    state: DriveState,
    delivery: DiscordDelivery,
    firstDrive: Boolean,
    wide: Boolean,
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
) {
    var readings by rememberSaveable(state.startedAtMillis) { mutableStateOf(false) }
    var editing by rememberSaveable(state.startedAtMillis) { mutableStateOf(state.mode == DriveMode.Demo) }
    var trackHelp by rememberSaveable(state.startedAtMillis) { mutableStateOf(false) }
    val demo = state.mode == DriveMode.Demo
    val live = state.mode == DriveMode.Live
    val canCollapse = state.isActive && !wide
    val glance = canCollapse && !editing
    // Expand once on a failed send, then respect the user's choice during automatic retries.
    var revealedFailure by rememberSaveable(state.startedAtMillis) { mutableStateOf(false) }
    LaunchedEffect(state.startedAtMillis, delivery.status) {
        if (delivery.status == DiscordPresenceStatus.Failed && !revealedFailure) {
            editing = true
            revealedFailure = true
        }
    }
    val scroll = key(state.startedAtMillis) { rememberScrollState() }

    ScreenBody(CommsCordTab.Live, state.mode, wide, glance, scroll) {
        Panes(wide, first = {
            Column(verticalArrangement = Arrangement.spacedBy(7.dp)) {
                DiscordPreview(state, delivery, glance)
                if (!state.isActive) {
                    DriveHint(
                        if (firstDrive) DriveIcon.Pin else DriveIcon.Shield,
                        if (firstDrive) R.string.first_drive_title else R.string.next_drive,
                        if (firstDrive) R.string.first_drive_detail else R.string.next_drive_detail,
                    ) {
                        TextButton(onClick = onDemo, contentPadding = PaddingValues(0.dp)) {
                            Symbol(DriveIcon.Play, size = 15.dp)
                            Spacer(Modifier.width(6.dp))
                            Text(stringResource(if (firstDrive) R.string.demo_first else R.string.try_demo))
                        }
                    }
                } else if (demo && !glance) {
                    DriveHint(DriveIcon.Phone, R.string.sample_data, R.string.sample_detail)
                }
            }
        }, second = {
            Column {
                if (glance) {
                    Row(
                        Modifier.padding(vertical = 10.dp),
                        horizontalArrangement = Arrangement.spacedBy(7.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Symbol(if (state.shareRoadName) DriveIcon.Pin else DriveIcon.Lock)
                        Text(stringResource(if (state.shareRoadName) R.string.road_shared else R.string.road_private),
                            style = MaterialTheme.typography.bodyMedium)
                    }
                    HorizontalDivider()
                }
                if (canCollapse) {
                    TextButton(
                        onClick = { editing = !editing },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp),
                        contentPadding = PaddingValues(0.dp),
                    ) {
                        Symbol(DriveIcon.Settings)
                        Spacer(Modifier.width(8.dp))
                        Text(stringResource(if (glance) R.string.edit_fields else R.string.hide_fields))
                        Spacer(Modifier.weight(1f))
                        Symbol(if (glance) DriveIcon.Down else DriveIcon.Up)
                    }
                    HorizontalDivider()
                }
                if (!glance) {
                    CommsCordLabel(R.string.activity_fields, Modifier.padding(vertical = 5.dp))
                    SharingOption(DriveIcon.Speed, R.string.share_speed, state.shareSpeed, onShareSpeedChanged, value = state.speedKmh)
                    if (live && state.shareSpeed && state.gps !is SpeedUpdate.Reading) {
                        FieldHelp { LocationHelp(state.gps, onEnableSpeed, onLocationSettings, onAppSettings) }
                    }
                    HorizontalDivider()
                    SharingOption(DriveIcon.Limit, R.string.share_mapped_limit, state.shareMappedLimit,
                        onShareMappedLimitChanged, value = state.mappedLimitKmh)
                    if (live && state.shareMappedLimit && state.mappedLimitKmh == null) {
                        FieldHelp { SupportingText(if (state.gps is SpeedUpdate.Reading) R.string.mapped_limit_unavailable
                            else R.string.mapped_limit_waiting_for_location) }
                    }
                    HorizontalDivider()
                    val road = when {
                        !state.isActive -> stringResource(if (state.shareRoadName) R.string.next_only else R.string.default_off)
                        state.currentRoadName == null -> stringResource(if (state.shareRoadName) R.string.road_waiting else R.string.road_name_unavailable)
                        else -> stringResource(R.string.road_summary, state.currentRoadName.orEmpty(),
                            stringResource(if (state.shareRoadName) R.string.this_drive else R.string.excluded))
                    }
                    SharingOption(DriveIcon.Route, R.string.share_road_name, state.shareRoadName, onShareRoadNameChanged,
                        detail = road, locked = !state.shareRoadName)
                    HorizontalDivider()
                    val needsTrack = !demo && (!trackAccessGranted || state.music == MusicStatus.AccessRequired)
                    SharingOption(
                        DriveIcon.Music, R.string.share_music, state.shareMusic,
                        onChange = { enabled ->
                            if (enabled && needsTrack) trackHelp = true else onShareMusicChanged(enabled)
                        },
                        detail = when {
                            needsTrack -> stringResource(R.string.track_permission)
                            live && state.shareMusic && state.music == MusicStatus.Unavailable -> stringResource(R.string.nothing_playing)
                            else -> null
                        },
                    )
                    if (needsTrack && state.shareMusic) TrackAccessHelp(onEnableMusic)
                }
                if (state.isActive) {
                    FlowRow(
                        Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        TextButton(onClick = { readings = true }, contentPadding = PaddingValues(0.dp)) {
                            Text(stringResource(R.string.device_readings), style = MaterialTheme.typography.labelMedium)
                            Symbol(DriveIcon.Right, size = 16.dp)
                        }
                        if (live && (state.currentRoadName != null || state.mappedLimitKmh != null)) {
                            Box(Modifier.heightIn(min = 48.dp), contentAlignment = Alignment.Center) { RoadMapAttribution() }
                        }
                    }
                }
            }
        })
    }
    if (readings && state.isActive) {
        ModalBottomSheet(onDismissRequest = { readings = false }, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
            Column(Modifier.verticalScroll(rememberScrollState()).padding(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                SectionTitle(R.string.device_readings)
                DriveMetrics(state, onSpeedChanged, onEnableSpeed, onLocationSettings, onAppSettings)
                SectionTitle(R.string.current_road)
                Text(state.currentRoadName ?: stringResource(R.string.road_name_unavailable))
                if (live) {
                    RoadMapAttribution()
                    MusicSection(state.music, onEnableMusic)
                } else state.track?.let { TrackText(it) }
            }
        }
    }
    if (trackHelp) PassengerSheet(
        R.string.settings_track_detection, onDismiss = { trackHelp = false },
        action = R.string.enable_music, onConfirm = { trackHelp = false; onEnableMusic() },
    ) {
        Text(stringResource(R.string.music_access_rationale))
        Text(stringResource(R.string.music_after_access))
    }
}

@Composable
internal fun DriveAction(
    mode: DriveMode?,
    discordStatus: DiscordPresenceStatus,
    onStart: () -> Unit,
    onStop: () -> Unit,
) {
    val buttonSize = Modifier.fillMaxWidth().heightIn(min = 50.dp)
    if (mode == null) {
        Button(onClick = onStart, modifier = buttonSize, shape = CommsCordCutCorners, contentPadding = PaddingValues(10.dp)) {
            val label = if (discordStatus == DiscordPresenceStatus.Unavailable) R.string.start_session else R.string.start_discord_session
            Text(stringResource(label), Modifier.weight(1f, fill = false), textAlign = TextAlign.Center, fontWeight = FontWeight.Bold)
            Spacer(Modifier.width(8.dp))
            Symbol(DriveIcon.Arrow, size = 17.dp)
        }
    } else {
        Button(
            onClick = onStop,
            modifier = buttonSize,
            shape = CommsCordCutCorners,
            colors = ButtonDefaults.buttonColors(
                containerColor = if (mode == DriveMode.Demo) CommsCordCobalt else CommsCordAmber,
                contentColor = MaterialTheme.colorScheme.onSecondary,
            ),
        ) {
            val label = if (mode == DriveMode.Demo) R.string.end_demo else R.string.end_session
            Symbol(DriveIcon.Stop, size = 17.dp)
            Spacer(Modifier.width(6.dp))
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
            if (state.mode == DriveMode.Demo) {
                val sliderLabel = stringResource(R.string.speed_slider)
                Slider(
                    value = state.sampleSpeedKmh.toFloat(),
                    onValueChange = { onSpeedChanged(it.roundToInt()) },
                    valueRange = 0f..120f,
                    modifier = Modifier.semantics { contentDescription = sliderLabel },
                )
            } else {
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
private fun SharingOption(
    icon: DriveIcon, @StringRes label: Int, checked: Boolean, onChange: (Boolean) -> Unit,
    value: Int? = null, detail: String? = null, locked: Boolean = false,
) {
    Row(
        Modifier.fillMaxWidth().toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 53.dp).padding(vertical = 6.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        val soft = MaterialTheme.colorScheme.onSurfaceVariant
        Symbol(icon, if (checked) CommsCordCobalt else soft)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(stringResource(label), style = MaterialTheme.typography.labelLarge)
            if (detail != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                if (locked) Symbol(DriveIcon.Lock, soft, 13.dp)
                Text(detail, style = MaterialTheme.typography.bodySmall, color = soft)
            }
        }
        if (value != null) Text(stringResource(R.string.reading_kmh, value), style = MaterialTheme.typography.bodySmall, color = soft)
        Switch(
            checked = checked, onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = CommsCordCobalt,
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                uncheckedTrackColor = MaterialTheme.colorScheme.surfaceVariant,
                uncheckedThumbColor = soft,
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
