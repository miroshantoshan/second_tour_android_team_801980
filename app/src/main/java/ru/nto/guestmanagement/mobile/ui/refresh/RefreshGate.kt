package ru.nto.guestmanagement.mobile.ui.refresh

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

class RefreshGate {
    private var current: Job? = null
    private var generation = 0L

    fun launch(scope: CoroutineScope, block: suspend () -> Unit): Job? {
        val job: Job
        synchronized(this) {
            if (current != null) return null
            val ticket = ++generation
            job = scope.launch(start = CoroutineStart.LAZY) {
                try {
                    block()
                } finally {
                    synchronized(this@RefreshGate) {
                        if (generation == ticket) current = null
                    }
                }
            }
            current = job
        }
        job.start()
        return job
    }

    fun cancel() {
        val job = synchronized(this) {
            generation++
            current.also { current = null }
        }
        job?.cancel()
    }
}
