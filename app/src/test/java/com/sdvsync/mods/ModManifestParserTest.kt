package com.sdvsync.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ModManifestParserTest {
    private val parser = ModManifestParser()

    @Test
    fun `sanitizeJson strips BOM, line comments, block comments, and trailing commas`() {
        val raw = "\uFEFF{\n" +
            "  // leading line comment\n" +
            "  \"Name\": \"Example Mod\", // inline comment\n" +
            "  /* multi-line\n" +
            "     block comment */\n" +
            "  \"Description\": \"See https://smapi.io/mods for /* literal */ info\",\n" +
            "  \"UpdateKeys\": [\"Nexus:123\",],\n" +
            "}\n"

        val sanitized = parser.sanitizeJson(raw)

        assertFalse(sanitized.startsWith("\uFEFF"))
        assertFalse(sanitized.contains("leading line comment"))
        assertFalse(sanitized.contains("inline comment"))
        assertFalse(sanitized.contains("block comment"))
        assertTrue(sanitized.contains("https://smapi.io/mods for /* literal */ info"))
        assertFalse(sanitized.contains(",]"))
        assertFalse(sanitized.contains(",\n}"))
    }

    @Test
    fun `download queue preserves FIFO order and deduplicates active or queued URLs`() {
        val queue = ModDownloadQueue()
        val first = ModDownloadTask("https://cdn.example/a.zip", "Mod A", "1", "nexus")
        val second = ModDownloadTask("https://cdn.example/b.zip", "Mod B", "2", "nexus")

        assertTrue(queue.enqueue(first))
        assertFalse(queue.enqueue(first))
        assertTrue(queue.enqueue(second))
        assertEquals(2, queue.pendingCount())

        assertEquals(first, queue.pollNext())
        assertEquals(1, queue.pendingCount())
        assertFalse(queue.enqueue(first))

        assertEquals(second, queue.pollNext())
        assertEquals(0, queue.pendingCount())
        assertEquals(null, queue.pollNext())
    }
}
