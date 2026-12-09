package com.uvitos.babenitor.esp32

/**
 * Decides whether an address belongs to the home network, so plain http:// never
 * leaves it. `network_security_config.xml` cannot express IP ranges, so this is
 * where "cleartext only on the LAN" is enforced.
 *
 * Accepted, with an optional `:port`:
 * - private IPv4 (10/8, 172.16/12, 192.168/16) and link-local IPv4 (169.254/16);
 * - `.local` names (mDNS), e.g. `babe-cam.local`;
 * - bracketed link-local (fe80::/10) or unique-local (fc00::/7) IPv6, as discovery reports them.
 *
 * Pure Kotlin and no DNS lookups, so it can be unit tested.
 */
object LocalHost {
    private val IPV4 = Regex("""(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})""")
    private val LABEL = Regex("""[a-z0-9]([a-z0-9-]{0,61}[a-z0-9])?""")
    private val IPV6_BRACKETED = Regex("""\[([0-9a-f:]+)(%[a-z0-9_]+)?]""")

    /**
     * Returns `host` or `host:port`, trimmed and lower-cased, if [input] is a
     * home-network address; null otherwise. A leading `http://` and trailing `/`
     * are tolerated, any other path or query is not.
     */
    fun normalize(input: String?): String? {
        val text = input?.trim()?.lowercase()?.removePrefix("http://")?.trimEnd('/') ?: return null
        if (text.isEmpty()) return null

        val (hostPart, port) = splitPort(text) ?: return null
        val host = ipv4(hostPart) ?: localName(hostPart) ?: ipv6(hostPart) ?: return null
        return if (port == null) host else "$host:$port"
    }

    fun isLocal(input: String?): Boolean = normalize(input) != null

    /** Splits `host[:port]`; null when the port is present but not 1–65535. */
    private fun splitPort(text: String): Pair<String, Int?>? {
        val colon = if (text.startsWith("[")) {
            val close = text.indexOf(']')
            if (close < 0) return null
            if (close == text.lastIndex) -1 else close + 1
        } else {
            text.lastIndexOf(':')
        }
        if (colon < 0) return text to null
        if (text.getOrNull(colon) != ':') return null
        val port = text.substring(colon + 1).takeIf { it.all(Char::isDigit) }?.toIntOrNull() ?: return null
        if (port !in 1..65_535) return null
        return text.substring(0, colon) to port
    }

    private fun ipv4(text: String): String? {
        val parts = IPV4.matchEntire(text)?.groupValues?.drop(1)?.map { it.toInt() } ?: return null
        if (parts.any { it > 255 }) return null
        val (a, b) = parts
        val private = a == 10 ||
            (a == 172 && b in 16..31) ||
            (a == 192 && b == 168) ||
            (a == 169 && b == 254)
        return if (private) parts.joinToString(".") else null
    }

    private fun localName(text: String): String? {
        if (!text.endsWith(".local")) return null
        val labels = text.removeSuffix(".local").split('.')
        return if (labels.all { LABEL.matches(it) }) text else null
    }

    private fun ipv6(text: String): String? {
        val match = IPV6_BRACKETED.matchEntire(text) ?: return null
        val address = match.groupValues[1]
        val firstGroup = address.substringBefore(':').padStart(4, '0')
        val linkLocal = firstGroup.startsWith("fe") && firstGroup[2] in "89ab"
        val uniqueLocal = firstGroup.startsWith("fc") || firstGroup.startsWith("fd")
        return if (linkLocal || uniqueLocal) text else null
    }
}
