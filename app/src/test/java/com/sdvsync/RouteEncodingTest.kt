package com.sdvsync

import java.net.URLDecoder
import java.nio.charset.StandardCharsets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class RouteEncodingTest {
    @Test
    fun `encodeRouteArg safely encodes special path characters without losing round-trip fidelity`() {
        val inputs = listOf(
            "My Farm #1_12345",
            "Author.Mod/Sub+Pack%20",
            "星露谷存档 2026"
        )

        for (raw in inputs) {
            val encoded = encodeRouteArg(raw)
            assertFalse(encoded.contains("/"))
            assertFalse(encoded.contains(" "))
            assertFalse(encoded.contains("#"))
            val decoded = URLDecoder.decode(encoded, StandardCharsets.UTF_8.name())
            assertEquals(raw, decoded)
        }
    }
}
