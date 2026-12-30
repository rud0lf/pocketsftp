package com.rud0lf.pocketsftp.protocol.sftp

import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.security.Security

/**
 * Replaces Android's restricted built-in BC provider with the full BouncyCastle 1.87 provider
 * required by SSHJ 0.50.0 (Ed25519, ChaCha20-Poly1305, ML-KEM-768/X25519).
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
                initialized = true
            }
        }
    }
}
