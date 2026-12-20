package fr.fugue.wear.ui

import android.app.Application
import android.location.Location
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import fr.fugue.wear.data.AuthManager
import fr.fugue.wear.data.FileConfig
import fr.fugue.wear.data.TractiveRepository
import fr.fugue.wear.data.models.Pet
import fr.fugue.wear.data.models.TrackerState
import fr.fugue.wear.location.LocationHelper
import fr.fugue.wear.location.bearingDegrees
import fr.fugue.wear.location.distanceMeters
import fr.fugue.wear.sensors.CompassSensorManager
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

sealed interface AppScreen {
    data object Loading : AppScreen
    data object Login : AppScreen
    data object PetSelection : AppScreen
    data object Compass : AppScreen

    /**
     * Shown instead of the login form when local config (build-time or file)
     * is present but sign-in/loading failed: credentials are never requested
     * on screen in that case, the user only gets a retry action.
     */
    data class ConfigError(val message: String) : AppScreen
}

data class CompassUiState(
    val petName: String = "",
    val heading: Float = 0f,          // Device heading in degrees (0 = North)
    val bearingToPet: Float? = null,  // Bearing from watch to pet in degrees
    val distanceMeters: Float? = null,
    val petLatitude: Double? = null,
    val petLongitude: Double? = null,
    val myLatitude: Double? = null,
    val myLongitude: Double? = null,
    val batteryLevel: Int? = null,
    val accuracy: Double? = null,
    val liveTracking: Boolean = false,
    val isRefreshing: Boolean = false,
    val lastUpdate: Long = 0L,
    val error: String? = null,
    val sensorUsed: String? = null,
    val locationPermissionGranted: Boolean = true
) {
    /** True when the tracker last reported its position over a known WiFi. */
    val isOnWifi: Boolean get() = sensorUsed?.equals("KNOWN_WIFI", ignoreCase = true) == true
}

class FugueViewModel(application: Application) : AndroidViewModel(application) {

    private val authManager = AuthManager(application)
    private val repository = TractiveRepository(authManager)
    private val compassSensor = CompassSensorManager(application)
    private val locationHelper = LocationHelper(application)

    private val _screen = MutableStateFlow<AppScreen>(AppScreen.Loading)
    val screen: StateFlow<AppScreen> = _screen.asStateFlow()

    private val _pets = MutableStateFlow<List<Pet>>(emptyList())
    val pets: StateFlow<List<Pet>> = _pets.asStateFlow()

    private val _uiState = MutableStateFlow(
        CompassUiState(locationPermissionGranted = locationHelper.hasLocationPermission())
    )
    val uiState: StateFlow<CompassUiState> = _uiState.asStateFlow()

    private val _loginError = MutableStateFlow<String?>(null)
    val loginError: StateFlow<String?> = _loginError.asStateFlow()

    private val _isLoggingIn = MutableStateFlow(false)
    val isLoggingIn: StateFlow<Boolean> = _isLoggingIn.asStateFlow()

    private var selectedTrackerId: String? = null
    private var refreshJob: Job? = null
    private var headingJob: Job? = null
    private var locationJob: Job? = null
    private var localConfig: FileConfig? = null

    val hasCompassSensor: Boolean get() = compassSensor.isAvailable
    val hasLocationPermission: Boolean get() = locationHelper.hasLocationPermission()

    /**
     * Called after the system permission dialog closes. Without the location
     * permission no watch position is available, so no distance or pet arrow
     * can be computed; restart location updates once it is granted.
     */
    fun onLocationPermissionResult() {
        val granted = locationHelper.hasLocationPermission()
        _uiState.update { it.copy(locationPermissionGranted = granted) }
        if (granted && _screen.value == AppScreen.Compass) {
            startCompassUpdates()
        }
    }

    init {
        viewModelScope.launch {
            // Local config takes priority over everything else:
            // build-time embedded config first, then a file on the watch.
            val fileConfig = FileConfig.fromBuildConfig() ?: FileConfig.load(getApplication())
            if (fileConfig != null) {
                loginWithFileConfig(fileConfig)
                return@launch
            }
            val creds = authManager.getCredentials()
            val pet = authManager.getSelectedPet()
            if (creds != null && pet != null) {
                selectedTrackerId = pet.trackerId
                _uiState.update { it.copy(petName = pet.name) }
                _screen.value = AppScreen.Compass
                startCompassUpdates()
            } else if (creds != null) {
                loadPets()
            } else {
                _screen.value = AppScreen.Login
            }
        }
    }

