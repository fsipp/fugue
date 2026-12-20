package fr.fugue.wear

import android.Manifest
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import fr.fugue.wear.ui.AppScreen
import fr.fugue.wear.ui.FugueApp
import fr.fugue.wear.ui.FugueViewModel

class MainActivity : ComponentActivity() {

    private val viewModel: FugueViewModel by viewModels()

    private val locationPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.onLocationPermissionResult()
    }

    private fun requestLocationPermission() {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        setContent {
            LaunchedEffect(Unit) {
                if (!viewModel.hasLocationPermission) {
                    requestLocationPermission()
                }
            }
            // Keep the screen on while the compass is actively used with both
            // positions known; let it sleep otherwise (login, waiting for GPS…).
            val screen by viewModel.screen.collectAsState()
            val uiState by viewModel.uiState.collectAsState()
            val keepScreenOn = screen == AppScreen.Compass &&
                uiState.distanceMeters != null && uiState.bearingToPet != null
            LaunchedEffect(keepScreenOn) {
                if (keepScreenOn) {
                    window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                } else {
                    window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                }
            }

            FugueApp(
                viewModel = viewModel,
                onRequestLocationPermission = ::requestLocationPermission
            )
        }
    }
}
