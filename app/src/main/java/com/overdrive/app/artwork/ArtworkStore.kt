package com.overdrive.app.artwork

import android.content.Context
import android.content.SharedPreferences
import androidx.core.content.edit
import com.overdrive.app.BuildConfig
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.DriveState
import com.overdrive.app.model.PresenceArtwork
import java.io.File
import java.io.IOException
import java.net.URI
import java.util.UUID

internal data class ArtworkServer(val origin: String) {
    companion object {
        fun parse(origin: String): ArtworkServer? {
            val uri = runCatching { URI(origin.trim().trimEnd('/')) }.getOrNull() ?: return null
            val localDebug = BuildConfig.DEBUG && uri.scheme == "http" && uri.host in setOf("10.0.2.2", "localhost")
            if ((uri.scheme != "https" && !localDebug) || uri.host == null || uri.userInfo != null ||
                uri.path.isNotEmpty() || uri.query != null || uri.fragment != null ||
                (uri.port != -1 && uri.port !in 1..65535)
            ) return null
            return ArtworkServer(uri.toASCIIString())
        }
    }
}

internal class ArtworkStore(context: Context) {
    private val preferences = context.getSharedPreferences("commscord", Context.MODE_PRIVATE)
    private val savedDirectory = File(context.filesDir, "artwork")
    private val cacheDirectory = File(context.cacheDir, "artwork")

    val server = ArtworkServer.parse(BuildConfig.ARTWORK_ORIGIN)
    val regionalCache = RegionalSceneCache(File(context.filesDir, "regional-scene"), server?.origin)

    fun restore(): DriveState {
        val car = loadImage(PresenceArtwork.MyCar)
        val road = loadImage(PresenceArtwork.RoadScene)
        val selectedFiles = setOf(car?.localPath, road?.localPath)
        savedDirectory.listFiles()?.filter { it.path !in selectedFiles }?.forEach { it.delete() }
        val savedMode = PresenceArtwork.fromPreference(preferences.getString("presence_artwork", null))
        return DriveState(
            artwork = if (savedMode == PresenceArtwork.MyCar && car == null) PresenceArtwork.CommsCord else savedMode,
            generatedRoadArtwork = road,
            cachedScene = regionalCache.restore(),
            carArtwork = car,
            useRegionalRoad = road == null || preferences.getBoolean("presence_artwork_regional", false),
        )
    }

    fun saveSelection(selected: DriveState) {
        preferences.edit {
            putString("presence_artwork", selected.artwork.preferenceId)
            putBoolean("presence_artwork_regional", selected.useRegionalRoad)
            saveImage(PresenceArtwork.RoadScene, selected.generatedRoadArtwork)
            saveImage(PresenceArtwork.MyCar, selected.carArtwork)
        }
    }

    val installationId: String by lazy {
        val id = preferences.getString("artwork_installation_id", null) ?: UUID.randomUUID().toString()
        preferences.edit {
            remove("artwork_service_origin")
            remove("artwork_service_access_code")
            putString("artwork_installation_id", id)
        }
        id
    }

    fun newDraft(): File = newFile(cacheDirectory)

    fun clearOldDrafts() {
        cacheDirectory.listFiles()?.forEach { it.delete() }
    }

    fun copyForSelection(draft: File): File {
        val saved = newFile(savedDirectory)
        try {
            return draft.copyTo(saved, overwrite = true)
        } catch (failure: IOException) {
            saved.delete()
            throw failure
        }
    }

    private fun loadImage(mode: PresenceArtwork): ArtworkImageRef? {
        val url = preferences.getString("artwork_${mode.preferenceId}_url", null) ?: return null
        val name = preferences.getString("artwork_${mode.preferenceId}_file", null) ?: return null
        if (!ArtworkImageRef.isHostedUrl(url) || File(name).name != name) return null
        val file = File(savedDirectory, name).takeIf { it.isFile } ?: return null
        return ArtworkImageRef(url, mode.label, localPath = file.path)
    }

    private fun SharedPreferences.Editor.saveImage(mode: PresenceArtwork, image: ArtworkImageRef?) {
        putString("artwork_${mode.preferenceId}_url", image?.discordImage)
        putString("artwork_${mode.preferenceId}_file", image?.localPath?.let { File(it).name })
    }

    private fun newFile(directory: File): File {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Could not create artwork directory")
        return File.createTempFile("artwork-", ".jpg", directory)
    }
}
