package com.overdrive.app.drive

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.overdrive.app.CommsCordApplication
import com.overdrive.app.MainActivity
import com.overdrive.app.R
import com.overdrive.app.discord.DiscordPresenceStatus
import com.overdrive.app.model.DriveMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.launch

class DriveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val drive get() = (application as CommsCordApplication).drive
    private var active = false
    private var startedAt = 0L

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == END_DRIVE) {
            if (active) drive.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        } else if (drive.state.value.mode == null) {
            try {
                startedAt = System.currentTimeMillis()
                getSystemService(NotificationManager::class.java).createNotificationChannel(
                    NotificationChannel(CHANNEL_ID, getString(R.string.drive_channel), NotificationManager.IMPORTANCE_LOW),
                )
                ServiceCompat.startForeground(
                    this, NOTIFICATION_ID, driveNotification(drive.discordStatus.value.status),
                    if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION else 0,
                )
                drive.start(DriveMode.Live)
                if (!active) {
                    active = true
                    scope.launch { drive.observeActiveDrive() }
                    scope.launch {
                        // Android advances the chronometer. Only delivery transitions need a new notification.
                        combine(drive.discordStatus, drive.state) { delivery, state ->
                            delivery.forDrive(state).status
                        }.distinctUntilChanged().collect { status ->
                            if (drive.state.value.mode == DriveMode.Live &&
                                (Build.VERSION.SDK_INT < 33 ||
                                    checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED)
                            ) {
                                getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, driveNotification(status))
                            }
                        }
                    }
                }
            } catch (_: SecurityException) {
                Toast.makeText(this, R.string.drive_start_failed, Toast.LENGTH_LONG).show()
                stopSelf(startId)
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        if (active && drive.state.value.mode == DriveMode.Live) drive.stop()
        scope.cancel()
        super.onDestroy()
    }

    private fun driveNotification(status: DiscordPresenceStatus): android.app.Notification {
        val message = when (status) {
            DiscordPresenceStatus.Unavailable -> R.string.discord_preview_only
            DiscordPresenceStatus.Failed -> R.string.notification_failed
            DiscordPresenceStatus.Accepted -> R.string.notification_accepted
            DiscordPresenceStatus.ClearRequested -> R.string.clear_requested
            DiscordPresenceStatus.Sending -> R.string.discord_sending
            else -> R.string.discord_waiting
        }
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).setAction(OPEN_DRIVE).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val end = PendingIntent.getService(
            this, 0, Intent(this, DriveService::class.java).setAction(END_DRIVE), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_drive_notification)
            .setContentTitle(getString(R.string.drive_notification_title))
            .setContentText(getString(message))
            .setWhen(startedAt)
            .setUsesChronometer(true)
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(0, getString(R.string.open_drive), open)
            .addAction(0, getString(R.string.end_session), end)
            .build()
    }

    internal companion object {
        const val OPEN_DRIVE = "com.overdrive.app.OPEN_DRIVE"
        const val END_DRIVE = "com.overdrive.app.END_DRIVE"
        private const val CHANNEL_ID = "active-drive"
        private const val NOTIFICATION_ID = 1
    }
}
