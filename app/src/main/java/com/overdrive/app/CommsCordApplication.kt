package com.overdrive.app

import android.app.Application
import com.overdrive.app.artwork.ArtworkStore
import com.overdrive.app.artwork.ArtworkStudio
import com.overdrive.app.discord.DiscordPlatform
import com.overdrive.app.discord.DiscordPresence
import com.overdrive.app.drive.DriveSession
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.maps.AndroidRoadMaps
import com.overdrive.app.media.AndroidMusicSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class CommsCordApplication : Application() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    internal val roadMaps by lazy { AndroidRoadMaps(this) }
    internal val music by lazy { AndroidMusicSource(this) }
    private val artworkStore by lazy { ArtworkStore(this) }
    internal val artwork by lazy { ArtworkStudio(artworkStore, contentResolver, scope, drive::chooseHostedArtwork) }
    internal val drive by lazy {
        DriveSession(
            AndroidSpeedSource(this, roadMaps),
            music,
            DiscordPresence(resources, DiscordPlatform.client()),
            artworkStore,
            scope,
        )
    }
}
