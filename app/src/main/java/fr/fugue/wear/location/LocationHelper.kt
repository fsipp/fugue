package fr.fugue.wear.location

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import androidx.core.content.ContextCompat
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Helper for obtaining the watch's current GPS location.
 */
class LocationHelper(private val context: Context) {

    private val fusedLocationClient = LocationServices.getFusedLocationProviderClient(context)

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasLocationPermission(): Boolean {
        // Android 12+ lets the user grant approximate location only
        // (ACCESS_COARSE_LOCATION). Accept either one: checking FINE alone
        // made the app re-ask at every startup and show the permission
        // banner forever even after the user had granted access.
        return hasFineLocationPermission() || ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    /**
     * High accuracy requires FINE; with approximate-only permission the
     * fused provider must be asked for a balanced priority instead, else it
     * delivers no position at all.
     */
    private fun locationPriority(): Int =
        if (hasFineLocationPermission()) Priority.PRIORITY_HIGH_ACCURACY
        else Priority.PRIORITY_BALANCED_POWER_ACCURACY

    /**
     * Returns the last known location immediately, without waiting for a
     * fresh GPS fix. Indoors a fresh fix can take a long time or never
     * come, while the fused provider usually has a recent position already.
     */
    suspend fun getLastKnownLocation(): Location? = suspendCancellableCoroutine { continuation ->
        if (!hasLocationPermission()) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }
        try {
            fusedLocationClient.lastLocation
                .addOnSuccessListener { continuation.resume(it) }
                .addOnFailureListener { continuation.resume(null) }
        } catch (e: SecurityException) {
            continuation.resume(null)
        }
    }

    /**
     * Gets the last known location or requests a fresh one.
     */
    suspend fun getCurrentLocation(): Location? = suspendCancellableCoroutine { continuation ->
        if (!hasLocationPermission()) {
            continuation.resume(null)
            return@suspendCancellableCoroutine
        }

        val cancellationToken = CancellationTokenSource()
        continuation.invokeOnCancellation { cancellationToken.cancel() }

        try {
            fusedLocationClient.getCurrentLocation(
                locationPriority(),
                cancellationToken.token
            ).addOnSuccessListener { location ->
                continuation.resume(location)
            }.addOnFailureListener {
                continuation.resume(null)
            }
        } catch (e: SecurityException) {
            continuation.resume(null)
        }
    }

    /**
     * Flow of location updates while active.
     */
    fun locationUpdates(intervalMs: Long = 5000L): Flow<Location> = callbackFlow {
        if (!hasLocationPermission()) {
            close(SecurityException("Location permission not granted"))
            return@callbackFlow
        }

        val request = com.google.android.gms.location.LocationRequest.Builder(
            locationPriority(),
            intervalMs
        ).build()

        val callback = object : com.google.android.gms.location.LocationCallback() {
            override fun onLocationResult(result: com.google.android.gms.location.LocationResult) {
                result.lastLocation?.let { trySend(it) }
            }
        }

        try {
            fusedLocationClient.requestLocationUpdates(
                request,
                callback,
                context.mainLooper
            )
        } catch (e: SecurityException) {
            close(e)
            return@callbackFlow
        }

        awaitClose { fusedLocationClient.removeLocationUpdates(callback) }
    }
}

/**
 * Computes the great-circle distance between two points in meters (Haversine).
 */
fun distanceMeters(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val earthRadius = 6371000.0 // meters
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = Math.sin(dLat / 2) * Math.sin(dLat / 2) +
            Math.cos(Math.toRadians(lat1)) * Math.cos(Math.toRadians(lat2)) *
            Math.sin(dLon / 2) * Math.sin(dLon / 2)
    val c = 2 * Math.atan2(Math.sqrt(a), Math.sqrt(1 - a))
    return (earthRadius * c).toFloat()
}

/**
 * Computes the initial bearing from point 1 to point 2 in degrees (0 = North).
 */
fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Float {
    val dLon = Math.toRadians(lon2 - lon1)
    val lat1Rad = Math.toRadians(lat1)
    val lat2Rad = Math.toRadians(lat2)
    val y = Math.sin(dLon) * Math.cos(lat2Rad)
    val x = Math.cos(lat1Rad) * Math.sin(lat2Rad) -
            Math.sin(lat1Rad) * Math.cos(lat2Rad) * Math.cos(dLon)
    var bearing = Math.toDegrees(Math.atan2(y, x))
    if (bearing < 0) bearing += 360.0
    return bearing.toFloat()
}

/** Formats a distance in meters as a human-readable string. */
fun formatDistance(meters: Float): String {
    return when {
        meters < 1000 -> "${meters.toInt()} m"
        meters < 10000 -> "%.2f km".format(meters / 1000f)
        else -> "%.1f km".format(meters / 1000f)
    }
}
