package com.fjun.ssidnotifier.delivery

import android.net.Network
import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.RequestSpec
import com.fjun.ssidnotifier.describe
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.job
import kotlinx.coroutines.withContext
import okhttp3.Dns
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.TimeUnit

data class SendResult(
    val httpCode: Int?,
    val error: String?,
    val durationMs: Long,
    val responseSnippet: String?,
) {
    val success: Boolean get() = httpCode != null && httpCode in 200..299

    /** "HTTP 200" or the error, for logs. */
    val summary: String
        get() = when {
            httpCode != null && success -> "HTTP $httpCode"
            httpCode != null -> "HTTP $httpCode" + (responseSnippet?.let { ": ${it.take(120)}" } ?: "")
            else -> error ?: "unknown error"
        }
}

class HttpSender(
    private val baseClient: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(15, TimeUnit.SECONDS)
        .writeTimeout(15, TimeUnit.SECONDS)
        // The whole call, including redirects: keeps every send well inside a receiver's time.
        .callTimeout(CALL_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .retryOnConnectionFailure(false)
        .build(),
) {
    /**
     * Sends [spec], over [network] when given (so it goes out on that Wi-Fi rather than mobile
     * data), otherwise over the default network. Never throws for request failures.
     */
    suspend fun send(spec: RequestSpec, network: Network?): SendResult {
        val start = System.nanoTime()
        fun elapsedMs() = (System.nanoTime() - start) / 1_000_000
        val request = try {
            buildRequest(spec)
        } catch (e: IllegalArgumentException) {
            return SendResult(null, "Invalid request: ${e.message}", 0, null)
        }
        val client = if (network == null) {
            baseClient
        } else {
            baseClient.newBuilder()
                .socketFactory(network.socketFactory)
                .dns(Dns { host -> network.getAllByName(host).toList() })
                .build()
        }
        val call = client.newCall(request)
        return withContext(Dispatchers.IO) {
            // Abort the socket when the caller is cancelled (e.g. a job stopped by the system).
            val cancelHandle = coroutineContext.job.invokeOnCompletion { cause ->
                if (cause is CancellationException) call.cancel()
            }
            try {
                call.execute().use { response ->
                    val snippet = response.peekBody(SNIPPET_BYTES).string().trim().ifEmpty { null }
                    SendResult(response.code, null, elapsedMs(), snippet)
                }
            } catch (e: Exception) {
                // IOException for network errors; SecurityException when a permission (such as
                // local network access) is missing.
                SendResult(null, e.describe(), elapsedMs(), null)
            } finally {
                cancelHandle.dispose()
            }
        }
    }

    companion object {
        const val CALL_TIMEOUT_MS = 20_000L

        /**
         * Whether [error] means Android refused to bind the socket to the requested network,
         * e.g. "Binding socket to network 171 failed: EPERM", as happens under a VPN that
         * doesn't allow bypassing.
         */
        fun isBindRefused(error: String?): Boolean =
            error != null && error.contains("Binding socket to network", ignoreCase = true)
        private const val SNIPPET_BYTES = 500L

        private val TEXT = "text/plain; charset=utf-8".toMediaType()
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** Builds the OkHttp request. Throws IllegalArgumentException for an invalid URL or header. */
        fun buildRequest(spec: RequestSpec): Request {
            val builder = Request.Builder().url(spec.url.trim())
            val headers = spec.headers.filter { it.name.isNotBlank() }
            for (header in headers) {
                builder.addHeader(header.name.trim(), header.value)
            }
            val customContentType = headers.any { it.name.trim().equals("Content-Type", ignoreCase = true) }
            builder.method(spec.method.name, body(spec, customContentType))
            return builder.build()
        }

        private fun body(spec: RequestSpec, customContentType: Boolean): RequestBody? {
            if (!spec.method.allowsBody) return null
            // A media type on the body would replace the user's own Content-Type header.
            return when (spec.bodyType) {
                BodyType.NONE -> ByteArray(0).toRequestBody(null)
                BodyType.TEXT -> spec.body.toRequestBody(if (customContentType) null else TEXT)
                BodyType.JSON -> spec.body.toRequestBody(if (customContentType) null else JSON)
            }
        }
    }
}
