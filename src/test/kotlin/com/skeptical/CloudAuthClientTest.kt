package com.skeptical

import com.skeptical.auth.CloudAuthClient
import com.skeptical.models.AuthResult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * End-to-end check of the hosted auth client. It only runs when SKEPTICAL_CLOUD_TEST_URL
 * points at a running auth server (for example `DATABASE_URL=memory:// node server.js`).
 */
class CloudAuthClientTest {
    @Test
    fun registerLoginSessionAndPasswordRoundTrip() {
        val base = System.getenv("SKEPTICAL_CLOUD_TEST_URL")?.trim().orEmpty()
        if (base.isEmpty()) return
        val client = CloudAuthClient(base)
        val email = "cloud_${System.currentTimeMillis()}@example.com"
        val reg = client.register(email, "Cloud Tester", "Passw0rd!23")
        assertTrue(reg.ok, reg.message)
        assertEquals(email, reg.email)
        assertEquals("Cloud Tester", reg.displayName)
        assertNotNull(reg.token)

        assertEquals(AuthResult.EMAIL_TAKEN, client.register(email.uppercase(), "Other", "Passw0rd!23").result)
        assertEquals(AuthResult.WEAK_PASSWORD, client.register("weak_${System.currentTimeMillis()}@example.com", "Weak", "short1").result)
        assertEquals(AuthResult.INVALID_CREDENTIALS, client.login(email, "WrongPass1").result)

        // Logout clears the saved token and revokes it on the server.
        client.logout()
        assertTrue(!client.me().ok)
        assertEquals(AuthResult.INVALID_CREDENTIALS, client.login(email, "wrongpass1").result)

        val login = client.login(email, "Passw0rd!23")
        assertTrue(login.ok, login.message)
        val me = client.me()
        assertTrue(me.ok, me.message)
        assertEquals(email, me.email)

        val profile = client.updateProfile("Cloud Tester 2")
        assertTrue(profile.ok, profile.message)
        assertEquals("Cloud Tester 2", profile.displayName)

        val changed = client.changePassword("Passw0rd!23", "NewPassw0rd!45")
        assertTrue(changed.ok, changed.message)
        assertTrue(!client.me().ok)
        assertTrue(client.login(email, "NewPassw0rd!45").ok)
        client.logout()
    }
}
