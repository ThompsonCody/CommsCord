package com.overdrive.app.maps

import android.util.JsonReader
import android.util.JsonToken
import android.util.Log
import com.overdrive.app.location.ROAD_PACK_VERSION
import com.overdrive.app.location.RoadIndex
import com.overdrive.app.location.readRoadPack
import java.io.FilterInputStream
import java.io.IOException
import java.io.InputStream
import java.net.ConnectException
import java.net.HttpURLConnection
import java.net.SocketTimeoutException
import java.net.URL
import java.net.URLEncoder
import java.net.UnknownHostException
import javax.net.ssl.SSLException
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.roundToLong
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext

internal data class DownloadedRoadPack(
    val bounds: DownloadBounds,
    val spanKm: Int,
    val rows: StringBuilder,
    val snapshot: String?,
)

internal class MapDownloadFailure(
    val reason: MapDownloadError,
    val retrySmaller: Boolean = false,
) : IOException()

/** The network receives the bounding box of the place explicitly selected for download. */
internal suspend fun downloadRoadPack(place: MapPlace): DownloadedRoadPack = withContext(Dispatchers.IO) {
    val activeContext = currentCoroutineContext()
    fun checkActive() = activeContext.ensureActive()

    // A smaller area can fit a dense road network or avoid a gateway query timeout.
    var endpoints = OVERPASS_ENDPOINTS
    for (spanKm in listOf(DEFAULT_SPAN_KM, DENSE_CITY_SPAN_KM)) {
        val bounds = DownloadBounds.centeredAt(place.latitude, place.longitude, spanKm)
        var reason = MapDownloadError.Network
        val smallerAreaEndpoints = mutableListOf<String>()
        for (endpoint in endpoints) {
            checkActive()
            try {
                return@withContext fetchPack(endpoint, bounds, spanKm, ::checkActive)
            } catch (error: MapDownloadFailure) {
                if (error.reason == MapDownloadError.AreaTooDense) {
                    smallerAreaEndpoints += endpoint
                    smallerAreaEndpoints += endpoints.filter { it != endpoint }
                    reason = error.reason
                    break
                }
                if (error.reason == MapDownloadError.NoRoadData) throw error
                if (error.retrySmaller) smallerAreaEndpoints += endpoint
                if (error.reason == MapDownloadError.ProviderUnavailable) reason = error.reason
            }
        }
        if (spanKm == DENSE_CITY_SPAN_KM || smallerAreaEndpoints.isEmpty()) throw MapDownloadFailure(reason)
        endpoints = smallerAreaEndpoints.distinct()
    }
    throw MapDownloadFailure(MapDownloadError.AreaTooDense)
}

/** Fetch a small, rounded area once, then match fixes locally until the drive leaves it. */
internal suspend fun fetchLiveRoadIndex(bounds: DownloadBounds): RoadIndex = withContext(Dispatchers.IO) {
    val pack = try {
        fetchPack(OVERPASS_ENDPOINTS.first(), bounds, LIVE_SPAN_KM, { ensureActive() }, live = true)
    } catch (error: MapDownloadFailure) {
        if (error.reason == MapDownloadError.NoRoadData) throw error
        fetchPack(OVERPASS_ENDPOINTS.last(), bounds, LIVE_SPAN_KM, { ensureActive() }, live = true)
    }
    readRoadPack("$ROAD_PACK_VERSION\t${pack.bounds.header}\n${pack.rows}".reader())
}
private suspend fun fetchPack(
    endpoint: String,
    bounds: DownloadBounds,
    spanKm: Int,
    checkActive: () -> Unit,
    live: Boolean = false,
): DownloadedRoadPack = suspendCancellableCoroutine { continuation ->
    val timeout = if (live) 12 else 25
    val query = "[out:json][timeout:$timeout];way[highway~\"$DRIVABLE_ROADS\"](${bounds.query});out geom;"
    val encodedQuery = URLEncoder.encode(query, Charsets.UTF_8.name()).replace("+", "%20")
    val connection = URL("$endpoint?data=$encodedQuery").openConnection() as HttpURLConnection
    connection.connectTimeout = if (live) 5_000 else 8_000
    connection.readTimeout = if (live) 18_000 else 30_000
    connection.instanceFollowRedirects = false
    connection.setRequestProperty("Accept", "application/json")
    connection.setRequestProperty("User-Agent", "CommsCord-Alpha/0.3 (https://github.com/ThompsonCody/CommsCord)")
    continuation.invokeOnCancellation {
        CoroutineScope(Dispatchers.IO).launch { connection.disconnect() }
    }
    if (continuation.isActive) {
        continuation.resumeWith(runCatching { readConnection(connection, bounds, spanKm, checkActive) })
    }
}

