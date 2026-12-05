package com.overdrive.app.drive

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.overdrive.app.CommsCordApplication
import com.overdrive.app.MainActivity
import com.overdrive.app.R
import com.overdrive.app.model.DriveMode
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch

class DriveService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val drive get() = (application as CommsCordApplication).drive
    private var active = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == END_DRIVE) {
            if (active) drive.stop()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf(startId)
        } else if (drive.state.value.mode == null) {
            try {
                ServiceCompat.startForeground(this, NOTIFICATION_ID, driveNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION)
                drive.start(DriveMode.Live)
                if (!active) {
                    active = true
                    scope.launch { drive.observeActiveDrive() }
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

    private fun driveNotification(): android.app.Notification {
        val channel = NotificationChannel(CHANNEL_ID, getString(R.string.drive_channel), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE,
        )
        val end = PendingIntent.getService(
            this, 0, Intent(this, DriveService::class.java).setAction(END_DRIVE), PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_menu_mylocation)
            .setContentTitle(getString(R.string.drive_notification_title))
            .setContentText(getString(R.string.drive_notification_detail))
            .setContentIntent(open)
            .setOnlyAlertOnce(true)
            .setOngoing(true)
            .addAction(0, getString(R.string.end_session), end)
            .build()
    }

    internal companion object {
        const val END_DRIVE = "com.overdrive.app.END_DRIVE"
        private const val CHANNEL_ID = "active-drive"
        private const val NOTIFICATION_ID = 1
    }
}
