package com.focuslock.app.service

import kotlin.collections.ArrayDeque

/**
 * Debounce + anti-loop protection.
 *  - at most one action per [minGapMs]
 *  - at most [maxActions] actions per [windowMs]; exceeding that trips a [cooldownMs] pause
 *  - [attempt] escalates (soft -> harder redirect) while the unwanted screen persists, and resets after quiet time
 */
class RedirectGuard(
    private val minGapMs: Long = 1200,
    private val maxActions: Int = 4,
    private val windowMs: Long = 10_000,
    private val cooldownMs: Long = 15_000,
    private val attemptResetMs: Long = 8_000,
) {
    enum class Result { GO, DEBOUNCED, COOLDOWN, TRIPPED }

    private val stamps = ArrayDeque<Long>()
    private var cooldownUntil = Long.MIN_VALUE
    private var lastAction = -1_000_000L
    var attempt = 0
        private set

    fun tryAcquire(now: Long): Result {
        if (now < cooldownUntil) return Result.COOLDOWN
        if (now - lastAction < minGapMs) return Result.DEBOUNCED
        while (stamps.isNotEmpty() && now - stamps.first() > windowMs) stamps.removeFirst()
        if (stamps.size >= maxActions) {
            cooldownUntil = now + cooldownMs
            stamps.clear()
            attempt = 0
            return Result.TRIPPED
        }
        if (now - lastAction > attemptResetMs) attempt = 0
        stamps.addLast(now)
        lastAction = now
        return Result.GO
    }

    fun bump() { attempt++ }
}
