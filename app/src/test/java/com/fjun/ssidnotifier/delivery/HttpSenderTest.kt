package com.fjun.ssidnotifier.delivery

import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.Header
import com.fjun.ssidnotifier.data.HttpMethod
import com.fjun.ssidnotifier.data.RequestSpec
import kotlinx.coroutines.test.runTest
import mockwebserver3.MockResponse
import mockwebserver3.MockWebServer
import mockwebserver3.junit4.MockWebServerRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class HttpSenderTest {
    @get:Rule
    val serverRule = MockWebServerRule()
    private val server: MockWebServer get() = serverRule.server

    private val sender = HttpSender()

    private fun spec(
        method: HttpMethod = HttpMethod.POST,
        headers: List<Header> = emptyList(),
        bodyType: BodyType = BodyType.NONE,
        body: String = "",
    ) = RequestSpec(method, server.url("/hook").toString(), headers, bodyType, body)

    @Test
    fun sendsJsonBodyWithHeaders() = runTest {
        server.enqueue(MockResponse(code = 200, body = "ok"))
        val result = sender.send(
            spec(
                headers = listOf(Header("Authorization", "Bearer abc"), Header("X-Empty", "")),
                bodyType = BodyType.JSON,
                body = """{"state":"home"}""",
            ),
            network = null,
        )
        assertTrue(result.success)
        assertEquals("ok", result.responseSnippet)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals("/hook", recorded.url.encodedPath)
        assertEquals("Bearer abc", recorded.headers["Authorization"])
        assertEquals("application/json; charset=utf-8", recorded.headers["Content-Type"])
        assertEquals("""{"state":"home"}""", recorded.body?.utf8())
    }

    @Test
    fun customContentTypeIsKept() = runTest {
        server.enqueue(MockResponse(code = 204))
        sender.send(
            spec(
                method = HttpMethod.PUT,
                headers = listOf(Header("content-type", "application/x-custom")),
                bodyType = BodyType.TEXT,
                body = "hello",
            ),
            network = null,
        )
        val recorded = server.takeRequest()
        assertEquals("PUT", recorded.method)
        assertEquals("application/x-custom", recorded.headers["Content-Type"])
        assertEquals("hello", recorded.body?.utf8())
    }

    @Test
    fun plainTextBody() = runTest {
        server.enqueue(MockResponse(code = 200))
        sender.send(spec(bodyType = BodyType.TEXT, body = "home"), network = null)
        val recorded = server.takeRequest()
        assertEquals("text/plain; charset=utf-8", recorded.headers["Content-Type"])
        assertEquals("home", recorded.body?.utf8())
    }

    @Test
    fun getHasNoBody() = runTest {
        server.enqueue(MockResponse(code = 200))
        sender.send(spec(method = HttpMethod.GET, bodyType = BodyType.JSON, body = "{}"), network = null)
        val recorded = server.takeRequest()
        assertEquals("GET", recorded.method)
        assertEquals(0L, recorded.bodySize)
    }

    @Test
    fun postWithoutBodySendsEmptyBody() = runTest {
        server.enqueue(MockResponse(code = 200))
        sender.send(spec(bodyType = BodyType.NONE), network = null)
        val recorded = server.takeRequest()
        assertEquals("POST", recorded.method)
        assertEquals(0L, recorded.bodySize)
    }

    @Test
    fun serverErrorIsAFailureWithCodeAndBody() = runTest {
        server.enqueue(MockResponse(code = 500, body = "boom"))
        val result = sender.send(spec(), network = null)
        assertFalse(result.success)
        assertEquals(500, result.httpCode)
        assertEquals("HTTP 500: boom", result.summary)
    }

    @Test
    fun connectionFailureIsRecordedNotThrown() = runTest {
        val url = server.url("/hook").toString()
        server.close()
        val result = sender.send(RequestSpec(HttpMethod.POST, url), network = null)
        assertFalse(result.success)
        assertNull(result.httpCode)
        assertNotNull(result.error)
    }

    @Test
    fun invalidHeaderIsRecordedNotThrown() = runTest {
        val result = sender.send(spec(headers = listOf(Header("Bad Name", "x"))), network = null)
        assertFalse(result.success)
        assertTrue(result.error!!.startsWith("Invalid request"))
    }

    @Test
    fun recognizesRefusedNetworkBinding() {
        assertTrue(HttpSender.isBindRefused("SocketException: Binding socket to network 171 failed: EPERM (Operation not permitted)"))
        assertFalse(HttpSender.isBindRefused("SocketTimeoutException: failed to connect to /10.0.2.2"))
        assertFalse(HttpSender.isBindRefused(null))
    }
}
