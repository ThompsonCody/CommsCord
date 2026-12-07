package com.overdrive.app.artwork

import com.overdrive.app.R
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.CachedScene
import com.overdrive.app.model.SceneKey
import com.overdrive.app.model.SceneRegions
import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.Properties

/** One selected regional JPEG. The manifest switches only after the replacement is fully written. */
internal class RegionalSceneCache(private val directory: File, private val origin: String?) {
    private val manifest = File(directory, "current.properties")

    fun restore(): CachedScene? {
        val scene = runCatching {
            val data = Properties().apply { manifest.inputStream().use { load(it) } }
            require(origin != null && data.getProperty("origin") == origin)
            require(data.getProperty("version") == CACHE_VERSION)
            val file = File(directory, data.getProperty("file"))
            require(file.parentFile == directory && file.isFile && file.length() in 1..ARTWORK_BYTE_LIMIT.toLong())
            val key = SceneKey(data.getProperty("region"))
            require(SceneRegions.isKnownKey(key.region))
            val url = data.getProperty("url")
            require(ArtworkImageRef.isHostedUrl(url))
            CachedScene(key, ArtworkImageRef(url, R.string.artwork_road_scene, localPath = file.path))
        }.getOrNull()
        prune(scene)
        return scene
    }

    fun replace(key: SceneKey, download: SceneDownload): CachedScene {
        require(SceneRegions.isKnownKey(key.region) && ArtworkImageRef.isHostedUrl(download.url))
        require(download.jpeg.size in 1..ARTWORK_BYTE_LIMIT)
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create regional scene cache")
        val file = File.createTempFile("scene-", ".jpg", directory)
        val next = File(directory, "next.properties")
        try {
            file.writeBytes(download.jpeg)
            val data = Properties().apply {
                setProperty("origin", requireNotNull(origin))
                setProperty("file", file.name)
                setProperty("url", download.url)
                setProperty("region", key.region)
                setProperty("version", CACHE_VERSION)
            }
            next.outputStream().use { data.store(it, null) }
            Files.move(next.toPath(), manifest.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
        } catch (failure: Exception) {
            next.delete()
            file.delete()
            throw failure
        }
        val scene = CachedScene(key, ArtworkImageRef(download.url, R.string.artwork_road_scene, localPath = file.path))
        prune(scene)
        return scene
    }

    private fun prune(scene: CachedScene?) {
        directory.listFiles()?.filter { it.path != scene?.image?.localPath && (it != manifest || scene == null) }
            ?.forEach { it.delete() }
    }

    private companion object {
        const val CACHE_VERSION = "1"
    }
}
