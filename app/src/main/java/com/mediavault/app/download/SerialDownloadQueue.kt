package com.mediavault.app.download

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Single owner from selection through completion; policy waits are event-driven, never polled. */
internal class SerialDownloadQueue<T>(
    private val scope: CoroutineScope,
    private val id: (T) -> String,
    private val next: suspend (Set<String>) -> T?,
    /** true means retain queued state but wait for a policy/connectivity wake. */
    private val run: suspend (T) -> Boolean,
) {
    private val mutex = Mutex()
    private var owner: Job? = null
    private var ownerId: String? = null
    private val waiting = mutableSetOf<String>()
    private var policyGeneration = 0L

    suspend fun wake(policyChanged: Boolean = false) {
        mutex.withLock {
            if (policyChanged) {
                policyGeneration++
                waiting.clear()
            }
            if (owner != null) return
            val task = next(waiting.toSet()) ?: return
            val generation = policyGeneration
            var waitForPolicy = false
            val job = scope.launch(start = CoroutineStart.LAZY) {
                waitForPolicy = run(task)
            }
            // Completion also runs if cancellation wins before the coroutine body starts.
            job.invokeOnCompletion {
                scope.launch {
                    mutex.withLock {
                        if (owner === job) {
                            if (waitForPolicy && generation == policyGeneration) waiting.add(id(task))
                            owner = null
                            ownerId = null
                        }
                    }
                    wake()
                }
            }
            owner = job
            ownerId = id(task)
            job.start()
        }
    }

    /** Persist PAUSED/CANCELLED before calling: completion must not reselect the old row. */
    suspend fun cancel(taskId: String) {
        mutex.withLock {
            waiting.remove(taskId)
            if (ownerId == taskId) owner?.cancel()
        }
    }
}
