package com.sdvsync.mods

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModDownloadQueueTest {

    @Test
    fun `queue preserves FIFO order and deduplicates active and pending urls`() {
        val queue = ModDownloadQueue()
        val first = ModDownloadTask("https://cdn.example/mod1.zip", "Mod 1", "1", "nexus")
        val second = ModDownloadTask("https://cdn.example/mod2.zip", "Mod 2", "2", "nexus")
        val duplicateSecond = ModDownloadTask("https://cdn.example/mod2.zip", "Mod 2 Dup", "2", "nexus")

        assertTrue(queue.enqueue(first))
        assertTrue(queue.enqueue(second))
        assertFalse(queue.enqueue(duplicateSecond))
        assertEquals(2, queue.pendingCount())

        // Poll first -> now active, duplicate URL for active task must be rejected
        assertEquals(first, queue.pollNext())
        assertEquals(1, queue.pendingCount())
        assertFalse(queue.enqueue(first))

        // Poll second -> queue empty
        assertEquals(second, queue.pollNext())
        assertEquals(0, queue.pendingCount())
        assertNull(queue.pollNext())

        // Once queue is idle (currentTask is null), URL can be enqueued again
        assertTrue(queue.enqueue(first))
        queue.clear()
        assertEquals(0, queue.pendingCount())
    }
}
