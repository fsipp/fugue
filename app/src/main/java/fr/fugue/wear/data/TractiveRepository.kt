package fr.fugue.wear.data

import fr.fugue.wear.data.models.*
import kotlinx.serialization.json.Json
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.HttpException
import retrofit2.Retrofit
import retrofit2.converter.kotlinx.serialization.asConverterFactory
import java.util.concurrent.TimeUnit

/**
 * Repository handling all Tractive API interactions.
 * Mirrors the endpoints used by zhulik/aiotractive.
 */
/**
 * Json configuration shared by the repository and its tests.
 * encodeDefaults is required: without it, fields equal to their default
 * value (like grant_type="tractive") are omitted from request JSON, and the
 * Tractive API answers HTTP 400 "error in the request (grant_type)".
 */
internal val tractiveJson = Json {
    ignoreUnknownKeys = true
    coerceInputValues = true
    isLenient = true
    encodeDefaults = true
}

class TractiveRepository(private val authManager: AuthManager) {

    companion object {
        private const val BASE_URL = "https://graph.tractive.com/4/"
        private const val CLIENT_ID = "625e533dc3c3b41c28a669f0"
    }

    private val json = tractiveJson

    private val okHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        .addInterceptor(HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        })
        .build()

    private val api: TractiveApiService = Retrofit.Builder()
        .baseUrl(BASE_URL)
        .client(okHttpClient)
        .addConverterFactory(json.asConverterFactory("application/json".toMediaType()))
        .build()
        .create(TractiveApiService::class.java)

    private var cachedToken: AuthManager.Token? = null

    /**
     * Runs an API call, converting HttpException into an exception whose
     * message names the endpoint and includes the API's error body (which
     * explains the failure). Never includes request credentials.
     */
    private suspend fun <T> apiCall(block: suspend () -> T): T = try {
        block()
    } catch (e: HttpException) {
        val path = e.response()?.raw()?.request?.url?.encodedPath ?: ""
        val body = try {
            e.response()?.errorBody()?.string()?.take(300)
        } catch (ex: Exception) {
            null
        }
        val detail = if (!body.isNullOrBlank()) ": $body" else ""
        throw IllegalStateException("HTTP ${e.code()} $path$detail", e)
    }

    /**
     * Authenticates with email/password and caches the token.
     * Returns the token on success, throws on failure.
     */
    suspend fun authenticate(email: String, password: String): AuthManager.Token {
        val response = apiCall {
            api.authenticate(
                clientId = CLIENT_ID,
                request = AuthRequest(platformEmail = email, platformToken = password)
            )
        }
        val token = AuthManager.Token(
            userId = response.userId,
            accessToken = response.accessToken,
            expiresAt = response.expiresAt
        )
        authManager.saveToken(token.userId, token.accessToken, token.expiresAt)
        authManager.saveCredentials(email, password)
        cachedToken = token
        return token
    }

    /**
     * Returns a valid token, re-authenticating if needed.
     */
    private suspend fun getValidToken(): AuthManager.Token {
        cachedToken?.let {
            if (authManager.isTokenValid(it)) return it
        }
        authManager.getToken()?.let {
            if (authManager.isTokenValid(it)) {
                cachedToken = it
                return it
            }
        }
        // Re-authenticate with stored credentials
        val creds = authManager.getCredentials()
            ?: throw IllegalStateException("No credentials stored")
        return authenticate(creds.email, creds.password)
    }

    private suspend fun authHeaders(): Triple<String, String, String> {
        val token = getValidToken()
        return Triple(token.userId, token.userId, "Bearer ${token.accessToken}")
    }

    /**
     * Fetches all pets (trackable objects) with an assigned tracker.
     */
    suspend fun getPets(): List<Pet> {
        val token = getValidToken()
        val stubs = apiCall {
            api.getTrackableObjects(
                userId = token.userId,
                clientId = CLIENT_ID,
                userIdHeader = token.userId,
                authHeader = "Bearer ${token.accessToken}"
            )
        }
        val pets = mutableListOf<Pet>()
        for (stub in stubs) {
            try {
                val details = api.getTrackableDetails(
                    id = stub.id,
                    clientId = CLIENT_ID,
                    userId = token.userId,
                    authHeader = "Bearer ${token.accessToken}"
                )
                val trackerId = details.deviceId ?: continue
                val name = details.details?.name ?: "Unknown"
                pets.add(Pet(petId = stub.id, trackerId = trackerId, name = name))
            } catch (e: Exception) {
                // Skip trackables that fail (shared trackers, etc.)
            }
        }
        return pets
    }

    /**
     * Fetches the current position and state of a tracker.
     */
    suspend fun getTrackerState(trackerId: String): TrackerState {
        val token = getValidToken()
        val bearer = "Bearer ${token.accessToken}"

        val posReport = try {
            api.getPositionReport(trackerId, CLIENT_ID, token.userId, bearer)
        } catch (e: Exception) {
            null
        }

        val hwReport = try {
            api.getHardwareReport(trackerId, CLIENT_ID, token.userId, bearer)
        } catch (e: Exception) {
            null
        }

        return TrackerState(
            latitude = posReport?.latitude,
            longitude = posReport?.longitude,
            accuracy = posReport?.posUncertainty,
            batteryLevel = hwReport?.batteryLevel,
            sensorUsed = posReport?.sensorUsed,
            lastUpdate = System.currentTimeMillis()
        )
    }

    /**
     * Enables or disables live tracking mode on the tracker.
     */
    suspend fun setLiveTracking(trackerId: String, enabled: Boolean): Boolean {
        val token = getValidToken()
        val result = apiCall {
            api.setLiveTracking(
                id = trackerId,
                action = if (enabled) "on" else "off",
                clientId = CLIENT_ID,
                userId = token.userId,
                authHeader = "Bearer ${token.accessToken}"
            )
        }
        return result.pending || result.result == "ok"
    }
}
