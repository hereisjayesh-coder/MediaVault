package com.mediavault.app.download

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class SerialDownloadQueueTest {
    @Test fun `concurrent wakes reserve one owner before download starts`() = runTest {
        val rows = mutableListOf("a", "b")
        val started = mutableListOf<String>()
        val release = CompletableDeferred<Unit>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> started += task; release.await(); rows.remove(task); false })
        repeat(30) { launch { queue.wake() } }
        runCurrent()
        assertEquals(listOf("a"), started)
        release.complete(Unit)
        runCurrent()
        assertEquals(listOf("a", "b"), started)
    }

    @Test fun `wifi wait stays idle without spinning and permits next eligible item`() = runTest {
        val rows = mutableListOf("large", "small")
        val attempts = mutableListOf<String>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> attempts += task; if (task == "large") true else { rows.remove(task); false } })
        queue.wake(); runCurrent()
        repeat(20) { queue.wake() }; runCurrent()
        assertEquals(listOf("large", "small"), attempts)
        assertEquals(listOf("large"), rows)
    }

    @Test fun `connectivity wake retries waiting item exactly once`() = runTest {
        val rows = mutableListOf("a")
        var wifi = false
        var attempts = 0
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> attempts++; if (!wifi) true else { rows.remove(task); false } })
        queue.wake(); runCurrent()
        assertEquals(1, attempts)
        wifi = true
        repeat(10) { launch { queue.wake(policyChanged = true) } }
        runCurrent()
        assertEquals(2, attempts)
        assertTrue(rows.isEmpty())
    }

    @Test fun `connectivity change during evaluation cannot be lost`() = runTest {
        val rows = mutableListOf("a")
        val evaluated = CompletableDeferred<Unit>()
        var attempts = 0
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> attempts++; if (attempts == 1) { evaluated.await(); true }
                else { rows.remove(task); false } })
        queue.wake(); runCurrent()
        queue.wake(policyChanged = true)
        evaluated.complete(Unit); runCurrent()
        assertEquals(2, attempts)
    }

    @Test fun `cancelled owner releases reservation after durable removal`() = runTest {
        val rows = mutableListOf("a", "b")
        val started = mutableListOf<String>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> started += task; if (task == "a") CompletableDeferred<Unit>().await()
                rows.remove(task); false })
        queue.wake(); runCurrent()
        rows.remove("a") // Engine persists PAUSED/CANCELLED before cancel.
        queue.cancel("a"); runCurrent()
        assertEquals(listOf("a", "b"), started)
        assertTrue(rows.isEmpty())
    }

    @Test fun `stale cancel does not cancel newer owner`() = runTest {
        val rows = mutableListOf("b")
        val release = CompletableDeferred<Unit>()
        var finished = false
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> release.await(); finished = true; rows.remove(task); false })
        queue.wake(); runCurrent()
        queue.cancel("a"); runCurrent()
        assertFalse(finished)
        release.complete(Unit); runCurrent()
        assertTrue(finished)
    }

    @Test fun `reservation also covers suspending selection`() = runTest {
        val selected = CompletableDeferred<Unit>()
        var available = true
        var selections = 0
        var starts = 0
        val release = CompletableDeferred<Unit>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { _ -> selections++; selected.await(); if (available) "a" else null },
            { _ -> starts++; release.await(); available = false; false })
        repeat(10) { launch { queue.wake() } }; runCurrent()
        assertEquals(1, selections)
        selected.complete(Unit); runCurrent()
        assertEquals(1, starts)
        release.complete(Unit); runCurrent()
    }

    @Test fun `cancel before lazy body starts releases reservation`() = runTest {
        val rows = mutableListOf("a", "b")
        val started = mutableListOf<String>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task -> started += task; rows.remove(task); false })
        queue.wake()
        rows.remove("a")
        queue.cancel("a")
        runCurrent()
        assertEquals(listOf("b"), started)
    }

    @Test fun `handled failure advances to next row without retry loop`() = runTest {
        val rows = mutableListOf("bad", "good")
        val attempted = mutableListOf<String>()
        val queue = SerialDownloadQueue(this, { it: String -> it },
            { waiting -> rows.firstOrNull { it !in waiting } },
            { task ->
                attempted += task
                try { if (task == "bad") error("fixture failure") }
                catch (_: IllegalStateException) { /* Engine persists FAILED here. */ }
                rows.remove(task)
                false
            })
        queue.wake(); runCurrent()
        assertEquals(listOf("bad", "good"), attempted)
    }
}