    /**
     * Signs in with credentials from local config (build-time or file).
     * Go straight to the compass when the tracker is known, either from the
     * config itself or from the pet selected on a previous run, so nothing is
     * requested on screen at startup. On failure, show a retry screen instead
     * of the login form: local credentials are never requested on screen.
     */
    private suspend fun loginWithFileConfig(config: FileConfig) {
        localConfig = config
        _screen.value = AppScreen.Loading
        try {
            repository.authenticate(config.email, config.password)
        } catch (e: Exception) {
            _screen.value = AppScreen.ConfigError(
                "Sign-in with ${config.sourceLabel} failed: ${e.message ?: "unknown error"}"
            )
            return
        }
        val savedPet = authManager.getSelectedPet()
        when {
            config.trackerId != null ->
                startCompassWith(config.trackerId, config.petName ?: "Pet", config.petId ?: "")
            savedPet != null ->
                startCompassWith(savedPet.trackerId, savedPet.name, savedPet.petId)
            else -> loadPets()
        }
    }

    /** Re-attempt sign-in with the same local config, without any prompt. */
    fun retryLocalConfig() {
        val config = localConfig ?: return
        viewModelScope.launch { loginWithFileConfig(config) }
    }

    private suspend fun startCompassWith(trackerId: String, name: String, petId: String) {
        authManager.saveSelectedPet(petId, trackerId, name)
        selectedTrackerId = trackerId
        _uiState.update { it.copy(petName = name, error = null) }
        _screen.value = AppScreen.Compass
        startCompassUpdates()
    }

    /**
     * Failure while local config is present: never fall back to the login
     * form, show a retry screen instead.
     */
    private fun showErrorOrLogin(message: String) {
        if (localConfig != null) {
            _screen.value = AppScreen.ConfigError(message)
        } else {
            _screen.value = AppScreen.Login
            _loginError.value = message
        }
    }

    // --- Login ---

    fun login(email: String, password: String) {
        viewModelScope.launch {
            _isLoggingIn.value = true
            _loginError.value = null
            try {
                repository.authenticate(email, password)
                loadPets()
            } catch (e: Exception) {
                _loginError.value = "Auth failed: ${e.message ?: "check credentials"}"
            } finally {
                _isLoggingIn.value = false
            }
        }
    }

    private suspend fun loadPets() {
        _screen.value = AppScreen.Loading
        try {
            val petList = repository.getPets()
            _pets.value = petList
            when {
                petList.isEmpty() ->
                    showErrorOrLogin("No pets with trackers found on this account")
                // A single tracker needs no selection: go straight to the compass.
                petList.size == 1 -> {
                    val pet = petList[0]
                    startCompassWith(pet.trackerId, pet.name, pet.petId)
                }
                else -> _screen.value = AppScreen.PetSelection
            }
        } catch (e: Exception) {
            showErrorOrLogin("Failed to load pets: ${e.message}")
        }
    }

    // --- Pet selection ---

    fun selectPet(pet: Pet) {
        viewModelScope.launch {
            startCompassWith(pet.trackerId, pet.name, pet.petId)
        }
    }

    fun backToPetSelection() {
        stopCompassUpdates()
        viewModelScope.launch { loadPets() }
    }

    fun logout() {
        stopCompassUpdates()
        viewModelScope.launch {
            authManager.clearAll()
            selectedTrackerId = null
            _uiState.value = CompassUiState()
            _screen.value = AppScreen.Login
        }
    }

    // --- Compass / live tracking ---

    private fun startCompassUpdates() {
        // Device heading from rotation vector sensor
        headingJob?.cancel()
        headingJob = viewModelScope.launch {
            compassSensor.heading.collect { heading ->
                _uiState.update { it.copy(heading = heading) }
            }
        }

        // Watch GPS location
        locationJob?.cancel()
        locationJob = viewModelScope.launch {
            // Last known position first: gives a usable distance right away,
            // even indoors where a fresh GPS fix can take a long time.
            locationHelper.getLastKnownLocation()?.let { updateRelativePosition(it) }
            try {
                locationHelper.locationUpdates(5000L).collect { location ->
                    updateRelativePosition(location)
                }
            } catch (e: Exception) {
                // Fall back to one-shot location
                val loc = locationHelper.getCurrentLocation()
                if (loc != null) updateRelativePosition(loc)
            }
        }

        // Initial pet position fetch
        refreshPetPosition()
    }

