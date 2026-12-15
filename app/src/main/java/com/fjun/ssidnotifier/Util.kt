package com.fjun.ssidnotifier

import android.content.Context
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

val Context.ssidNotifierApp: SsidNotifierApp
    get() = applicationContext as SsidNotifierApp

/** "UnknownHostException: example.com", for logs and history. */
fun Throwable.describe(): String = "${javaClass.simpleName}: ${message ?: "no message"}"

/** "15s", "2m", "1h 5m", for log messages. */
fun Duration.short(): String = toComponents { hours, minutes, seconds, _ ->
    when {
        hours > 0 -> if (minutes > 0) "${hours}h ${minutes}m" else "${hours}h"
        minutes > 0 -> if (seconds > 0) "${minutes}m ${seconds}s" else "${minutes}m"
        else -> "${seconds}s"
    }
}

/** A duration in milliseconds: "230 ms" below a second, otherwise as [short]. */
fun Long.msShort(): String = if (this < 1_000) "$this ms" else milliseconds.short()
