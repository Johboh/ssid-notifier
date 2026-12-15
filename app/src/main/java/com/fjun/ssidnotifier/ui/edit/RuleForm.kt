package com.fjun.ssidnotifier.ui.edit

import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.Header
import com.fjun.ssidnotifier.data.HttpMethod
import com.fjun.ssidnotifier.data.RequestSpec
import com.fjun.ssidnotifier.data.Rule
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import okhttp3.Headers
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull

/** A header row being edited. [key] keeps rows stable in the list while they're edited. */
data class HeaderRow(val key: Long, val name: String = "", val value: String = "")

/** The rule editor's state: what the user has typed, valid or not. */
data class RuleForm(
    val name: String = "",
    val ssid: String = "",
    val enabled: Boolean = true,
    val method: HttpMethod = HttpMethod.POST,
    val url: String = "https://",
    val headers: List<HeaderRow> = emptyList(),
    val bodyType: BodyType = BodyType.JSON,
    val body: String = "",
) {
    val ssidError: String?
        get() = when {
            ssid.isBlank() -> "Enter the Wi-Fi network name"
            ssid.toByteArray(Charsets.UTF_8).size > 32 -> "Wi-Fi names are at most 32 bytes"
            else -> null
        }

    val urlError: String?
        get() = if (url.trim().toHttpUrlOrNull() == null) "Enter a full http:// or https:// URL" else null

    /** Plain HTTP: anyone on the network can read the request, including any token. */
    val isCleartext: Boolean get() = url.trim().startsWith("http://", ignoreCase = true)

    fun headerError(row: HeaderRow): String? {
        if (row.name.isBlank()) return if (row.value.isNotBlank()) "Enter a header name" else null
        return try {
            Headers.headersOf(row.name.trim(), row.value)
            null
        } catch (e: IllegalArgumentException) {
            e.message ?: "Invalid header"
        }
    }

    val sendsBody: Boolean get() = method.allowsBody && bodyType != BodyType.NONE

    val bodyError: String?
        get() = if (sendsBody && bodyType == BodyType.JSON) jsonError(body) else null

    val isValid: Boolean
        get() = ssidError == null && requestValid

    /** Everything needed to send a test request (the SSID isn't). */
    val requestValid: Boolean
        get() = urlError == null && bodyError == null && headers.all { headerError(it) == null }

    val hasCustomContentType: Boolean
        get() = headers.any { it.name.trim().equals("Content-Type", ignoreCase = true) }

    fun toRequest() = RequestSpec(
        method = method,
        url = url.trim(),
        headers = headers.filter { it.name.isNotBlank() }.map { Header(it.name.trim(), it.value) },
        bodyType = if (method.allowsBody) bodyType else BodyType.NONE,
        body = if (sendsBody) body else "",
    )

    fun toRule(id: Long) = Rule(id = id, name = name.trim(), ssid = ssid.trim(), enabled = enabled, request = toRequest())

    companion object {
        private val prettyJson = Json { prettyPrint = true }

        fun from(rule: Rule) = RuleForm(
            name = rule.name,
            ssid = rule.ssid,
            enabled = rule.enabled,
            method = rule.request.method,
            url = rule.request.url,
            headers = rule.request.headers.mapIndexed { index, header ->
                HeaderRow(index.toLong(), header.name, header.value)
            },
            // Keep JSON preselected for methods without a body, in case the method is changed.
            bodyType = if (rule.request.method.allowsBody) rule.request.bodyType else BodyType.JSON,
            body = rule.request.body,
        )

        fun jsonError(text: String): String? {
            if (text.isBlank()) return "Enter JSON, or choose None"
            val error = runCatching { Json.parseToJsonElement(text) }.exceptionOrNull() ?: return null
            return "Invalid JSON: " + (error.message?.lineSequence()?.firstOrNull() ?: "")
        }

        /** The JSON indented, or null when it doesn't parse. */
        fun formatJson(text: String): String? = try {
            prettyJson.encodeToString(JsonElement.serializer(), Json.parseToJsonElement(text))
        } catch (e: SerializationException) {
            null
        }
    }
}
