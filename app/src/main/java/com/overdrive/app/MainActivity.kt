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
import androidx.compose.material3.Text
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.res.stringResource
import androidx.core.app.NotificationManagerCompat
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
import com.overdrive.app.ui.ArtworkScreen
import com.overdrive.app.ui.CommsCordShell
import com.overdrive.app.ui.CommsCordTab
import com.overdrive.app.ui.CommsCordTheme
import com.overdrive.app.ui.DriveAction
import com.overdrive.app.ui.DriveScreen
import com.overdrive.app.ui.OfflineMapsScreen
import com.overdrive.app.ui.OfflineMapsViewModel
import com.overdrive.app.ui.PassengerSheet
import com.overdrive.app.ui.SettingsScreen

// Android creates this entry point. Compose owns the UI inside setContent.
class MainActivity : ComponentActivity() {
    private val commsCord get() = application as CommsCordApplication
    private val drive get() = commsCord.drive
    private var trackAccessGranted by mutableStateOf(false)
    private var precise by mutableStateOf(false)
    private var locationEnabled by mutableStateOf(false)
    private var notifications by mutableStateOf(false)
    private var openDrive by mutableIntStateOf(0)
    private val offlineMapsViewModel: OfflineMapsViewModel by viewModels {
        viewModelFactory {
            initializer { OfflineMapsViewModel(commsCord.roadMaps, PlaceSearch(applicationContext)) }
        }
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        precise = hasPreciseLocation()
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
                val delivery = discordStatus.forDrive(state)
                var locationPrompt by rememberSaveable { mutableStateOf(false) }
                val screens = rememberSaveableStateHolder()
                var tab by rememberSaveable { mutableStateOf(CommsCordTab.Live) }
                var showMaps by rememberSaveable { mutableStateOf(false) }
                LaunchedEffect(openDrive) {
                    if (openDrive > 0) {
                        showMaps = false
                        tab = CommsCordTab.Live
                    }
                }
                if (locationPrompt) PassengerSheet(
                    R.string.location_title, onDismiss = { locationPrompt = false },
                    action = R.string.location_continue, onConfirm = { locationPrompt = false; startLiveDrive() },
                ) {
                    Text(stringResource(R.string.location_detail))
                    Text(stringResource(if (state.shareRoadName) R.string.road_shared else R.string.road_private))
                }
                BackHandler(enabled = showMaps || tab != CommsCordTab.Live) {
                    if (showMaps) showMaps = false else tab = CommsCordTab.Live
                }
                if (showMaps) {
                    OfflineMapsScreen(offlineMapsViewModel, onBack = { showMaps = false })
                } else {
                    CommsCordShell(
                        state = state,
                        tab = tab,
                        onTabChanged = { tab = it },
                        action = {
                            DriveAction(
                                state.mode, delivery.status,
                                onStart = { if (hasPreciseLocation()) startLiveDrive() else locationPrompt = true },
                                onStop = { endDrive(); tab = CommsCordTab.Live },
                            )
                        },
                    ) { wide ->
                        screens.SaveableStateProvider(tab) {
                            when (tab) {
                                CommsCordTab.Live -> DriveScreen(
                                    state = state,
                                    delivery = delivery,
                                    wide = wide,
                                    firstDrive = !precise,
                                    trackAccessGranted = trackAccessGranted,
                                    onDemo = { drive.start(DriveMode.Demo) },
                                    onSpeedChanged = drive::setSpeed,
                                    onShareSpeedChanged = drive::setShareSpeed,
                                    onShareMappedLimitChanged = drive::setShareMappedLimit,
                                    onShareRoadNameChanged = drive::setShareRoadName,
                                    onShareMusicChanged = drive::setShareMusic,
                                    onEnableSpeed = ::requestSpeedLocation,
                                    onLocationSettings = ::openLocationSettings,
                                    onAppSettings = ::openAppSettings,
                                    onEnableMusic = ::openTrackSettings,
                                )
                                CommsCordTab.Artwork -> ArtworkScreen(
                                    drive = state,
                                    delivery = delivery,
                                    wide = wide,
                                    studio = commsCord.artwork,
                                    onChoose = drive::chooseArtwork,
                                )
                                CommsCordTab.Settings -> SettingsScreen(
                                    mode = state.mode,
                                    wide = wide,
                                    trackAccess = trackAccessGranted,
                                    locationEnabled = locationEnabled,
                                    precise = precise,
                                    notifications = notifications,
                                    onOpenMaps = { showMaps = true },
                                    onEnableMusic = ::openTrackSettings,
                                    onLocationSettings = ::openLocationSettings,
                                    onAppSettings = ::openAppSettings,
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (intent.action == DriveService.OPEN_DRIVE) openDrive++
    }

    override fun onResume() {
        super.onResume()
        trackAccessGranted = commsCord.music.hasAccess()
        precise = hasPreciseLocation()
        locationEnabled = getSystemService(LocationManager::class.java)?.let { LocationManagerCompat.isLocationEnabled(it) } == true
        notifications = NotificationManagerCompat.from(this).areNotificationsEnabled()
    }

    private fun requestSpeedLocation() {
        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun endDrive() {
        if (drive.state.value.mode == DriveMode.Live) {
            startService(Intent(this, DriveService::class.java).setAction(DriveService.END_DRIVE))
        } else {
            drive.stop()
        }
    }

    private fun openLocationSettings() = openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))

    private fun openTrackSettings() = openSettings(commsCord.music.accessSettingsIntent())

    private fun openAppSettings() = openSettings(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)),
    )

    private fun hasPreciseLocation() = checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) ==
        PackageManager.PERMISSION_GRANTED

    private fun startLiveDrive() {
        val location = getSystemService(LocationManager::class.java)
        when {
            !hasPreciseLocation() -> requestSpeedLocation()
            location == null || !LocationManagerCompat.isLocationEnabled(location) -> {
                showDriveStartFailed()
                openLocationSettings()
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
