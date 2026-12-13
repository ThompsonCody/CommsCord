package com.overdrive.app.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.overdrive.app.R
import com.overdrive.app.artwork.ArtworkIssue
import com.overdrive.app.artwork.ArtworkStudio
import com.overdrive.app.artwork.ArtworkStudioState
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.DriveMode
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.PresenceArtwork
import com.overdrive.app.model.RegionalPhoto
import com.overdrive.app.model.SceneStatus
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

@Composable
internal fun ArtworkScreen(
    drive: DriveState,
    studio: ArtworkStudio,
    onChoose: (PresenceArtwork, Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val editor by studio.state.collectAsStateWithLifecycle()
    var detail by rememberSaveable { mutableStateOf<PresenceArtwork?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        uri?.let(studio::importCar)
    }
    val back = {
        detail = null
        studio.clearIssue()
    }
    BackHandler(enabled = detail != null, onBack = back)
    val scroll = key(detail) { rememberScrollState() }
    Column(
        modifier = modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        detail?.let { choice ->
            TextButton(onClick = back) { Text(stringResource(R.string.artwork_back)) }
            CommsCordSectionLabel(choice.label)
        }
        when (detail) {
            null -> {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        stringResource(R.string.artwork_tab),
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        stringResource(R.string.artwork_picker_detail),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                CurrentArtwork(drive)
                ArtworkProgress(editor)
                CommsCordLabel(R.string.artwork_choice)
                PresenceArtwork.entries.forEach { choice ->
                    ArtworkChoice(choice, drive, editor.configured, onOpen = { detail = choice })
                }
            }
            PresenceArtwork.CommsCord -> {
                ArtworkProgress(editor)
                ArtworkFrame(ArtworkImageRef.AppIcon)
                ArtworkApply(
                    selected = drive.artwork == PresenceArtwork.CommsCord,
                    enabled = editor.working == null,
                    onUse = { onChoose(PresenceArtwork.CommsCord, false) },
                )
            }
            PresenceArtwork.RoadScene -> RoadArtworkDetail(drive, editor, onChoose)
            PresenceArtwork.MyCar -> CarArtworkDetail(
                drive, editor, studio,
                onPick = { picker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)) },
                onUseSaved = { onChoose(PresenceArtwork.MyCar, false) },
            )
        }
    }
}

