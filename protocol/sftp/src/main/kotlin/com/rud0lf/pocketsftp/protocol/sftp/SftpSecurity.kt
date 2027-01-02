package com.rud0lf.pocketsftp.protocol.sftp

import net.schmizz.sshj.common.SecurityUtils
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

/**
 * Replaces Android's restricted built-in BC provider with the full BouncyCastle 1.87 provider
 * appended to the end of the JCA chain (Ed25519, ML-KEM-768/X25519, ChaCha20 fallback).
 *
 * Keeps SSHJ's securityProvider unset so JCA resolves AES-GCM / AES-CTR / SHA-256 through
 * Android's native hardware-accelerated Conscrypt/BoringSSL provider first.
 */
object SftpSecurity {
    @Volatile
    private var initialized = false

    fun ensureInitialized() {
        if (initialized) return
        synchronized(this) {
            if (!initialized) {
                Security.removeProvider(BouncyCastleProvider.PROVIDER_NAME)
                Security.addProvider(BouncyCastleProvider())
                SecurityUtils.setRegisterBouncyCastle(false)
                SecurityUtils.setSecurityProvider(null)
                initialized = true
            }
        }
    }
}
