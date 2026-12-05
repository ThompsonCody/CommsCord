package com.overdrive.app.discord

import android.app.Activity

internal object DiscordPlatform {
    fun attach(@Suppress("UNUSED_PARAMETER") activity: Activity) = Unit
    fun client(): DiscordPresenceClient? = null
}