@Composable
private fun CurrentArtwork(drive: DriveState) {
    val image = drive.presenceArtwork
    val detail = when {
        image != ArtworkImageRef.AppIcon -> null
        drive.artwork == PresenceArtwork.RoadScene && drive.useRegionalRoad -> R.string.artwork_road_fallback
        drive.artwork != PresenceArtwork.CommsCord -> R.string.artwork_custom_fallback
        else -> R.string.artwork_icon_current
    }
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CommsCordCutCorners,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, CommsCordLine),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            CommsCordLabel(R.string.artwork_current, color = CommsCordAmber)
            Row(
                Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                ArtworkImage(image, Modifier.size(62.dp), description = null)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(stringResource(image.label), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    if (detail != null) Text(
                        stringResource(detail),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

@Composable
private fun ArtworkChoice(artwork: PresenceArtwork, drive: DriveState, photoPublishing: Boolean, onOpen: () -> Unit) {
    val selected = drive.artwork == artwork
    val selectedLabel = stringResource(R.string.artwork_selected)
    val description = when (artwork) {
        PresenceArtwork.CommsCord -> R.string.artwork_icon_detail
        PresenceArtwork.RoadScene -> R.string.artwork_road_detail
        PresenceArtwork.MyCar -> if (photoPublishing || drive.carArtwork != null) {
            R.string.artwork_car_detail
        } else {
            R.string.artwork_photo_publishing_required
        }
    }
    Surface(
        onClick = onOpen,
        modifier = Modifier.fillMaxWidth().semantics { if (selected) stateDescription = selectedLabel },
        shape = CommsCordCutCorners,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, if (selected) CommsCordAmber else CommsCordLine),
    ) {
        Row(
            Modifier.padding(10.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val saved = drive.artworkFor(artwork)
            val image = if (artwork == PresenceArtwork.RoadScene && saved == ArtworkImageRef.AppIcon) {
                RegionalPhoto.forRegion("ca-bc-kamloops")?.image
            } else saved
            if (image != null) ArtworkImage(image, Modifier.size(44.dp), description = null)
            else Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.artwork_add), style = MaterialTheme.typography.titleLarge, color = CommsCordCobalt)
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(artwork.label), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                Text(
                    stringResource(description),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selected) Text(stringResource(R.string.artwork_check), color = CommsCordAmber)
        }
    }
}

@Composable
private fun RoadArtworkDetail(
    drive: DriveState,
    editor: ArtworkStudioState,
    onChoose: (PresenceArtwork, Boolean) -> Unit,
) {
    val mode = PresenceArtwork.RoadScene
    val canEdit = editor.working == null
    val isSelected = drive.artwork == mode
    Text(stringResource(R.string.artwork_auto_title), style = MaterialTheme.typography.titleLarge)
    Text(stringResource(R.string.artwork_auto_detail), style = MaterialTheme.typography.bodyMedium)
    drive.regionalImage?.let { ArtworkFrame(it) }
    RegionalPhoto.forRegion(drive.region)?.let { photo ->
        val uriHandler = LocalUriHandler.current
        TextButton(onClick = { uriHandler.openUri(photo.source) }) {
            Text(stringResource(R.string.artwork_region_credit, photo.credit))
        }
    }
    val status = when {
        !isSelected || !drive.useRegionalRoad -> null
        drive.mode != DriveMode.Live || drive.region == null -> R.string.artwork_regional_waiting
        drive.regionalImage != null -> null
        !editor.configured -> R.string.artwork_regional_unavailable
        drive.sceneStatus == SceneStatus.Unavailable -> R.string.artwork_regional_unavailable
        else -> R.string.artwork_regional_loading
    }
    if (status != null) Text(stringResource(status), Modifier.semantics { liveRegion = LiveRegionMode.Polite })
    val activeScene = drive.mode == DriveMode.Live && drive.regionalImage != null
    ArtworkApply(
        selected = isSelected && drive.useRegionalRoad,
        enabled = canEdit,
        label = R.string.artwork_use_auto,
        selectedLabel = if (activeScene) R.string.artwork_in_use else R.string.artwork_selected,
    ) { onChoose(mode, true) }

    ArtworkProgress(editor)
    val saved = drive.generatedRoadArtwork
    if (saved != null) {
        ArtworkFrame(saved)
        ArtworkApply(isSelected && !drive.useRegionalRoad, canEdit, R.string.artwork_use_saved) { onChoose(mode, false) }
    }
}

@Composable
private fun CarArtworkDetail(
    drive: DriveState,
    editor: ArtworkStudioState,
    studio: ArtworkStudio,
    onPick: () -> Unit,
    onUseSaved: () -> Unit,
) {
    val mode = PresenceArtwork.MyCar
    val canEdit = editor.working == null
    Text(stringResource(R.string.artwork_car_import_detail), style = MaterialTheme.typography.bodyMedium)
    ArtworkButton(R.string.artwork_choose_photo, canEdit, onPick)
    val photo = editor.carPhoto
    val saved = drive.carArtwork
    if (!editor.configured) Text(stringResource(R.string.artwork_build_unavailable))
    ArtworkProgress(editor)
    if (photo != null) {
        ArtworkFrame(photo.asArtwork(R.string.artwork_style_original))
        if (photo != editor.publishedCarDraft) {
            PublishArtwork(editor, canEdit) { studio.publish(mode, photo) }
        }
    }
    if (saved != null) {
        if (editor.publishedCarDraft != photo || photo == null) {
            Text(stringResource(R.string.artwork_saved_car), style = MaterialTheme.typography.titleMedium)
            ArtworkFrame(saved)
        }
        ArtworkApply(drive.artwork == mode, canEdit, R.string.artwork_use_saved, onUse = onUseSaved)
    }
}

@Composable
private fun ArtworkProgress(editor: ArtworkStudioState) {
    val label = editor.working?.label ?: when (editor.issue) {
        ArtworkIssue.DailyLimit -> R.string.artwork_error_daily
        ArtworkIssue.Input -> R.string.artwork_error_input
        ArtworkIssue.Safety -> R.string.artwork_error_safety
        ArtworkIssue.Busy -> R.string.artwork_error_busy
        ArtworkIssue.Unavailable -> R.string.artwork_error_unavailable
        ArtworkIssue.Photo -> R.string.artwork_error_photo
        null -> return
    }
    Text(
        text = stringResource(label),
        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite },
        style = MaterialTheme.typography.bodyMedium,
        color = if (editor.working != null) CommsCordAmber else MaterialTheme.colorScheme.error,
    )
}

