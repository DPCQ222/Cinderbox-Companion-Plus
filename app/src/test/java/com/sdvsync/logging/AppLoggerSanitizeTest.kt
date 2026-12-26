package com.sdvsync.logging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLoggerSanitizeTest {

    @Test
    fun `sanitize redacts credentials steam ids emails and long tokens`() {
        val raw =
            "Login attempt for user: farmerjoe with password=SuperSecret123, " +
                "apikey: abcd1234efgh, refreshToken=xyz999, steamId=76561198012345678, " +
                "email=player@example.com, jwt=ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789abcdef=="

        val sanitized = AppLogger.sanitize(raw)

        assertFalse(sanitized.contains("SuperSecret123"))
        assertFalse(sanitized.contains("abcd1234efgh"))
        assertFalse(sanitized.contains("xyz999"))
        assertFalse(sanitized.contains("76561198012345678"))
        assertFalse(sanitized.contains("player@example.com"))
        assertFalse(sanitized.contains("ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789abcdef"))
        assertTrue(sanitized.contains("fa***"))
        assertTrue(sanitized.contains("[STEAM_ID]"))
        assertTrue(sanitized.contains("[EMAIL]"))
        assertTrue(sanitized.contains("[TOKEN]"))
    }
}
