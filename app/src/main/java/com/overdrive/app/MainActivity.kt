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
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.overdrive.app.location.AndroidSpeedSource
import com.overdrive.app.media.AndroidMusicSource
import com.overdrive.app.model.DriveMode
import com.overdrive.app.ui.DriveScreen
import com.overdrive.app.ui.DriveViewModel
import com.overdrive.app.ui.CommsCordTheme
import kotlinx.coroutines.launch

// Android creates this entry point. Compose owns the UI inside setContent.
class MainActivity : ComponentActivity() {
    private val musicSource by lazy { AndroidMusicSource(applicationContext) }
    private val driveViewModel: DriveViewModel by viewModels {
        viewModelFactory {
            initializer { DriveViewModel(AndroidSpeedSource(applicationContext), musicSource) }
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
                DriveScreen(
                    state = state,
                    onStart = { driveViewModel.start(DriveMode.Live) },
                    onDemo = { driveViewModel.start(DriveMode.Demo) },
                    onStop = driveViewModel::stop,
                    onSpeedChanged = driveViewModel::setSpeed,
                    onShareSpeedChanged = driveViewModel::setShareSpeed,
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
