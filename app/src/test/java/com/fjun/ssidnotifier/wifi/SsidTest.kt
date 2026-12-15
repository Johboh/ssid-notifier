package com.fjun.ssidnotifier.wifi

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SsidTest {
    @Test
    fun stripsQuotes() {
        assertEquals("Home", Ssid.normalize("\"Home\""))
    }

    @Test
    fun keepsInnerQuotesAndSpaces() {
        assertEquals("My \"fast\" net ", Ssid.normalize("\"My \"fast\" net \""))
    }

    @Test
    fun keepsHexSsidsWithoutQuotes() {
        assertEquals("e4b8ad", Ssid.normalize("e4b8ad"))
    }

    @Test
    fun hiddenOrEmptyIsNull() {
        assertNull(Ssid.normalize(null))
        assertNull(Ssid.normalize(""))
        assertNull(Ssid.normalize("\"\""))
        assertNull(Ssid.normalize("<unknown ssid>"))
    }
}
