package com.overdrive.app.maps

import android.content.Context
import com.overdrive.app.location.ROAD_PACK_VERSION
import com.overdrive.app.location.RoadIndex
import com.overdrive.app.location.RoadPoint
import com.overdrive.app.location.readRoadPack
import java.io.File
import java.io.FilterOutputStream
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption.ATOMIC_MOVE
import java.nio.file.StandardCopyOption.REPLACE_EXISTING
import java.security.MessageDigest
import java.util.zip.GZIPInputStream
import java.util.zip.GZIPOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

data class MapPlace(
    val id: String,
    val name: String,
    val detail: String,
    val latitude: Double,
    val longitude: Double,
)

data class OfflineMap(
    val id: String,
    val name: String,
    val detail: String,
    val bytes: Long,
    val spanKm: Int = 20,
)

enum class MapDownloadError {
    Network, ProviderUnavailable, AreaTooDense, NoRoadData, Storage, TooManyMaps, InvalidArea,
}

data class MapLibraryState(
    val maps: List<OfflineMap> = emptyList(),
    val downloading: MapPlace? = null,
    val error: MapDownloadError? = null,
    val loading: Boolean = true,
)

internal class AndroidRoadMaps(context: Context) {
    private val directory = File(context.applicationContext.noBackupFilesDir, "road-maps")
    private val operations = Mutex()
    private val indexLock = Mutex()
    private val indexCache = LinkedHashMap<String, CachedIndex>(8, 0.75f, true)
    private val mutableState = MutableStateFlow(MapLibraryState())
    val state = mutableState.asStateFlow()
    @Volatile private var installations = emptyList<InstalledMap>()

    init {
        CoroutineScope(Dispatchers.IO).launch {
            publishLibrary(readLibrary())
        }
    }

    fun clearError() {
        mutableState.update { it.copy(error = null) }
    }

