package com.overdrive.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.overdrive.app.discord.DiscordPlatform
import com.overdrive.app.drive.DriveService
import com.overdrive.app.maps.PlaceSearch
import com.overdrive.app.model.DriveMode
import com.overdrive.app.ui.DriveScreen
import com.overdrive.app.ui.CommsCordTheme
import com.overdrive.app.ui.OfflineMapsScreen
import com.overdrive.app.ui.OfflineMapsViewModel

// Android creates this entry point. Compose owns the UI inside setContent.
class MainActivity : ComponentActivity() {
    private val commsCord get() = application as CommsCordApplication
    private val drive get() = commsCord.drive
    private val offlineMapsViewModel: OfflineMapsViewModel by viewModels {
        viewModelFactory {
            initializer { OfflineMapsViewModel(commsCord.roadMaps, PlaceSearch(applicationContext)) }
        }
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        drive.refreshLocationPermission()
        if (drive.state.value.mode == null) {
            if (hasPreciseLocation()) startLiveDrive() else showDriveStartFailed()
        }
    }
    private val notificationPermission = registerForActivityResult(ActivityResultContracts.RequestPermission()) {
        launchDriveService()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        DiscordPlatform.attach(this)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        setContent {
            CommsCordTheme {
                val state by drive.state.collectAsStateWithLifecycle()
                val discordStatus by drive.discordStatus.collectAsStateWithLifecycle()
                val maps by offlineMapsViewModel.state.collectAsStateWithLifecycle()
                var showMaps by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = showMaps) { showMaps = false }
                if (showMaps) {
                    OfflineMapsScreen(offlineMapsViewModel, onBack = { showMaps = false })
                } else {
                    DriveScreen(
                        state = state,
                        discordStatus = discordStatus,
                        onOpenMaps = { showMaps = true },
                        onStart = ::startLiveDrive,
                        onDemo = { drive.start(DriveMode.Demo) },
                        onStop = {
                            if (state.mode == DriveMode.Live) {
                                startService(Intent(this, DriveService::class.java).setAction(DriveService.END_DRIVE))
                            } else drive.stop()
                        },
                        onSpeedChanged = drive::setSpeed,
                        onShareSpeedChanged = drive::setShareSpeed,
                        onShareMappedLimitChanged = drive::setShareMappedLimit,
                        onShareMusicChanged = drive::setShareMusic,
                        onShareToDiscordChanged = drive::setShareToDiscord,
                        onEnableSpeed = ::requestSpeedLocation,
                        onLocationSettings = { openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                        onAppSettings = {
                            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                        },
                        onEnableMusic = { openSettings(commsCord.music.accessSettingsIntent()) },
                    )
                }
            }
        }
    }

    private fun requestSpeedLocation() {
        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun hasPreciseLocation() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun startLiveDrive() {
        val location = getSystemService(LocationManager::class.java)
        when {
            !hasPreciseLocation() -> requestSpeedLocation()
            location == null || !LocationManagerCompat.isLocationEnabled(location) -> {
                showDriveStartFailed()
                openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
            }
            Build.VERSION.SDK_INT >= 33 &&
                checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED ->
                notificationPermission.launch(Manifest.permission.POST_NOTIFICATIONS)
            else -> launchDriveService()
        }
    }

    private fun launchDriveService() {
        try {
            ContextCompat.startForegroundService(this, Intent(this, DriveService::class.java))
        } catch (_: SecurityException) {
            showDriveStartFailed()
        } catch (_: IllegalStateException) {
            showDriveStartFailed()
        }
    }

    private fun showDriveStartFailed() {
        Toast.makeText(this, R.string.drive_start_failed, Toast.LENGTH_LONG).show()
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}
