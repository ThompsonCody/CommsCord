package com.overdrive.app

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Intent
import android.net.Uri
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
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.maps.AndroidRoadMaps
import com.overdrive.app.maps.PlaceSearch
import com.overdrive.app.media.AndroidMusicSource
import com.overdrive.app.model.DriveMode
import com.overdrive.app.ui.DriveScreen
import com.overdrive.app.ui.DriveViewModel
import com.overdrive.app.ui.CommsCordTheme
import com.overdrive.app.ui.OfflineMapsScreen
import com.overdrive.app.ui.OfflineMapsViewModel
import kotlinx.coroutines.launch

// Android creates this entry point. Compose owns the UI inside setContent.
class MainActivity : ComponentActivity() {
    private val musicSource by lazy { AndroidMusicSource(applicationContext) }
    private val roadMaps by lazy { AndroidRoadMaps(applicationContext) }
    private val driveViewModel: DriveViewModel by viewModels {
        viewModelFactory {
            initializer { DriveViewModel(AndroidSpeedSource(applicationContext, roadMaps), musicSource) }
        }
    }
    private val offlineMapsViewModel: OfflineMapsViewModel by viewModels {
        viewModelFactory {
            initializer { OfflineMapsViewModel(roadMaps, PlaceSearch(applicationContext)) }
        }
    }
    private val locationPermission = registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        driveViewModel.refreshLocationPermission()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { driveViewModel.observeDriveInputs() }
        }
        setContent {
            CommsCordTheme {
                val state by driveViewModel.state.collectAsStateWithLifecycle()
                val maps by offlineMapsViewModel.state.collectAsStateWithLifecycle()
                var showMaps by rememberSaveable { mutableStateOf(false) }
                BackHandler(enabled = showMaps) { showMaps = false }
                if (showMaps) {
                    OfflineMapsScreen(offlineMapsViewModel, onBack = { showMaps = false })
                } else {
                    DriveScreen(
                        state = state,
                        hasOfflineMaps = maps.maps.isNotEmpty(),
                        onOpenMaps = { showMaps = true },
                        onStart = { driveViewModel.start(DriveMode.Live) },
                        onDemo = { driveViewModel.start(DriveMode.Demo) },
                        onStop = driveViewModel::stop,
                        onSpeedChanged = driveViewModel::setSpeed,
                        onShareSpeedChanged = driveViewModel::setShareSpeed,
                        onShareMappedLimitChanged = driveViewModel::setShareMappedLimit,
                        onShareMusicChanged = driveViewModel::setShareMusic,
                        onEnableSpeed = ::requestSpeedLocation,
                        onLocationSettings = { openSettings(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) },
                        onAppSettings = {
                            openSettings(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", packageName, null)))
                        },
                        onEnableMusic = { openSettings(musicSource.accessSettingsIntent()) },
                    )
                }
            }
        }
    }

    private fun requestSpeedLocation() {
        locationPermission.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION))
    }

    private fun openSettings(intent: Intent) {
        try {
            startActivity(intent)
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, R.string.settings_unavailable, Toast.LENGTH_SHORT).show()
        }
    }
}
