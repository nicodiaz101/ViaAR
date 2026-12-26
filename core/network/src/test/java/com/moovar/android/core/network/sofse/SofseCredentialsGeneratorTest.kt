package com.moovar.android.core.network.sofse

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

class SofseCredentialsGeneratorTest {

    @Test
    fun generateCredentials_returnsValidNonEmptyCredentials() {
        val (username, password) = SofseCredentialsGenerator.generateCredentials()
        assertNotNull(username)
        assertNotNull(password)
        assertTrue(username.isNotEmpty())
        assertTrue(password.isNotEmpty())
        // Decoded username must end with "sofse"
        val decodedUsername = String(java.util.Base64.getDecoder().decode(username))
        assertTrue(decodedUsername.endsWith("sofse"))
    }

    @Test
    fun generateCredentials_usesArgentinaDateInsteadOfUtcAfter21Local() {
        // 2026-12-26T01:30:00Z is 2026-12-25 22:30 in Argentina (UTC-3)
        val clock = Clock.fixed(Instant.parse("2026-12-26T01:30:00Z"), ZoneOffset.UTC)
        val (username, _) = SofseCredentialsGenerator.generateCredentials(clock)
        val decodedUsername = String(java.util.Base64.getDecoder().decode(username))
        assertEquals("20261225sofse", decodedUsername)
    }
}
