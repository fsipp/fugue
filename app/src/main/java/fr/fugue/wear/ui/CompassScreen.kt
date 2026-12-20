package fr.fugue.wear.ui

import androidx.compose.foundation.layout.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.wear.compose.foundation.lazy.ScalingLazyColumn
import androidx.wear.compose.foundation.lazy.rememberScalingLazyListState
import androidx.wear.compose.material3.*
import fr.fugue.wear.location.formatDistance
import fr.fugue.wear.ui.components.CompassDial
import fr.fugue.wear.ui.theme.FugueAmber
import fr.fugue.wear.ui.theme.FugueGreen
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun CompassScreen(
    state: CompassUiState,
    onToggleLive: () -> Unit,
    onRefresh: () -> Unit,
    onBack: () -> Unit,
    onRequestLocationPermission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val listState = rememberScalingLazyListState()

    Box(modifier = modifier.fillMaxSize()) {
        ScalingLazyColumn(
            state = listState,
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.fillMaxSize()
        ) {
            // Pet name header
            item {
                Text(
                    text = state.petName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            // Without the location permission no watch position is available,
            // so no distance or pet arrow can be computed. Say so explicitly
            // instead of waiting silently.
            if (!state.locationPermissionGranted) {
                item {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxWidth(0.85f)
                    ) {
                        Text(
                            text = "Location permission is required for distance and direction.",
                            style = MaterialTheme.typography.bodyExtraSmall,
                            color = MaterialTheme.colorScheme.error,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        CompactButton(onClick = onRequestLocationPermission) {
                            Text("Enable location", style = MaterialTheme.typography.labelSmall)
                        }
                    }
                }
            }

            // Compass dial
            item {
                Spacer(modifier = Modifier.height(4.dp))
                CompassDial(
                    heading = state.heading,
                    bearingToPet = state.bearingToPet,
                    dialSize = 170.dp
                )
            }

            // Distance readout
            item {
                val distanceText = when {
                    state.distanceMeters != null -> formatDistance(state.distanceMeters!!)
                    state.petLatitude == null -> "Waiting for tracker…"
                    state.myLatitude == null -> "Waiting for watch GPS…"
                    else -> "--"
                }
                Text(
                    text = distanceText,
                    style = MaterialTheme.typography.displaySmall,
                    fontWeight = FontWeight.Bold,
                    color = if (state.distanceMeters != null) FugueAmber
                            else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Direction label (cardinal + degrees relative to watch)
            item {
                DirectionLabel(state)
            }

            // Status row: battery + accuracy + last update
            item {
                StatusRow(state)
            }

            // Error message
            if (state.error != null) {
                item {
                    Text(
                        text = state.error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.8f)
                    )
                }
            }

            // Live tracking toggle
            item {
                Spacer(modifier = Modifier.height(4.dp))
                LiveTrackingButton(
                    isLive = state.liveTracking,
                    isRefreshing = state.isRefreshing,
                    onToggle = onToggleLive
                )
            }

            // On WiFi the tracker reports infrequently: point to live mode
            // as the way to get real-time GPS updates.
            if (state.isOnWifi && !state.liveTracking) {
                item {
                    Text(
                        text = "On WiFi — turn LIVE on for real-time GPS",
                        style = MaterialTheme.typography.bodyExtraSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(0.85f)
                    )
                }
            }

            // Refresh + back buttons
            item {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CompactButton(onClick = onRefresh) {
                        Text("Refresh", style = MaterialTheme.typography.labelSmall)
                    }
                    CompactButton(onClick = onBack) {
                        Text("Pets", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }
    }
}

@Composable
private fun DirectionLabel(state: CompassUiState) {
    val bearing = state.bearingToPet
    if (bearing == null) {
        val message = when {
            state.petLatitude == null -> "Waiting for tracker position"
            state.myLatitude == null -> "Waiting for watch GPS"
            else -> "Waiting for position"
        }
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        return
    }

    // Relative angle: bearing to pet minus where the watch is pointing
    var relative = bearing - state.heading
    while (relative > 180) relative -= 360f
    while (relative < -180) relative += 360f

    val cardinal = cardinalDirection(bearing)
    val relativeText = when {
        relative in -15f..15f -> "straight ahead"
        relative in 15f..75f -> "ahead, to your right"
        relative in 75f..105f -> "to your right"
        relative in 105f..165f -> "behind, to your right"
        relative in -75f..-15f -> "ahead, to your left"
        relative in -105f..-75f -> "to your left"
        relative in -165f..-105f -> "behind, to your left"
        else -> "behind you"
    }

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "$cardinal • ${bearing.toInt()}°",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = relativeText,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun StatusRow(state: CompassUiState) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        positionSourceLabel(state.sensorUsed)?.let { source ->
            Text(
                text = source,
                style = MaterialTheme.typography.bodySmall,
                color = if (source == "WiFi") MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        state.batteryLevel?.let { battery ->
            val batteryColor = when {
                battery > 50 -> FugueGreen
                battery > 20 -> FugueAmber
                else -> MaterialTheme.colorScheme.error
            }
            Text(
                text = "🔋 $battery%",
                style = MaterialTheme.typography.bodySmall,
                color = batteryColor
            )
        }
        state.accuracy?.let { acc ->
            Text(
                text = "±${acc.toInt()}m",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (state.lastUpdate > 0) {
            val time = SimpleDateFormat("HH:mm:ss", Locale.getDefault())
                .format(Date(state.lastUpdate))
            Text(
                text = time,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun LiveTrackingButton(
    isLive: Boolean,
    isRefreshing: Boolean,
    onToggle: () -> Unit
) {
    Button(
        onClick = onToggle,
        colors = ButtonDefaults.buttonColors(
            containerColor = if (isLive) FugueGreen else MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = if (isLive) androidx.compose.ui.graphics.Color.Black
                            else MaterialTheme.colorScheme.onSurface
        ),
        modifier = Modifier.fillMaxWidth(0.75f)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
          val dotColor = if (isLive) androidx.compose.ui.graphics.Color.Black
              else MaterialTheme.colorScheme.onSurfaceVariant
            // Live indicator dot
            androidx.compose.foundation.Canvas(modifier = Modifier.size(8.dp)) {
                drawCircle(color = dotColor)
            }
            Text(
                text = if (isLive) "LIVE ON" else "LIVE OFF",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.Bold
            )
            if (isRefreshing && isLive) {
                CircularProgressIndicator(
                    modifier = Modifier.size(12.dp)
                )
            }
        }
    }
}

private fun cardinalDirection(bearing: Float): String {
    val directions = arrayOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val index = ((bearing + 22.5f) / 45f).toInt() % 8
    return directions[index]
}

/** Human-readable label for the tracker's position source (sensor_used). */
private fun positionSourceLabel(sensorUsed: String?): String? {
    if (sensorUsed.isNullOrBlank()) return null
    return when (sensorUsed.uppercase()) {
        "KNOWN_WIFI" -> "WiFi"
        "GPS" -> "GPS"
        "CELLULAR", "CELL" -> "Cellular"
        "BLE" -> "Bluetooth"
        else -> sensorUsed.lowercase().replace('_', ' ')
            .replaceFirstChar { it.uppercase() }
    }
}
