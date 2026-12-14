package com.overdrive.app.ui

import android.text.format.DateFormat
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.overdrive.app.R
import com.overdrive.app.discord.DiscordDelivery
import com.overdrive.app.discord.DiscordPresenceStatus.*
import com.overdrive.app.discord.formatDiscordActivity
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import java.util.Date

@Composable
internal fun DiscordPreview(state: DriveState, delivery: DiscordDelivery, glance: Boolean = false) {
    val card = LocalResources.current.formatDiscordActivity(state)
    val status = delivery.status
    val demo = state.mode == DriveMode.Demo
    val heading = when {
        demo -> R.string.sample_card
        status == Failed -> R.string.unconfirmed
        status == Sending || status == Waiting || status == ClearRequested -> R.string.next_card
        else -> R.string.preview_heading
    }
    val (title, icon) = when (status) {
        Ready -> R.string.nothing_sent to DriveIcon.Idle
        Unavailable -> R.string.discord_preview_only to DriveIcon.Phone
        Waiting -> R.string.discord_waiting to DriveIcon.Wait
        Sending -> R.string.discord_sending to DriveIcon.Live
        Accepted -> R.string.discord_update_accepted to DriveIcon.Check
        ClearRequested -> R.string.clear_requested to DriveIcon.Shield
        Failed -> R.string.discord_update_failed to DriveIcon.Alert
    }
    val color = when (status) {
        Accepted -> Color(0xFF79E5C0)
        Failed -> MaterialTheme.colorScheme.error
        Sending, Waiting, ClearRequested -> CommsCordAmber
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }
    val time = delivery.acceptedAtMillis?.let { DateFormat.getTimeFormat(LocalContext.current).format(Date(it)) }
    var details by rememberSaveable(state.startedAtMillis) { mutableStateOf(false) }
    val border = if (status == Failed) Color(0xFF92585D) else Color(0xFF37516F)
    Surface(
        Modifier.fillMaxWidth(), shape = CommsCordCutCorners,
        border = BorderStroke(1.dp, border),
    ) {
        val endColor = if (status == Failed) Color(0xFF291F2B) else MaterialTheme.colorScheme.surface
        Column(
            Modifier.background(Brush.linearGradient(listOf(Color(0xFF14273F), endColor)))
                .padding(horizontal = 14.dp).padding(top = 14.dp),
        ) {
            CommsCordLabel(heading)
            Row(Modifier.padding(vertical = if (glance) 18.dp else 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                ArtworkImage(card.artwork, Modifier.size(58.dp).clip(RoundedCornerShape(9.dp)), stringResource(card.artwork.label))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(card.name, style = MaterialTheme.typography.titleMedium, fontSize = if (glance) 20.sp else 18.sp, fontWeight = FontWeight.Bold)
                    Text(card.details, style = MaterialTheme.typography.bodyMedium)
                    card.track?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 3, overflow = TextOverflow.Ellipsis)
                    }
                    card.elapsedLabel?.let {
                        Text(it, Modifier.padding(top = 3.dp), style = MaterialTheme.typography.bodySmall,
                            fontFamily = CommsCordMono, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
            HorizontalDivider(color = border)
            Row(
                Modifier.fillMaxWidth().clickable(role = Role.Button) { details = true }
                    .heightIn(min = 48.dp).padding(vertical = 6.dp).semantics { liveRegion = LiveRegionMode.Polite },
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                Symbol(icon, color, 16.dp)
                Text(stringResource(title), Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, color = color, fontSize = 13.sp)
                if (status == Accepted && time != null) {
                    Text(time, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Symbol(DriveIcon.Right, MaterialTheme.colorScheme.onSurfaceVariant, 16.dp)
            }
            if (status == Failed || status == Unavailable && !demo) {
                Text(stringResource(if (status == Failed) R.string.failed_detail else R.string.discord_not_connected),
                    Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
    if (details) {
        val message = when (status) {
            Accepted -> R.string.accepted_detail
            Waiting, Sending -> R.string.waiting_detail
            ClearRequested -> R.string.clear_detail
            Failed -> R.string.failed_help
            Ready -> R.string.discord_idle_detail
            Unavailable -> if (demo) R.string.discord_demo_detail else R.string.discord_not_connected
        }
        PassengerSheet(title, onDismiss = { details = false }) {
            Text(stringResource(message))
            delivery.accepted?.let { accepted ->
                if (time != null) Text(stringResource(R.string.last_accepted, time))
                val names = listOfNotNull(
                    accepted.speedKmh?.let { R.string.share_speed },
                    accepted.mappedLimitKmh?.let { R.string.share_mapped_limit },
                    accepted.roadName?.let { R.string.share_road_name },
                    accepted.track?.let { R.string.share_music },
                )
                val resources = LocalResources.current
                Text(if (names.isEmpty()) stringResource(R.string.activity_only)
                    else stringResource(R.string.included, names.joinToString(", ") { resources.getString(it) }))
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PassengerSheet(
    title: Int, onDismiss: () -> Unit,
    action: Int = R.string.got_it, onConfirm: (() -> Unit)? = null,
    content: @Composable () -> Unit,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss, containerColor = MaterialTheme.colorScheme.surface,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(
            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp).padding(bottom = 18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(stringResource(title), style = MaterialTheme.typography.titleLarge)
            ProvideTextStyle(MaterialTheme.typography.bodyMedium) { content() }
            Button(onClick = onConfirm ?: onDismiss, shape = CommsCordCutCorners,
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) { Text(stringResource(action)) }
            if (onConfirm != null) TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(android.R.string.cancel))
            }
        }
    }
}

@Composable
internal fun DriveHint(icon: DriveIcon, title: Int, detail: Int, action: @Composable () -> Unit = {}) {
    Row(
        Modifier.fillMaxWidth().background(CommsCordCobalt).padding(start = 2.dp)
            .background(MaterialTheme.colorScheme.surface).padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Symbol(icon, CommsCordCobalt, 18.dp)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.labelLarge)
            Text(stringResource(detail), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            action()
        }
    }
}
