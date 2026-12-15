package com.fjun.ssidnotifier.data

import androidx.room.Embedded
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey
import androidx.room.Relation
import kotlinx.serialization.Serializable

enum class HttpMethod {
    GET, POST, PUT, PATCH, DELETE;

    /** OkHttp does not allow a body on GET. */
    val allowsBody: Boolean get() = this != GET
}

enum class BodyType { NONE, TEXT, JSON }

@Serializable
data class Header(val name: String, val value: String)

/** Everything needed to make one HTTP request. Rules hold one, and each delivery keeps a copy. */
@Serializable
data class RequestSpec(
    val method: HttpMethod,
    val url: String,
    val headers: List<Header> = emptyList(),
    val bodyType: BodyType = BodyType.NONE,
    val body: String = "",
)

/** "When the phone connects to [ssid], send [request]." */
@Entity(tableName = "rule", indices = [Index("ssid")])
data class Rule(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val ssid: String,
    val enabled: Boolean = true,
    @Embedded(prefix = "request_") val request: RequestSpec,
) {
    val displayName: String get() = name.ifBlank { ssid }
}

/**
 * One Wi-Fi connection that the app has handled. [networkKey] (boot count + network handle) is
 * unique, so a connection is handled once no matter how many triggers report it.
 */
@Entity(tableName = "connection", indices = [Index(value = ["networkKey"], unique = true)])
data class Connection(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val networkKey: String,
    val ssid: String,
    val bssid: String?,
    val validated: Boolean,
    val detectedAt: Long,
    val source: String,
)

enum class DeliveryStatus {
    /** Not delivered yet; will be tried at [Delivery.nextAttemptAt]. */
    PENDING,

    /** Delivered with a 2xx response. */
    SENT,

    /** Retried until the retry window ran out. */
    FAILED,

    /** A newer connection for the same rule replaced it before it was delivered. */
    SUPERSEDED,
}

/** One request to send for one connection and one rule, with its retry state. */
@Entity(
    tableName = "delivery",
    indices = [Index("status"), Index("ruleId"), Index("createdAt")],
)
data class Delivery(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val connectionId: Long?,
    val ruleId: Long,
    val ruleName: String,
    val ssid: String,
    /** The Wi-Fi network of the connection, so the request can be sent over it. */
    val bootCount: Int?,
    val networkHandle: Long?,
    val request: RequestSpec,
    val status: DeliveryStatus = DeliveryStatus.PENDING,
    val createdAt: Long,
    val attemptCount: Int = 0,
    val nextAttemptAt: Long,
    val lastError: String? = null,
    val finishedAt: Long? = null,
)

@Entity(
    tableName = "attempt",
    foreignKeys = [
        ForeignKey(
            entity = Delivery::class,
            parentColumns = ["id"],
            childColumns = ["deliveryId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
    indices = [Index("deliveryId")],
)
data class Attempt(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val deliveryId: Long,
    val startedAt: Long,
    val durationMs: Long,
    val httpCode: Int?,
    val error: String?,
    val responseSnippet: String?,
    /** Which network the request went out on, e.g. "Wi-Fi" or "default network". */
    val route: String,
    /** What started this attempt, e.g. "Wi-Fi monitor" or "Retry job". */
    val trigger: String,
) {
    val success: Boolean get() = httpCode != null && httpCode in 200..299
}

data class DeliveryWithAttempts(
    @Embedded val delivery: Delivery,
    @Relation(parentColumn = "id", entityColumn = "deliveryId")
    val attempts: List<Attempt>,
)

enum class LogLevel { INFO, WARN, ERROR }

enum class LogCategory {
    /** The app was started in the background (or opened) and what it saw. */
    WAKEUP,

    /** Requests being sent. */
    DELIVERY,

    /** Permissions, process deaths, jobs stopped by the system, settings. */
    SYSTEM,
}

@Entity(tableName = "log_event", indices = [Index("time")])
data class LogEvent(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val time: Long,
    val level: LogLevel,
    val category: LogCategory,
    val message: String,
)
