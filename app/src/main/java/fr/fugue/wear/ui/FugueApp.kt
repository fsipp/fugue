package fr.fugue.wear.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.wear.compose.material3.CircularProgressIndicator
import androidx.wear.compose.material3.MaterialTheme
import androidx.wear.compose.material3.Text
import fr.fugue.wear.ui.theme.FugueTheme

@Composable
fun FugueApp(
    viewModel: FugueViewModel,
    onRequestLocationPermission: () -> Unit = {}
) {
    FugueTheme {
        val screen by viewModel.screen.collectAsState()
        val pets by viewModel.pets.collectAsState()
        val uiState by viewModel.uiState.collectAsState()
        val loginError by viewModel.loginError.collectAsState()
        val isLoggingIn by viewModel.isLoggingIn.collectAsState()

        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            when (val s = screen) {
                is AppScreen.Loading -> {
                    CircularProgressIndicator()
                }
                is AppScreen.Login -> {
                    LoginScreen(
                        isLoggingIn = isLoggingIn,
                        error = loginError,
                        onLogin = viewModel::login
                    )
                }
                is AppScreen.PetSelection -> {
                    PetSelectionScreen(
                        pets = pets,
                        onPetSelected = viewModel::selectPet,
                        onLogout = viewModel::logout
                    )
                }
                is AppScreen.Compass -> {
                    CompassScreen(
                        state = uiState,
                        onToggleLive = viewModel::toggleLiveTracking,
                        onRefresh = viewModel::refreshPetPosition,
                        onBack = viewModel::backToPetSelection,
                        onRequestLocationPermission = onRequestLocationPermission
                    )
                }
                is AppScreen.ConfigError -> {
                    ConfigErrorScreen(
                        message = s.message,
                        onRetry = viewModel::retryLocalConfig
                    )
                }
            }
        }
    }
}
