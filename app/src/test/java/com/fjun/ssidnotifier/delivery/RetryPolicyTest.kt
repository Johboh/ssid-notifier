package com.fjun.ssidnotifier.delivery

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds

class RetryPolicyTest {
    @Test
    fun backsOffThenCapsAt15Minutes() {
        assertEquals(15.seconds, RetryPolicy.delayAfter(1))
        assertEquals(30.seconds, RetryPolicy.delayAfter(2))
        assertEquals(10.minutes, RetryPolicy.delayAfter(6))
        assertEquals(15.minutes, RetryPolicy.delayAfter(7))
        assertEquals(15.minutes, RetryPolicy.delayAfter(100))
    }

    @Test
    fun givesUpAfter24Hours() {
        val created = 1_000_000L
        val nearlyDay = created + 24.hours.inWholeMilliseconds - 20.minutes.inWholeMilliseconds
        assertEquals(nearlyDay + 15.minutes.inWholeMilliseconds, RetryPolicy.nextAttemptAt(created, 50, nearlyDay))
        val lateInDay = created + 24.hours.inWholeMilliseconds - 5.minutes.inWholeMilliseconds
        assertNull(RetryPolicy.nextAttemptAt(created, 50, lateInDay))
    }
}
