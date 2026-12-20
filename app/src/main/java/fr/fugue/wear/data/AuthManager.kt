package fr.fugue.wear.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "fugue_prefs")

/**
 * Manages stored Tractive credentials and auth tokens using DataStore.
 */
class AuthManager(private val context: Context) {

    companion object {
        private val KEY_EMAIL = stringPreferencesKey("email")
        private val KEY_PASSWORD = stringPreferencesKey("password")
        private val KEY_USER_ID = stringPreferencesKey("user_id")
        private val KEY_ACCESS_TOKEN = stringPreferencesKey("access_token")
        private val KEY_TOKEN_EXPIRY = stringPreferencesKey("token_expiry")
        private val KEY_SELECTED_PET_ID = stringPreferencesKey("selected_pet_id")
        private val KEY_SELECTED_TRACKER_ID = stringPreferencesKey("selected_tracker_id")
        private val KEY_SELECTED_PET_NAME = stringPreferencesKey("selected_pet_name")
    }

    data class Credentials(val email: String, val password: String)
    data class Token(val userId: String, val accessToken: String, val expiresAt: Long)
    data class SelectedPet(val petId: String, val trackerId: String, val name: String)

    suspend fun saveCredentials(email: String, password: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_EMAIL] = email
            prefs[KEY_PASSWORD] = password
        }
    }

    suspend fun getCredentials(): Credentials? {
        val prefs = context.dataStore.data.first()
        val email = prefs[KEY_EMAIL] ?: return null
        val password = prefs[KEY_PASSWORD] ?: return null
        return Credentials(email, password)
    }

    suspend fun saveToken(userId: String, accessToken: String, expiresAt: Long) {
        context.dataStore.edit { prefs ->
            prefs[KEY_USER_ID] = userId
            prefs[KEY_ACCESS_TOKEN] = accessToken
            prefs[KEY_TOKEN_EXPIRY] = expiresAt.toString()
        }
    }

    suspend fun getToken(): Token? {
        val prefs = context.dataStore.data.first()
        val userId = prefs[KEY_USER_ID] ?: return null
        val token = prefs[KEY_ACCESS_TOKEN] ?: return null
        val expiry = prefs[KEY_TOKEN_EXPIRY]?.toLongOrNull() ?: 0L
        return Token(userId, token, expiry)
    }

    fun isTokenValid(token: Token): Boolean {
        // Consider the token expired 5 minutes before actual expiry
        return token.expiresAt > (System.currentTimeMillis() / 1000) + 300
    }

    suspend fun saveSelectedPet(petId: String, trackerId: String, name: String) {
        context.dataStore.edit { prefs ->
            prefs[KEY_SELECTED_PET_ID] = petId
            prefs[KEY_SELECTED_TRACKER_ID] = trackerId
            prefs[KEY_SELECTED_PET_NAME] = name
        }
    }

    suspend fun getSelectedPet(): SelectedPet? {
        val prefs = context.dataStore.data.first()
        val petId = prefs[KEY_SELECTED_PET_ID] ?: return null
        val trackerId = prefs[KEY_SELECTED_TRACKER_ID] ?: return null
        val name = prefs[KEY_SELECTED_PET_NAME] ?: "Pet"
        return SelectedPet(petId, trackerId, name)
    }

    suspend fun clearAll() {
        context.dataStore.edit { it.clear() }
    }

    val hasCredentials: Flow<Boolean> = context.dataStore.data.map { prefs ->
        prefs[KEY_EMAIL] != null && prefs[KEY_PASSWORD] != null
    }
}
