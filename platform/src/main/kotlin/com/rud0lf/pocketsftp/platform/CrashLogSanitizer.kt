package com.rud0lf.pocketsftp.platform

/**
 * Strips hosts, IP addresses, usernames, file paths, and filenames from crash messages
 * before any opt-in report could ever be sent (F019-R4, F019-A2).
 */
object CrashLogSanitizer {
    private val ipv4Regex = Regex("\\b\\d{1,3}(?:\\.\\d{1,3}){3}\\b")
    private val unixPathRegex = Regex("/[A-Za-z0-9._\\-/ ]+")
    private val userHostRegex = Regex("[A-Za-z0-9._-]+@[A-Za-z0-9._-]+")

    fun sanitize(raw: String, knownTokens: Collection<String> = emptyList()): String {
        var out = raw
        knownTokens
            .filter { it.length >= 2 }
            .forEach { token -> out = out.replace(token, "<redacted>", ignoreCase = true) }
        out = userHostRegex.replace(out, "<user>@<host>")
        out = ipv4Regex.replace(out, "<ip>")
        out = unixPathRegex.replace(out, "<path>")
        return out
    }
}