@Composable
private fun PublishArtwork(editor: ArtworkStudioState, canEdit: Boolean, onPublish: () -> Unit) {
    var confirm by rememberSaveable { mutableStateOf(false) }
    ArtworkButton(R.string.artwork_choose, editor.configured && canEdit) { confirm = true }
    if (confirm) AlertDialog(
        onDismissRequest = { confirm = false },
        title = { Text(stringResource(R.string.artwork_publish_title)) },
        text = { Text(stringResource(R.string.artwork_publish_detail)) },
        confirmButton = {
            TextButton(onClick = { confirm = false; onPublish() }) { Text(stringResource(R.string.artwork_publish)) }
        },
        dismissButton = {
            TextButton(onClick = { confirm = false }) { Text(stringResource(android.R.string.cancel)) }
        },
    )
}

@Composable
private fun ArtworkApply(
    selected: Boolean,
    enabled: Boolean,
    @StringRes label: Int = R.string.artwork_choose,
    @StringRes selectedLabel: Int = R.string.artwork_in_use,
    onUse: () -> Unit,
) {
    if (selected) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CommsCordCutCorners,
            border = BorderStroke(1.dp, CommsCordAmber),
            color = MaterialTheme.colorScheme.surface,
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.artwork_check), color = CommsCordAmber)
                Text(stringResource(selectedLabel), color = CommsCordAmber)
            }
        }
    } else ArtworkButton(label, enabled, onUse)
}

@Composable
private fun ArtworkButton(@StringRes label: Int, enabled: Boolean, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
        shape = CommsCordCutCorners,
    ) {
        Text(stringResource(label), fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun ArtworkFrame(image: ArtworkImageRef) {
    Surface(
        modifier = Modifier.widthIn(max = 292.dp).fillMaxWidth(),
        shape = CommsCordCutCorners,
        border = BorderStroke(1.dp, CommsCordCobalt),
        color = MaterialTheme.colorScheme.surface,
    ) {
        ArtworkImage(image, Modifier.fillMaxWidth().aspectRatio(1f), stringResource(image.label))
    }
}

@Composable
internal fun ArtworkImage(artwork: ArtworkImageRef, modifier: Modifier, description: String?) {
    val path = artwork.localPath
    if (path == null) {
        Image(painterResource(artwork.drawable), description, modifier, contentScale = ContentScale.Crop)
    } else {
        val bitmap by produceState<ImageBitmap?>(null, path) {
            value = withContext(Dispatchers.IO) { BitmapFactory.decodeFile(path)?.asImageBitmap() }
        }
        val picture = bitmap
        if (picture != null) Image(picture, description, modifier, contentScale = ContentScale.Crop)
        else Box(modifier)
    }
}

private fun File.asArtwork(@StringRes label: Int) = ArtworkImageRef("", label, localPath = path)
