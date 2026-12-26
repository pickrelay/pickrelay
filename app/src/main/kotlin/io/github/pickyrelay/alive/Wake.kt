package io.github.pickyrelay.alive

import android.content.Context
import android.os.PowerManager

/**
 * Keeps the phone's CPU awake for a short while, so a message or notification that just arrived can still be sent
 * to the server, even on a phone in deep sleep (screen off, not charging).
 * The lock is always taken with a time limit, so it is released by itself even if a release call is missed.
 */
object Wake {
    fun acquire(ctx: Context, tag: String, timeoutMs: Long): PowerManager.WakeLock? = runCatching {
        ctx.getSystemService(PowerManager::class.java)
            ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "pickyrelay:$tag")
            ?.apply {
                setReferenceCounted(false)
                acquire(timeoutMs)
            }
    }.getOrNull()

    fun release(lock: PowerManager.WakeLock?) {
        runCatching { if (lock?.isHeld == true) lock.release() }
    }
}
