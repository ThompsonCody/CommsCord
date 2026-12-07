package com.overdrive.app.model

import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import com.overdrive.app.R
import java.net.URI

enum class PresenceArtwork(
    internal val preferenceId: String,
    @get:StringRes internal val label: Int,
) {
    CommsCord("commscord", R.string.artwork_commscord_icon),
    RoadScene("road_scene", R.string.artwork_road_scene),
    MyCar("my_car", R.string.artwork_my_car);

    internal companion object {
        fun fromPreference(value: String?): PresenceArtwork =
            entries.firstOrNull { it.preferenceId == value } ?: CommsCord
    }
}

data class ArtworkImageRef(
    val discordImage: String,
    @get:StringRes val label: Int,
    @get:DrawableRes val drawable: Int = 0,
    val localPath: String? = null,
) {
    internal companion object {
        val AppIcon = ArtworkImageRef("commscord", R.string.artwork_commscord_icon, R.drawable.discord_commscord_artwork)

        fun isHostedUrl(value: String): Boolean {
            if (value.length > 300) return false
            val uri = runCatching { URI(value) }.getOrNull() ?: return false
            return uri.scheme == "https" && uri.host != null && uri.userInfo == null && uri.fragment == null &&
                uri.toASCIIString() == value
        }
    }
}
