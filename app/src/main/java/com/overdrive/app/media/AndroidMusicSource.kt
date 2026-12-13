package com.overdrive.app.media

import android.app.NotificationManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.media.MediaMetadata
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.Build
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn

sealed interface MusicStatus {
    data object AccessRequired : MusicStatus
    data object Unavailable : MusicStatus
    data class Playing(val title: String, val artist: String?) : MusicStatus
}

class AndroidMusicSource(context: Context) {
    private val appContext = context.applicationContext
    private val listener = ComponentName(appContext, MediaAccessService::class.java)
    private val mediaSessions = appContext.getSystemService(MediaSessionManager::class.java)
    private val notifications = appContext.getSystemService(NotificationManager::class.java)

    // A cold stream so collection and device reads end when the session or feature stops.
    fun observe(): Flow<MusicStatus> = flow {
        while (true) {
            emit(readNowPlaying())
            delay(2_000)
        }
    }.distinctUntilChanged().flowOn(Dispatchers.IO)

    fun accessSettingsIntent(): Intent = Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)

    private fun readNowPlaying(): MusicStatus {
        val manager = mediaSessions ?: return MusicStatus.Unavailable
        if (!hasAccess()) return MusicStatus.AccessRequired

        return try {
            // Android sorts the sessions by priority. Skip paused and incomplete sessions.
            manager.getActiveSessions(listener).asSequence()
                .filter { it.playbackState?.state == PlaybackState.STATE_PLAYING }
                .mapNotNull { it.metadata?.toTrack() }
                .firstOrNull() ?: MusicStatus.Unavailable
        } catch (_: SecurityException) {
            // Access may change between the permission check and the system query.
            if (hasAccess()) MusicStatus.Unavailable else MusicStatus.AccessRequired
        }
    }

    internal fun hasAccess(): Boolean = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
        notifications?.isNotificationListenerAccessGranted(listener) == true
    } else {
        appContext.packageName in NotificationManagerCompat.getEnabledListenerPackages(appContext)
    }
}

private fun MediaMetadata.toTrack(): MusicStatus.Playing? {
    val title = trackText(MediaMetadata.METADATA_KEY_TITLE)
        ?: trackText(MediaMetadata.METADATA_KEY_DISPLAY_TITLE)
        ?: return null
    val artist = trackText(MediaMetadata.METADATA_KEY_ARTIST)
        ?: trackText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)
    return MusicStatus.Playing(title, artist)
}

private fun MediaMetadata.trackText(key: String): String? =
    getString(key)?.trim()?.takeIf { it.isNotEmpty() }
