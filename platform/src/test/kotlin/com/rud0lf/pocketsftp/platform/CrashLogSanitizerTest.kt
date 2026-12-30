package com.rud0lf.pocketsftp.platform

import org.junit.Assert.assertFalse
import org.junit.Test

class CrashLogSanitizerTest {
    @Test
    fun stripsHostsUsernamesPathsAndFileNames() {
        val raw = "Failed uploading /home/alex/secret_tax_2026.pdf for alex@192.168.1.20 on 192.168.1.20"
        val cleaned = CrashLogSanitizer.sanitize(raw, knownTokens = listOf("alex", "secret_tax_2026.pdf"))
        assertFalse(cleaned.contains("192.168.1.20"))
        assertFalse(cleaned.contains("alex"))
        assertFalse(cleaned.contains("secret_tax_2026.pdf"))
        assertFalse(cleaned.contains("/home/"))
    }
}