private fun readConnection(
    connection: HttpURLConnection,
    bounds: DownloadBounds,
    spanKm: Int,
    checkActive: () -> Unit,
): DownloadedRoadPack {
    val host = connection.url.host
    try {
        val status = connection.responseCode
        Log.d(LOG_TAG, "Overpass $host responded HTTP $status")
        if (status != HttpURLConnection.HTTP_OK) {
            // A rate limit is eligible for another provider, not an immediate retry to the same one.
            throw MapDownloadFailure(MapDownloadError.ProviderUnavailable, retrySmaller = status in GATEWAY_ERRORS)
        }
        return BoundedInputStream(connection.inputStream).bufferedReader().use { input ->
            JsonReader(input).use { reader -> readOverpass(reader, bounds, spanKm, checkActive) }
        }
    } catch (error: CancellationException) {
        throw error
    } catch (error: MapDownloadFailure) {
        Log.d(LOG_TAG, "Overpass $host rejected: ${error.reason}")
        throw error
    } catch (error: UnknownHostException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.Network)
    } catch (error: ConnectException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.Network)
    } catch (error: SSLException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.Network)
    } catch (error: SocketTimeoutException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.ProviderUnavailable, retrySmaller = true)
    } catch (error: IOException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.ProviderUnavailable)
    } catch (error: IllegalStateException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.ProviderUnavailable)
    } catch (error: NumberFormatException) {
        logFailure(host, error)
        throw MapDownloadFailure(MapDownloadError.ProviderUnavailable)
    } finally {
        connection.disconnect()
    }
}

private fun logFailure(host: String, error: Exception) {
    Log.d(LOG_TAG, "Overpass $host failed: ${error.javaClass.simpleName}")
}

