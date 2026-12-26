package io.github.pickyrelay.send

/**
 * How long to wait before sending again after a failed send: 30 s at first, doubled after each further failure,
 * at most 1 hour. A positive Retry-After from the server is used instead, kept between 30 s and 1 hour.
 */
object Retry {
    const val BASE_MS = 30_000L
    const val MAX_MS = 60L * 60 * 1000

    fun delayMs(failures: Int, retryAfterSec: Long?): Long {
        if (retryAfterSec != null && retryAfterSec > 0) return (retryAfterSec * 1000).coerceIn(BASE_MS, MAX_MS)
        val shift = (failures - 1).coerceIn(0, 7)
        return (BASE_MS shl shift).coerceAtMost(MAX_MS)
    }
}