    private fun stopCompassUpdates() {
        headingJob?.cancel()
        locationJob?.cancel()
        refreshJob?.cancel()
        headingJob = null
        locationJob = null
        refreshJob = null
    }

    private fun updateRelativePosition(myLocation: Location) {
        val state = _uiState.value
        val petLat = state.petLatitude ?: return
        val petLon = state.petLongitude ?: return

        val distance = distanceMeters(
            myLocation.latitude, myLocation.longitude,
            petLat, petLon
        )
        val bearing = bearingDegrees(
            myLocation.latitude, myLocation.longitude,
            petLat, petLon
        )

        _uiState.update {
            it.copy(
                myLatitude = myLocation.latitude,
                myLongitude = myLocation.longitude,
                distanceMeters = distance,
                bearingToPet = bearing
            )
        }
    }

    /**
     * Fetches the pet's position once.
     */
    fun refreshPetPosition() {
        val trackerId = selectedTrackerId ?: return
        viewModelScope.launch {
            _uiState.update { it.copy(isRefreshing = true, error = null) }
            try {
                val trackerState: TrackerState = repository.getTrackerState(trackerId)
                _uiState.update { state ->
                    val newState = state.copy(
                        petLatitude = trackerState.latitude,
                        petLongitude = trackerState.longitude,
                        accuracy = trackerState.accuracy,
                        batteryLevel = trackerState.batteryLevel,
                        sensorUsed = trackerState.sensorUsed,
                        isRefreshing = false,
                        lastUpdate = System.currentTimeMillis()
                    )
                    // Recompute distance/bearing if we have my location
                    val myLat = state.myLatitude
                    val myLon = state.myLongitude
                    if (myLat != null && myLon != null &&
                        trackerState.latitude != null && trackerState.longitude != null
                    ) {
                        newState.copy(
                            distanceMeters = distanceMeters(
                                myLat, myLon,
                                trackerState.latitude, trackerState.longitude
                            ),
                            bearingToPet = bearingDegrees(
                                myLat, myLon,
                                trackerState.latitude, trackerState.longitude
                            )
                        )
                    } else {
                        newState
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(isRefreshing = false, error = "Update failed: ${e.message}")
                }
            }
        }
    }

    /**
     * Toggles live tracking mode on the tracker and starts/stops
     * periodic position refreshes accordingly.
     */
    fun toggleLiveTracking() {
        val trackerId = selectedTrackerId ?: return
        val newValue = !_uiState.value.liveTracking

        viewModelScope.launch {
            try {
                val success = repository.setLiveTracking(trackerId, newValue)
                if (success) {
                    _uiState.update { it.copy(liveTracking = newValue) }
                    if (newValue) {
                        startLiveRefreshLoop()
                    } else {
                        refreshJob?.cancel()
                        refreshJob = null
                    }
                } else {
                    _uiState.update { it.copy(error = "Live tracking command not confirmed") }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(error = "Live toggle failed: ${e.message}") }
            }
        }
    }

    /**
     * While live tracking is on, poll the tracker position frequently.
     * Live mode on Tractive hardware pushes updates every few seconds;
     * we poll every 3 seconds to approximate real-time on the watch.
     */
    private fun startLiveRefreshLoop() {
        refreshJob?.cancel()
        refreshJob = viewModelScope.launch {
            while (isActive) {
                refreshPetPositionSuspend()
                delay(3000L)
            }
        }
    }

    private suspend fun refreshPetPositionSuspend() {
        val trackerId = selectedTrackerId ?: return
        try {
            val trackerState = repository.getTrackerState(trackerId)
            _uiState.update { state ->
                val myLat = state.myLatitude
                val myLon = state.myLongitude
                val petLat = trackerState.latitude
                val petLon = trackerState.longitude
                state.copy(
                    petLatitude = petLat,
                    petLongitude = petLon,
                    accuracy = trackerState.accuracy,
                    batteryLevel = trackerState.batteryLevel,
                    sensorUsed = trackerState.sensorUsed,
                    lastUpdate = System.currentTimeMillis(),
                    distanceMeters = if (myLat != null && myLon != null && petLat != null && petLon != null) {
                        distanceMeters(myLat, myLon, petLat, petLon)
                    } else state.distanceMeters,
                    bearingToPet = if (myLat != null && myLon != null && petLat != null && petLon != null) {
                        bearingDegrees(myLat, myLon, petLat, petLon)
                    } else state.bearingToPet
                )
            }
        } catch (e: Exception) {
            // Keep last known state on transient errors during live polling
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopCompassUpdates()
    }
}
