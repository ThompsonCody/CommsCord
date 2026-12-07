package com.overdrive.app.artwork

import android.content.ContentResolver
import android.net.Uri
import androidx.annotation.StringRes
import com.overdrive.app.R
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.PresenceArtwork
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal enum class CarStyle(val id: String, @get:StringRes val label: Int) {
    Original("original", R.string.artwork_style_original),
    Cinematic("cinematic", R.string.artwork_style_cinematic),
    Illustration("illustration", R.string.artwork_style_illustration),
    Pixel("pixel", R.string.artwork_style_pixel),
}

internal enum class ArtworkWork(@get:StringRes val label: Int) {
    Importing(R.string.artwork_importing),
    Generating(R.string.artwork_generating),
    Styling(R.string.artwork_styling),
    Publishing(R.string.artwork_publishing),
}

internal data class ArtworkStudioState(
    val configured: Boolean,
    val roadDraft: File? = null,
    val carPhoto: File? = null,
    val styledCar: File? = null,
    val styledAs: CarStyle? = null,
    val publishedCarDraft: File? = null,
    val working: ArtworkWork? = null,
    val issue: ArtworkIssue? = null,
) {
    fun carPreview(style: CarStyle): File? = when (style) {
        CarStyle.Original -> carPhoto
        styledAs -> styledCar
        else -> null
    }
}

internal class ArtworkStudio(
    private val store: ArtworkStore,
    private val resolver: ContentResolver,
    private val scope: CoroutineScope,
    private val onSelect: (PresenceArtwork, ArtworkImageRef) -> Unit,
) {
    private val mutableState = MutableStateFlow(ArtworkStudioState(configured = store.server != null))
    val state = mutableState.asStateFlow()

    init { store.clearOldDrafts() }

    fun clearIssue() = mutableState.update { it.copy(issue = null) }

    fun generate(prompt: String) {
        val text = prompt.trim()
        if (text.isEmpty() || text.length > ARTWORK_PROMPT_LIMIT) return
        val client = client() ?: return
        work(ArtworkWork.Generating) {
            val draft = withContext(Dispatchers.IO) { writeDraft { it.writeBytes(client.generateRoad(text)) } }
            val previous = state.value.roadDraft
            mutableState.update { it.copy(roadDraft = draft) }
            previous?.delete()
        }
    }

    fun importCar(uri: Uri) = work(ArtworkWork.Importing, fallback = ArtworkIssue.Photo) {
        val draft = withContext(Dispatchers.IO) { writeDraft { resolver.saveCarPhoto(uri, it) } }
        val previous = state.value
        mutableState.update { it.copy(carPhoto = draft, styledCar = null, styledAs = null, publishedCarDraft = null) }
        previous.carPhoto?.delete()
        previous.styledCar?.delete()
    }

    fun styleCar(style: CarStyle) {
        if (style == CarStyle.Original) return
        val photo = state.value.carPhoto ?: return
        val client = client() ?: return
        work(ArtworkWork.Styling) {
            val draft = withContext(Dispatchers.IO) { writeDraft { it.writeBytes(client.styleCar(photo, style)) } }
            val previous = state.value.styledCar
            mutableState.update { it.copy(styledCar = draft, styledAs = style) }
            previous?.delete()
        }
    }

    fun publish(mode: PresenceArtwork, draft: File) {
        if (mode == PresenceArtwork.CommsCord) return
        val client = client() ?: return
        work(ArtworkWork.Publishing) {
            val image = withContext(Dispatchers.IO) {
                val saved = store.copyForSelection(draft)
                try {
                    ArtworkImageRef(client.publish(saved), mode.label, localPath = saved.path)
                } catch (failure: Exception) {
                    saved.delete()
                    throw failure
                }
            }
            onSelect(mode, image)
            when (mode) {
                PresenceArtwork.RoadScene -> {
                    mutableState.update { it.copy(roadDraft = null) }
                    draft.delete()
                }
                PresenceArtwork.MyCar -> mutableState.update { it.copy(publishedCarDraft = draft) }
                PresenceArtwork.CommsCord -> Unit
            }
        }
    }

    private fun client(): ArtworkClient? {
        val server = store.server
        if (server == null) mutableState.update { it.copy(issue = ArtworkIssue.Unavailable) }
        return server?.let { ArtworkClient(it, store.installationId) }
    }

    private fun work(operation: ArtworkWork, fallback: ArtworkIssue = ArtworkIssue.Unavailable, action: suspend () -> Unit) {
        if (state.value.working != null) return
        mutableState.update { it.copy(working = operation, issue = null) }
        scope.launch {
            try {
                action()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (failure: ArtworkRequestException) {
                mutableState.update { it.copy(issue = failure.issue) }
            } catch (_: Exception) {
                mutableState.update { it.copy(issue = fallback) }
            } finally {
                mutableState.update { it.copy(working = null) }
            }
        }
    }

    private fun writeDraft(write: (File) -> Unit): File {
        val draft = store.newDraft()
        try {
            write(draft)
            return draft
        } catch (failure: Exception) {
            draft.delete()
            throw failure
        }
    }
}