private fun readOverpass(
    reader: JsonReader,
    bounds: DownloadBounds,
    spanKm: Int,
    checkActive: () -> Unit,
): DownloadedRoadPack {
    val rows = StringBuilder()
    var snapshot: String? = null
    var segments = 0
    var hasRoadData = false
    var readElements = false
    reader.beginObject()
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "elements" -> {
                reader.beginArray()
                while (reader.hasNext()) {
                    checkActive()
                    val way = readWay(reader)
                    val limits = limitsForTags(way.tags)
                    val roadName = nameForRoadTags(way.tags)
                    for (position in 1 until way.geometry.size) {
                        val start = way.geometry[position - 1] ?: continue
                        val end = way.geometry[position] ?: continue
                        val edge = bounds.clip(start, end) ?: continue
                        if (segments++ >= MAX_ROAD_SEGMENTS) throw MapDownloadFailure(MapDownloadError.AreaTooDense)
                        rows.append(edge.first.latitude).append('\t').append(edge.first.longitude).append('\t')
                            .append(edge.second.latitude).append('\t').append(edge.second.longitude).append('\t')
                            .append(limits.forward).append('\t').append(limits.backward).append('\t')
                            .append(roadName.orEmpty()).append('\n')
                        hasRoadData = hasRoadData || limits.forward > 0 || limits.backward > 0 || roadName != null
                    }
                }
                reader.endArray()
                readElements = true
            }
            "osm3s" -> {
                reader.beginObject()
                while (reader.hasNext()) {
                    if (reader.nextName() == "timestamp_osm_base" && reader.peek() == JsonToken.STRING) {
                        snapshot = reader.nextString().takeIf { it.matches(SNAPSHOT_FORMAT) }
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endObject()
            }
            "remark" -> {
                val remark = if (reader.peek() == JsonToken.STRING) reader.nextString() else ""
                val retrySmaller = remark.contains("timed out", ignoreCase = true) ||
                    remark.contains("out of memory", ignoreCase = true)
                throw MapDownloadFailure(MapDownloadError.ProviderUnavailable, retrySmaller)
            }
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    if (!readElements || reader.peek() != JsonToken.END_DOCUMENT) {
        throw MapDownloadFailure(MapDownloadError.ProviderUnavailable)
    }
    if (!hasRoadData) throw MapDownloadFailure(MapDownloadError.NoRoadData)
    return DownloadedRoadPack(bounds, spanKm, rows, snapshot)
}

private fun readWay(reader: JsonReader): DownloadWay {
    val tags = mutableMapOf<String, String>()
    val points = mutableListOf<DownloadPoint?>()
    reader.beginObject()
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "tags" -> {
                reader.beginObject()
                while (reader.hasNext()) {
                    val key = reader.nextName()
                    if (key in ROAD_TAGS || key.startsWith("oneway") || key.startsWith("maxspeed")) {
                        tags[key] = reader.nextString()
                    } else {
                        reader.skipValue()
                    }
                }
                reader.endObject()
            }
            "geometry" -> {
                reader.beginArray()
                while (reader.hasNext()) {
                    if (points.size >= MAX_ROAD_SEGMENTS) throw MapDownloadFailure(MapDownloadError.AreaTooDense)
                    points += readPoint(reader)
                }
                reader.endArray()
            }
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    return DownloadWay(tags, points)
}

private fun readPoint(reader: JsonReader): DownloadPoint? {
    if (reader.peek() == JsonToken.NULL) {
        reader.nextNull()
        return null
    }
    var latitude = Double.NaN
    var longitude = Double.NaN
    reader.beginObject()
    while (reader.hasNext()) {
        when (reader.nextName()) {
            "lat" -> latitude = reader.nextDouble()
            "lon" -> longitude = reader.nextDouble()
            else -> reader.skipValue()
        }
    }
    reader.endObject()
    return if (latitude in -90.0..90.0 && longitude in -180.0..180.0) DownloadPoint(latitude, longitude) else null
}

internal data class DownloadPoint(val latitude: Double, val longitude: Double)

internal data class DownloadBounds(val south: Double, val west: Double, val north: Double, val east: Double) {
    val query: String get() = "$south,$west,$north,$east"
    val header: String get() = "$south\t$west\t$north\t$east"

    // Keep neighboring road segments inside the pack bounds, including segments crossing the boundary.
    fun clip(start: DownloadPoint, end: DownloadPoint): Pair<DownloadPoint, DownloadPoint>? {
        val horizontal = end.longitude - start.longitude
        val vertical = end.latitude - start.latitude
        if (kotlin.math.abs(horizontal) > 180 || (horizontal == 0.0 && vertical == 0.0)) return null
        var first = 0.0
        var last = 1.0
        fun fits(direction: Double, distance: Double): Boolean {
            if (direction == 0.0) return distance >= 0.0
            val intersection = distance / direction
            if (direction < 0.0) first = maxOf(first, intersection) else last = minOf(last, intersection)
            return first < last
        }
        if (!fits(-horizontal, start.longitude - west) || !fits(horizontal, east - start.longitude) ||
            !fits(-vertical, start.latitude - south) || !fits(vertical, north - start.latitude)
        ) return null
        return DownloadPoint(start.latitude + first * vertical, start.longitude + first * horizontal) to
            DownloadPoint(start.latitude + last * vertical, start.longitude + last * horizontal)
    }

    companion object {
        fun centeredAt(latitude: Double, longitude: Double, spanKm: Int): DownloadBounds {
            val latRadius = spanKm / 2.0 / 111.195
            val lonRadius = latRadius / cos(Math.toRadians(latitude)).coerceAtLeast(0.03)
            val mapLatitude = latitude.coerceIn(-89.9 + latRadius, 89.9 - latRadius)
            val mapLongitude = longitude.coerceIn(-180 + lonRadius, 180 - lonRadius)

            fun Double.roundForQuery() = (this * 100_000).roundToLong() / 100_000.0
            return DownloadBounds(
                (mapLatitude - latRadius).roundForQuery(),
                (mapLongitude - lonRadius).roundForQuery(),
                (mapLatitude + latRadius).roundForQuery(),
                (mapLongitude + lonRadius).roundForQuery(),
            )
        }
    }
}

internal data class DirectionalLimits(val forward: Int, val backward: Int)

internal fun nameForRoadTags(tags: Map<String, String>): String? {
    fun clean(value: String?): String? = value?.replace(ROAD_NAME_WHITESPACE, " ")?.trim()
        ?.takeIf { it.length in 1..160 }

    return clean(tags["name"]) ?: clean(tags["ref"]?.substringBefore(';'))
}

internal fun limitsForTags(tags: Map<String, String>): DirectionalLimits {
    val oneway = tags["oneway"]
    val forwardOnly = oneway in listOf("yes", "true", "1") ||
        (oneway == null && (tags["junction"] == "roundabout" || tags["highway"] == "motorway"))
    val backwardOnly = oneway == "-1" || oneway == "reverse"
    val variable = oneway == "reversible" || oneway == "alternating" || "oneway:conditional" in tags ||
        tags.keys.any { it.startsWith("maxspeed:") && VARIABLE_LIMIT_TAG.containsMatchIn(it) }
    val forward = if (variable) 0 else speedInKmh(tags["maxspeed:forward"] ?: tags["maxspeed"])
    val backward = if (variable) 0 else speedInKmh(tags["maxspeed:backward"] ?: tags["maxspeed"])
    return DirectionalLimits(if (backwardOnly) -1 else forward, if (forwardOnly) -1 else backward)
}

private fun speedInKmh(value: String?): Int {
    val parsed = NUMERIC_SPEED.matchEntire(value?.trim().orEmpty()) ?: return 0
    val speed = parsed.groupValues[1].toInt()
    val kmh = if (parsed.groupValues[2].equals("mph", true)) (speed * 1.609344).roundToInt() else speed
    return kmh.takeIf { it in 1..200 } ?: 0
}

private data class DownloadWay(val tags: Map<String, String>, val geometry: List<DownloadPoint?>)

private class BoundedInputStream(input: InputStream) : FilterInputStream(input) {
    private var received = 0L

    override fun read(): Int = super.read().also { if (it >= 0) count(1) }

    override fun read(bytes: ByteArray, offset: Int, length: Int): Int =
        super.read(bytes, offset, length).also { if (it > 0) count(it) }

    private fun count(bytes: Int) {
        received += bytes
        if (received > MAX_RESPONSE_BYTES) throw MapDownloadFailure(MapDownloadError.AreaTooDense)
    }
}

private const val DEFAULT_SPAN_KM = 20
internal const val LIVE_SPAN_KM = 4
private const val LOG_TAG = "CommsCordMaps"
private const val DENSE_CITY_SPAN_KM = 8
private const val MAX_RESPONSE_BYTES = 18L * 1024 * 1024
private const val MAX_ROAD_SEGMENTS = 60_000
private const val DRIVABLE_ROADS = "^(motorway|trunk|primary|secondary|tertiary|unclassified|residential|service|living_street|track|road|busway|motorway_link|trunk_link|primary_link|secondary_link|tertiary_link)$"
private val ROAD_TAGS = setOf("highway", "junction", "name", "ref")
private val ROAD_NAME_WHITESPACE = Regex("[\\p{Z}\\p{Cc}]+")
private val NUMERIC_SPEED = Regex("(\\d{1,3})(?:\\s*(km/h|kph|mph))?", RegexOption.IGNORE_CASE)
private val VARIABLE_LIMIT_TAG = Regex("(^|:)(conditional|variable|lanes|seasonal)(:|$)")
private val SNAPSHOT_FORMAT = Regex("[0-9T:Z.+-]{10,35}")
private val GATEWAY_ERRORS = setOf(502, 503, 504)
private val OVERPASS_ENDPOINTS = listOf(
    "https://maps.vk.com/osm/tools/overpass/api/interpreter",
    "https://overpass-api.de/api/interpreter",
    "https://overpass.private.coffee/api/interpreter",
)
