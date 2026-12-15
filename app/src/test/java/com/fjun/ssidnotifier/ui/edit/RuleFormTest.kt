package com.fjun.ssidnotifier.ui.edit

import com.fjun.ssidnotifier.data.BodyType
import com.fjun.ssidnotifier.data.HttpMethod
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleFormTest {
    private val valid = RuleForm(
        ssid = "Home",
        url = "https://example.com/api/webhook/abc",
        bodyType = BodyType.JSON,
        body = """{"state":"home"}""",
    )

    @Test
    fun validFormIsValid() {
        assertTrue(valid.isValid)
    }

    @Test
    fun ssidIsRequiredAndAtMost32Bytes() {
        assertNotNull(valid.copy(ssid = " ").ssidError)
        assertNull(valid.copy(ssid = "a".repeat(32)).ssidError)
        assertNotNull(valid.copy(ssid = "a".repeat(33)).ssidError)
        // 11 three-byte characters = 33 bytes.
        assertNotNull(valid.copy(ssid = "€".repeat(11)).ssidError)
    }

    @Test
    fun urlMustBeHttpOrHttps() {
        assertNotNull(valid.copy(url = "https://").urlError)
        assertNotNull(valid.copy(url = "ftp://example.com").urlError)
        assertNull(valid.copy(url = "http://192.168.1.10:8123/x").urlError)
        assertTrue(valid.copy(url = "http://192.168.1.10:8123/x").isCleartext)
    }

    @Test
    fun jsonIsCheckedOnlyWhenSent() {
        assertNotNull(valid.copy(body = "{oops").bodyError)
        assertNull(valid.copy(body = "{oops", method = HttpMethod.GET).bodyError)
        assertNull(valid.copy(body = "{oops", bodyType = BodyType.TEXT).bodyError)
        assertNotNull(valid.copy(body = "").bodyError)
    }

    @Test
    fun headerValidation() {
        assertNull(valid.headerError(HeaderRow(1, "", "")))
        assertNotNull(valid.headerError(HeaderRow(1, "", "value")))
        assertNotNull(valid.headerError(HeaderRow(1, "Bad Name", "x")))
        assertNull(valid.headerError(HeaderRow(1, "Authorization", "Bearer x")))
    }

    @Test
    fun toRequestDropsEmptyHeadersAndBodyForGet() {
        val form = valid.copy(
            method = HttpMethod.GET,
            url = " https://example.com/x ",
            headers = listOf(HeaderRow(1, " X-Token ", "secret"), HeaderRow(2, "", "")),
        )
        val request = form.toRequest()
        assertEquals("https://example.com/x", request.url)
        assertEquals(1, request.headers.size)
        assertEquals("X-Token", request.headers.single().name)
        assertEquals(BodyType.NONE, request.bodyType)
        assertEquals("", request.body)
    }

    @Test
    fun roundTripsThroughRule() {
        val form = valid.copy(name = "Arrive", headers = listOf(HeaderRow(0, "A", "b")))
        val back = RuleForm.from(form.toRule(id = 5))
        assertEquals(form.copy(headers = listOf(HeaderRow(0, "A", "b"))), back)
    }

    @Test
    fun formatsJson() {
        assertEquals("{\n    \"a\": 1\n}", RuleForm.formatJson("""{"a":1}"""))
        assertFalse(RuleForm.formatJson("{") != null)
    }
}
