package com.overdrive.app.ui

import android.content.ClipData
import android.content.ClipboardManager
import android.os.Build
import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.overdrive.app.R
import com.overdrive.app.location.SpeedUpdate
import com.overdrive.app.media.MusicStatus
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.formatDuration
import kotlin.math.roundToInt

@Composable
fun DriveScreen(
    state: DriveState,
    hasOfflineMaps: Boolean,
    onOpenMaps: () -> Unit,
    onStart: () -> Unit,
    onDemo: () -> Unit,
    onStop: () -> Unit,
    onSpeedChanged: (Int) -> Unit,
    onShareSpeedChanged: (Boolean) -> Unit,
    onShareMappedLimitChanged: (Boolean) -> Unit,
    onShareMusicChanged: (Boolean) -> Unit,
    onEnableSpeed: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
    onEnableMusic: () -> Unit,
) {
    Scaffold(
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier.navigationBarsPadding().padding(horizontal = 24.dp, vertical = 8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Button(
                        onClick = if (state.isActive) onStop else onStart,
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(16.dp),
                    ) {
                        val label = when (state.mode) {
                            DriveMode.Live -> R.string.end_session
                            DriveMode.Demo -> R.string.end_demo
                            null -> R.string.start_session
                        }
                        Text(stringResource(label), modifier = Modifier.padding(vertical = 8.dp))
                    }
                    if (!state.isActive) {
                        TextButton(onClick = onDemo) { Text(stringResource(R.string.try_demo)) }
                    }
                }
            }
        },
    ) { insets ->
        Column(
            modifier = Modifier.fillMaxSize().padding(insets)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(22.dp),
        ) {
            Text(
                stringResource(R.string.brand),
                color = CommsCordLime,
                fontWeight = FontWeight.Black,
                fontSize = 21.sp,
            )
            val title = when (state.mode) {
                DriveMode.Live -> R.string.active_title
                DriveMode.Demo -> R.string.demo_title
                null -> R.string.ready_title
            }
            Text(
                stringResource(title),
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )
            if (state.isActive) {
                DriveMetrics(state, hasOfflineMaps, onSpeedChanged, onEnableSpeed, onLocationSettings, onAppSettings)
                PresenceSection(state)
            } else {
                TextButton(onClick = onOpenMaps) { Text(stringResource(R.string.offline_maps)) }
                SupportingText(R.string.maps_ready_hint)
            }
            if (state.isActive) {
                if (state.mode == DriveMode.Live) {
                    MusicSection(state.music, onEnableMusic)
                }
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    SectionTitle(R.string.preview_settings)
                    SharingOption(R.string.share_speed, state.shareSpeed, onShareSpeedChanged)
                    HorizontalDivider()
                    SharingOption(R.string.share_mapped_limit, state.shareMappedLimit, onShareMappedLimitChanged)
                    HorizontalDivider()
                    SharingOption(R.string.share_music, state.shareMusic, onShareMusicChanged)
                }
            }
        }
    }
}

@Composable
private fun DriveMetrics(
    state: DriveState,
    hasOfflineMaps: Boolean,
    onSpeedChanged: (Int) -> Unit,
    onEnableSpeed: () -> Unit,
    onLocationSettings: () -> Unit,
    onAppSettings: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(24.dp), color = MaterialTheme.colorScheme.surface) {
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
                    fontFamily = FontFamily.Monospace,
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
                SupportingText(if (hasOfflineMaps) R.string.mapped_limit_unavailable else R.string.mapped_limit_needs_map)
            }
            if (state.mode == DriveMode.Live && mappedLimit != null) {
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
            } else {
                when (state.gps) {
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
private fun PresenceSection(state: DriveState) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(R.string.preview_heading)
        if (state.isActive) {
            val details = presenceDetails(state)
            Card(
                colors = CardDefaults.cardColors(containerColor = Color(0xFF25262E)),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(color = MaterialTheme.colorScheme.background, shape = RoundedCornerShape(12.dp)) {
                        Box(Modifier.size(52.dp), contentAlignment = Alignment.Center) {
                            Text("//", color = CommsCordLime, fontWeight = FontWeight.Black, fontSize = 24.sp)
                        }
                    }
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        SupportingText(R.string.playing)
                        Text(stringResource(R.string.app_name), fontWeight = FontWeight.Bold)
                        Text(
                            details,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        state.presenceTrack?.let { TrackText(it) }
                        Text(
                            stringResource(R.string.elapsed, formatDuration(state.elapsedSeconds)),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            if (state.mode == DriveMode.Live) {
                val track = state.presenceTrack?.let { trackLabel(it) }
                CopyStatusButton(listOfNotNull(details, track).joinToString(" · "))
            }
        }
    }
}

@Composable
private fun presenceDetails(state: DriveState): String {
    val speed = state.presenceSpeedKmh
    val limit = state.presenceMappedLimitKmh
    return when {
        speed != null && limit != null -> stringResource(R.string.driving_speed_and_limit, speed, limit)
        speed != null -> stringResource(R.string.driving_speed, speed)
        limit != null -> stringResource(R.string.on_the_road_with_limit, limit)
        else -> stringResource(R.string.on_the_road)
    }
}

@Composable
private fun CopyStatusButton(status: String) {
    val context = LocalContext.current
    val label = stringResource(R.string.copy_status)
    TextButton(onClick = {
        val singleLine = status.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.joinToString(" ")
        val cut = singleLine.take(119).trimEnd()
        val text = if (singleLine.length <= 120) singleLine else cut.dropLastWhile { it.isHighSurrogate() } + "…"
        context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText(label, text))
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            Toast.makeText(context, R.string.status_copied, Toast.LENGTH_SHORT).show()
        }
    }) { Text(label) }
}

@Composable
private fun MusicSection(music: MusicStatus, onEnableMusic: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        SectionTitle(R.string.now_playing)
        when (music) {
            MusicStatus.AccessRequired -> {
                SupportingText(R.string.music_access_rationale)
                TextButton(onClick = onEnableMusic) { Text(stringResource(R.string.enable_music)) }
            }
            MusicStatus.Unavailable -> SupportingText(R.string.nothing_playing)
            is MusicStatus.Playing -> TrackText(music)
        }
    }
}

@Composable
private fun TrackText(track: MusicStatus.Playing) {
    Text(trackLabel(track), style = MaterialTheme.typography.bodyMedium)
}

@Composable
private fun trackLabel(track: MusicStatus.Playing): String {
    val artist = track.artist
    return if (artist == null) track.title else stringResource(R.string.track_with_artist, artist, track.title)
}

@Composable
private fun SharingOption(label: Int, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth()
            .toggleable(value = checked, role = Role.Switch, onValueChange = onCheckedChange)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(stringResource(label), modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = null)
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
            hasOfflineMaps = false,
            onOpenMaps = {},
            onStart = {},
            onDemo = {},
            onStop = {},
            onSpeedChanged = {},
            onShareSpeedChanged = {},
            onShareMappedLimitChanged = {},
            onShareMusicChanged = {},
            onEnableSpeed = {},
            onLocationSettings = {},
            onAppSettings = {},
            onEnableMusic = {},
        )
    }
}
