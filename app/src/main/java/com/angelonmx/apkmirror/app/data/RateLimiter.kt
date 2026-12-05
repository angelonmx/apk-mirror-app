package com.angelonmx.apkmirror.app.data

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** One request at a time, at least [minIntervalMs] between request starts (robots.txt Crawl-delay: 3). */
class RateLimiter(
    private val minIntervalMs: Long = 3000,
    private val now: () -> Long = System::currentTimeMillis,
    private val sleep: suspend (Long) -> Unit = { delay(it) },
) {
    private val mutex = Mutex()
    private var last = 0L
    private var started = false

    suspend fun <T> run(block: suspend () -> T): T = mutex.withLock {
        if (started) {
            val wait = last + minIntervalMs - now()
            if (wait > 0) sleep(wait)
        }
        started = true
        last = now()
        try { block() } finally { last = now() }
    }
}
