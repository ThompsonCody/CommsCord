package com.overdrive.app.discord

import android.app.Activity
import android.util.Log
import com.discord.socialsdk.DiscordSocialSdkInit
import com.overdrive.app.BuildConfig

internal object DiscordPlatform {
    private var ready = false

    fun attach(activity: Activity) {
        try {
            DiscordSocialSdkInit.setEngineActivity(activity)
            NativeDiscordBridge.initialize(BuildConfig.DISCORD_APPLICATION_ID)
            ready = true
        } catch (error: LinkageError) {
            ready = false
            Log.e("CommsCordDiscord", "Discord SDK could not load", error)
        }
    }

    fun client(): DiscordPresenceClient? = LiveDiscordClient.takeIf { ready }
}

private object LiveDiscordClient : DiscordPresenceClient {
    override fun runCallbacks() = NativeDiscordBridge.runCallbacks()

    override fun update(activity: DiscordActivity) = NativeDiscordBridge.update(
        activity.name,
        activity.details,
        activity.track,
        activity.artwork.discordImage,
        requireNotNull(activity.startedAtEpochSeconds),
    )

    override fun takeUpdateResult(): DiscordUpdateResult = when (NativeDiscordBridge.takeUpdateResult()) {
        1 -> DiscordUpdateResult.Accepted
        2 -> DiscordUpdateResult.Failed
        else -> DiscordUpdateResult.Pending
    }

    override fun clear() = NativeDiscordBridge.clear()
}

internal object NativeDiscordBridge {
    init {
        System.loadLibrary("overdrive_discord")
    }

    @JvmStatic external fun initialize(applicationId: Long)
    @JvmStatic external fun runCallbacks()
    @JvmStatic external fun update(
        name: String,
        details: String,
        state: String?,
        artworkImage: String,
        startedAtEpochSeconds: Long,
    )
    @JvmStatic external fun takeUpdateResult(): Int
    @JvmStatic external fun clear()
}
