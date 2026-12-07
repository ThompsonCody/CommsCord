package com.overdrive.app.artwork

import android.graphics.BitmapFactory
import com.overdrive.app.model.ArtworkImageRef
import com.overdrive.app.model.SceneKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.asExecutor
import kotlinx.coroutines.suspendCancellableCoroutine
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URI

internal const val ARTWORK_PROMPT_LIMIT = 300
internal const val ARTWORK_BYTE_LIMIT = 3 * 1024 * 1024

internal enum class ArtworkIssue { Input, Safety, Busy, DailyLimit, Unavailable, Photo }

internal class ArtworkRequestException(val issue: ArtworkIssue) : IOException()
internal data class SceneDownload(val url: String, val jpeg: ByteArray)

internal class ArtworkClient(private val server: ArtworkServer, private val installationId: String? = null) {
    suspend fun regionalScene(key: SceneKey): SceneDownload = suspendCancellableCoroutine { continuation ->
        val connection = open("/v1/regional-scene")
        val io = Dispatchers.IO.asExecutor()
        continuation.invokeOnCancellation { io.execute { connection.disconnect() } }
        io.execute {
            if (!continuation.isActive) return@execute
            continuation.resumeWith(runCatching {
                val body = JSONObject().put("region", key.region).toString().encodeToByteArray()
                var url = ""
                val jpeg = post(connection, "application/json", ARTWORK_BYTE_LIMIT, "image/jpeg", onResponse = {
                    url = it.getHeaderField("Content-Location").orEmpty()
                    if (!ArtworkImageRef.isHostedUrl(url)) throw ArtworkRequestException(ArtworkIssue.Unavailable)
                }) {
                    it.setFixedLengthStreamingMode(body.size)
                    it.outputStream.use { output -> output.write(body) }
                }
                SceneDownload(url, jpeg.requireJpeg())
            })
        }
    }

    fun generateRoad(prompt: String): ByteArray =
        post(openForInstallation("/v1/road"), "application/json", ARTWORK_BYTE_LIMIT, "image/jpeg") { connection ->
            val body = JSONObject().put("prompt", prompt).toString().encodeToByteArray()
            connection.setFixedLengthStreamingMode(body.size)
            connection.outputStream.use { it.write(body) }
        }.requireJpeg()

    fun styleCar(photo: File, style: CarStyle): ByteArray =
        postImage("/v1/car?style=${style.id}", photo, ARTWORK_BYTE_LIMIT, "image/jpeg").requireJpeg()

    fun publish(image: File): String {
        val body = postImage("/v1/artwork", image, 2_048, "application/json")
        val url = JSONObject(body.decodeToString()).getString("url")
        if (!ArtworkImageRef.isHostedUrl(url)) throw ArtworkRequestException(ArtworkIssue.Unavailable)
        return url
    }

    private fun postImage(path: String, image: File, limit: Int, responseType: String): ByteArray =
        post(openForInstallation(path), "image/jpeg", limit, responseType) { connection ->
            if (image.length() !in 1..ARTWORK_BYTE_LIMIT.toLong()) throw ArtworkRequestException(ArtworkIssue.Input)
            connection.setFixedLengthStreamingMode(image.length())
            connection.outputStream.use { output -> image.inputStream().use { it.copyTo(output) } }
        }

    private fun open(path: String) = URI(server.origin + path).toURL().openConnection() as HttpURLConnection

    private fun openForInstallation(path: String) = open(path).apply {
        setRequestProperty("X-CommsCord-Installation", requireNotNull(installationId))
    }

    private fun post(
        connection: HttpURLConnection,
        contentType: String,
        limit: Int,
        responseType: String,
        onResponse: (HttpURLConnection) -> Unit = {},
        writeBody: (HttpURLConnection) -> Unit,
    ): ByteArray {
        try {
            connection.useCaches = false
            connection.requestMethod = "POST"
            connection.instanceFollowRedirects = false
            connection.connectTimeout = 12_000
            connection.readTimeout = 180_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", contentType)
            connection.setRequestProperty("Accept", responseType)
            writeBody(connection)

            when (connection.responseCode) {
                200, 201 -> Unit
                400, 413, 415 -> throw ArtworkRequestException(ArtworkIssue.Input)
                422 -> throw ArtworkRequestException(ArtworkIssue.Safety)
                429 -> throw ArtworkRequestException(
                    if (connection.getHeaderField("X-Artwork-Limit") == "daily") ArtworkIssue.DailyLimit else ArtworkIssue.Busy,
                )
                else -> throw ArtworkRequestException(ArtworkIssue.Unavailable)
            }
            if (!connection.contentType.orEmpty().substringBefore(';').equals(responseType, ignoreCase = true) ||
                connection.contentLengthLong > limit
            ) throw ArtworkRequestException(ArtworkIssue.Unavailable)
            onResponse(connection)
            return connection.inputStream.use { it.readLimited(limit) }
        } finally {
            connection.disconnect()
        }
    }

    private fun ByteArray.requireJpeg(): ByteArray {
        if (size < 3 || this[0] != 0xff.toByte() || this[1] != 0xd8.toByte()) {
            throw ArtworkRequestException(ArtworkIssue.Unavailable)
        }
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(this, 0, size, options)
        if (options.outWidth !in 1..1_024 || options.outHeight != options.outWidth) {
            throw ArtworkRequestException(ArtworkIssue.Unavailable)
        }
        return this
    }

    private fun InputStream.readLimited(limit: Int): ByteArray {
        val result = ByteArrayOutputStream()
        val buffer = ByteArray(8_192)
        var count = read(buffer)
        while (count != -1) {
            if (result.size() + count > limit) throw ArtworkRequestException(ArtworkIssue.Unavailable)
            result.write(buffer, 0, count)
            count = read(buffer)
        }
        return result.toByteArray()
    }
}
