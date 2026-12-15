package com.fjun.ssidnotifier.delivery

import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

/** When to try a failed request again, and when to give up. */
object RetryPolicy {
    private val delays = listOf(15.seconds, 30.seconds, 1.minutes, 2.minutes, 5.minutes, 10.minutes)
    private val maxDelay = 15.minutes

    /** How long after the connection a request is still worth sending. */
    val giveUpAfter: Duration = 24.hours

    /** The delay after the [attempts]th failed attempt (counting from 1). */
    fun delayAfter(attempts: Int): Duration = delays.getOrElse(attempts - 1) { maxDelay }

    /** When to try next after [attempts] failed attempts, or null to give up. */
    fun nextAttemptAt(createdAt: Long, attempts: Int, now: Long): Long? {
        val next = now + delayAfter(attempts).inWholeMilliseconds
        return if (next - createdAt > giveUpAfter.inWholeMilliseconds) null else next
    }
}
