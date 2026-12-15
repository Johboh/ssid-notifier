package com.fjun.ssidnotifier.wifi

object Ssid {
    /** What Android reports when it hides the network name (WifiManager.UNKNOWN_SSID). */
    private const val UNKNOWN = "<unknown ssid>"

    /**
     * Android reports SSIDs in quotes ("MyNetwork") when they are valid UTF-8, and as bare hex
     * otherwise. Returns the name without quotes, or null when it's hidden or empty.
     */
    fun normalize(raw: String?): String? {
        if (raw.isNullOrEmpty() || raw == UNKNOWN) return null
        val name = if (raw.length >= 2 && raw.first() == '"' && raw.last() == '"') {
            raw.substring(1, raw.length - 1)
        } else {
            raw
        }
        return name.ifEmpty { null }
    }
}