    suspend fun download(place: MapPlace) {
        state.first { !it.loading }
        if (!operations.tryLock()) return
        try {
            val snapshot = state.value
            val saved = snapshot.maps.any { it.id == place.id }
            when {
                !validPlace(place) -> setError(MapDownloadError.InvalidArea)
                !saved && snapshot.maps.size >= MAX_MAPS -> setError(MapDownloadError.TooManyMaps)
                else -> {
                    mutableState.update { it.copy(downloading = place, error = null) }
                    val pack = downloadRoadPack(place)
                    withContext(Dispatchers.IO) {
                        ensureActive()
                        writePack(place, pack) { ensureActive() }
                        val maps = readLibrary()
                        if (maps.none { it.summary.id == place.id }) throw IOException("Could not read the installed map")
                        withContext(NonCancellable) {
                            indexLock.withLock {
                                indexCache.remove(place.id)
                                publishLibrary(maps)
                            }
                        }
                    }
                }
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: MapDownloadFailure) {
            setError(error.reason)
        } catch (_: IOException) {
            setError(MapDownloadError.Storage)
        } finally {
            mutableState.update { it.copy(downloading = null) }
            operations.unlock()
        }
    }

    suspend fun remove(id: String) {
        state.first { !it.loading }
        operations.withLock {
            val removed = withContext(Dispatchers.IO) {
                val file = mapFile(id)
                if (file.exists() && !file.delete()) return@withContext false
                publishLibrary(readLibrary())
                clearError()
                true
            }
            if (!removed) {
                setError(MapDownloadError.Storage)
            } else {
                indexLock.withLock { indexCache.remove(id) }
            }
        }
    }

    /** Builds indexes only once per installed file. No network access is involved in GPS matching. */
    suspend fun roadIndexes(point: RoadPoint): List<RoadIndex> {
        state.first { !it.loading }
        val maps = installations.filter { it.covers(point) }
        if (maps.isEmpty()) return emptyList()
        return withContext(Dispatchers.IO) {
            indexLock.withLock {
                val indexes = maps.mapNotNull { entry ->
                    ensureActive()
                    val map = entry.summary
                    val file = mapFile(map.id)
                    val lastModified = file.lastModified()
                    indexCache[map.id]?.takeIf { it.lastModified == lastModified }?.index
                        ?: loadIndex(file)?.also { indexCache[map.id] = CachedIndex(lastModified, it) }
                }
                val nearIds = maps.mapTo(mutableSetOf()) { it.summary.id }
                while (indexCache.size > MAX_CACHED_INDEXES) {
                    val leastRecent = indexCache.keys.firstOrNull { it !in nearIds } ?: break
                    indexCache.remove(leastRecent)
                }
                indexes
            }
        }
    }

    private fun loadIndex(file: File): RoadIndex? = try {
        file.inputStream().use(::readRoadPack)
    } catch (_: IOException) {
        null
    } catch (_: IllegalArgumentException) {
        null
    }

    private fun setError(error: MapDownloadError) {
        mutableState.update { it.copy(error = error) }
    }

    private fun publishLibrary(maps: List<InstalledMap>) {
        installations = maps
        mutableState.update { it.copy(maps = maps.map(InstalledMap::summary), loading = false) }
    }

    private fun readLibrary(): List<InstalledMap> = directory.listFiles()
        .orEmpty()
        .filter { it.isFile && it.extension == "roadpack" }
        .mapNotNull(::readMetadata)
        .sortedBy { it.summary.name.lowercase() }

    private fun readMetadata(file: File): InstalledMap? = try {
        file.inputStream().use { input ->
            GZIPInputStream(input).bufferedReader().use read@{ reader ->
                val line = reader.readLine() ?: return@read null
                if (!line.startsWith(METADATA_PREFIX)) return@read null
                val metadata = JSONObject(line.removePrefix(METADATA_PREFIX))
                InstalledMap(
                    summary = OfflineMap(
                        id = metadata.getString("id"),
                        name = metadata.getString("name"),
                        detail = metadata.getString("detail"),
                        bytes = file.length(),
                        spanKm = metadata.getInt("spanKm"),
                    ),
                    bounds = DownloadBounds(
                        south = metadata.getDouble("south"),
                        west = metadata.getDouble("west"),
                        north = metadata.getDouble("north"),
                        east = metadata.getDouble("east"),
                    ),
                )
            }
        }
    } catch (_: IOException) {
        null
    } catch (_: JSONException) {
        null
    }

    private fun writePack(place: MapPlace, pack: DownloadedRoadPack, checkActive: () -> Unit) {
        if (!directory.isDirectory && !directory.mkdirs()) throw IOException("Cannot create the map library")
        val metadata = JSONObject()
            .put("id", place.id)
            .put("name", place.name)
            .put("detail", place.detail)
            .put("spanKm", pack.spanKm)
            .put("south", pack.bounds.south)
            .put("west", pack.bounds.west)
            .put("north", pack.bounds.north)
            .put("east", pack.bounds.east)
        val pending = File.createTempFile("road-write-", ".partial", directory)
        try {
            pending.outputStream().use { output ->
                val nonClosing = object : FilterOutputStream(output) {
                    override fun write(bytes: ByteArray, offset: Int, length: Int) = out.write(bytes, offset, length)
                    override fun close() = flush()
                }
                GZIPOutputStream(nonClosing).bufferedWriter().use { writer ->
                    writer.appendLine("$METADATA_PREFIX$metadata")
                    writer.appendLine("# OpenStreetMap contributors | ODbL 1.0 | https://www.openstreetmap.org/copyright")
                    writer.appendLine("# OpenStreetMap snapshot ${pack.snapshot.orEmpty()}")
                    writer.appendLine("$ROAD_PACK_VERSION\t${pack.bounds.header}")
                    writer.append(pack.rows)
                }
                output.fd.sync()
            }
            checkActive()
            Files.move(pending.toPath(), mapFile(place.id).toPath(), ATOMIC_MOVE, REPLACE_EXISTING)
        } finally {
            pending.delete()
        }
    }

    private fun mapFile(id: String): File = File(
        directory,
        MessageDigest.getInstance("SHA-256").digest(id.encodeToByteArray())
            .joinToString("") { byte -> "%02x".format(byte) } + ".roadpack",
    )

    private fun validPlace(place: MapPlace): Boolean = place.id.length in 1..120 &&
        place.name.isNotBlank() && place.name.length <= 200 && place.detail.length <= 400 &&
        place.latitude in -89.8..89.8 && place.longitude in -180.0..180.0

    private data class CachedIndex(val lastModified: Long, val index: RoadIndex)
    private data class InstalledMap(val summary: OfflineMap, val bounds: DownloadBounds) {
        fun covers(point: RoadPoint): Boolean =
            point.latitude in bounds.south..bounds.north && point.longitude in bounds.west..bounds.east
    }

    private companion object {
        const val METADATA_PREFIX = "# commscord-map "
        const val MAX_MAPS = 6
        const val MAX_CACHED_INDEXES = 2
    }
}
