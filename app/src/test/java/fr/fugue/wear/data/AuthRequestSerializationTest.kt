package fr.fugue.wear.data

import fr.fugue.wear.data.models.AuthRequest
import kotlinx.serialization.encodeToString
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Regression test for the HTTP 400 on sign-in: the Tractive API requires
 * grant_type in the auth request, and kotlinx-serialization omits fields
 * equal to their default value unless encodeDefaults is set.
 */
class AuthRequestSerializationTest {

    @Test
    fun `auth request always includes grant_type and credentials`() {
        val encoded = tractiveJson.encodeToString(
            AuthRequest(platformEmail = "user@example.com", platformToken = "secret")
        )
        assertTrue("grant_type missing from $encoded", encoded.contains("\"grant_type\":\"tractive\""))
        assertTrue("platform_email missing from $encoded", encoded.contains("\"platform_email\":\"user@example.com\""))
        assertTrue("platform_token missing from $encoded", encoded.contains("\"platform_token\":\"secret\""))
    }
}
