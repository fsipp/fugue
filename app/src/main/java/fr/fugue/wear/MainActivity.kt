package fr.fugue.wear

import android.Manifest
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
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
            FugueApp(
                viewModel = viewModel,
                onRequestLocationPermission = ::requestLocationPermission
            )
        }
    }
}
