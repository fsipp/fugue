package fr.fugue.wear.data.models

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonNames

@Serializable
data class AuthRequest(
    @SerialName("platform_email") val platformEmail: String,
    @SerialName("platform_token") val platformToken: String,
    @SerialName("grant_type") val grantType: String = "tractive"
)

@Serializable
data class AuthResponse(
    @SerialName("user_id") val userId: String,
    @SerialName("access_token") val accessToken: String,
    @SerialName("expires_at") val expiresAt: Long = 0
)

@Serializable
data class TrackableObjectStub(
    @SerialName("_id") val id: String
)

@Serializable
data class TrackableDetails(
    @SerialName("_id") val id: String,
    @SerialName("device_id") val deviceId: String? = null,
    val details: PetDetails? = null
)

@Serializable
data class PetDetails(
    val name: String = "",
    val type: String? = null,
    val breed: String? = null,
    val weight: Int? = null
)

@Serializable
data class TrackerDetails(
    @SerialName("_id") val id: String,
    val state: String? = null,
    @SerialName("state_reason") val stateReason: String? = null,
    @SerialName("charging_state") val chargingState: String? = null,
    @SerialName("power_saving_zone_id") val powerSavingZoneId: String? = null
)

@Serializable
data class HardwareReport(
    @SerialName("battery_level") val batteryLevel: Int? = null,
    @SerialName("power_saving_zone_id") val powerSavingZoneId: String? = null
)

@Serializable
data class PositionReport(
    val latlong: List<Double>? = null,
    @SerialName("pos_uncertainty") val posUncertainty: Double? = null,
    @SerialName("sensor_used") val sensorUsed: String? = null,
    val time: String? = null
) {
    val latitude: Double? get() = latlong?.getOrNull(0)
    val longitude: Double? get() = latlong?.getOrNull(1)
}

@Serializable
data class CommandResult(
    val pending: Boolean = false,
    val result: String? = null
)

/** A pet paired with its tracker, ready for display. */
data class Pet(
    val petId: String,
    val trackerId: String,
    val name: String
)

/** Live state of a tracker, merged from REST responses. */
data class TrackerState(
    val latitude: Double? = null,
    val longitude: Double? = null,
    val accuracy: Double? = null,
    val batteryLevel: Int? = null,
    val sensorUsed: String? = null,
    val liveTracking: Boolean? = null,
    val lastUpdate: Long = System.currentTimeMillis()
)
