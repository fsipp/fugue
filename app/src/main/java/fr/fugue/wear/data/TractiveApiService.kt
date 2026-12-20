package fr.fugue.wear.data

import fr.fugue.wear.data.models.*
import retrofit2.http.*

/**
 * Retrofit interface for the Tractive REST API.
 * Base URL: https://graph.tractive.com/4/
 * Reverse-engineered from the Tractive web app (see zhulik/aiotractive).
 */
interface TractiveApiService {

    @POST("auth/token")
    suspend fun authenticate(
        @Header("x-tractive-client") clientId: String,
        @Body request: AuthRequest
    ): AuthResponse

    @GET("user/{userId}/trackable_objects")
    suspend fun getTrackableObjects(
        @Path("userId") userId: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userIdHeader: String,
        @Header("Authorization") authHeader: String
    ): List<TrackableObjectStub>

    @GET("trackable_object/{id}")
    suspend fun getTrackableDetails(
        @Path("id") id: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userId: String,
        @Header("Authorization") authHeader: String
    ): TrackableDetails

    @GET("tracker/{id}")
    suspend fun getTrackerDetails(
        @Path("id") id: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userId: String,
        @Header("Authorization") authHeader: String
    ): TrackerDetails

    @GET("device_hw_report/{id}/")
    suspend fun getHardwareReport(
        @Path("id") id: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userId: String,
        @Header("Authorization") authHeader: String
    ): HardwareReport

    @GET("device_pos_report/{id}")
    suspend fun getPositionReport(
        @Path("id") id: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userId: String,
        @Header("Authorization") authHeader: String
    ): PositionReport

    @GET("tracker/{id}/command/live_tracking/{action}")
    suspend fun setLiveTracking(
        @Path("id") id: String,
        @Path("action") action: String,
        @Header("x-tractive-client") clientId: String,
        @Header("x-tractive-user") userId: String,
        @Header("Authorization") authHeader: String
    ): CommandResult
}
