package com.rud0lf.pocketsftp.protocol.sftp

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.AuthMethod
import com.rud0lf.pocketsftp.core.api.AuthSource
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.Endpoint
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.GeneratedKeyMaterial
import com.rud0lf.pocketsftp.core.api.IdentityVerifier
import com.rud0lf.pocketsftp.core.api.KeySetup
import com.rud0lf.pocketsftp.core.api.Prompt
import com.rud0lf.pocketsftp.core.api.ProtocolId
import com.rud0lf.pocketsftp.core.api.ProtocolProvider
import com.rud0lf.pocketsftp.core.api.RemoteSession
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import com.rud0lf.pocketsftp.core.api.Verdict
import com.hierynomus.sshj.transport.cipher.BlockCiphers
import com.hierynomus.sshj.transport.cipher.ChachaPolyCiphers
import com.hierynomus.sshj.transport.cipher.GcmCiphers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import net.schmizz.sshj.DefaultConfig
import net.schmizz.sshj.SSHClient
import net.schmizz.sshj.common.KeyType
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.sftp.Response
import net.schmizz.sshj.sftp.SFTPClient
import net.schmizz.sshj.sftp.SFTPException
import net.schmizz.sshj.transport.verification.HostKeyVerifier
import net.schmizz.sshj.userauth.keyprovider.KeyProvider
import net.schmizz.sshj.userauth.method.AuthKeyboardInteractive
import net.schmizz.sshj.userauth.method.ChallengeResponseProvider
import net.schmizz.sshj.userauth.password.Resource
import org.bouncycastle.jce.provider.BouncyCastleProvider
import java.io.ByteArrayOutputStream
import java.security.KeyFactory
import java.security.KeyPairGenerator
import java.security.PublicKey
import java.security.spec.PKCS8EncodedKeySpec
import java.util.EnumSet
import javax.net.SocketFactory

/**
 * SSHJ 0.50.0 + BouncyCastle 1.87 SFTP provider.
 *
 * - Supports Ubuntu 22.04 / 24.04 / 26.04 (including OpenSSH 10.2 mlkem768x25519-sha256).
 * - Blocks authentication completely before [IdentityVerifier] returns [Verdict.Trusted] (TOFU).
 * - Never auto-retries rejected credentials (fail2ban safety).
 */
class SftpProtocolProvider(
    private val socketFactoryProvider: () -> SocketFactory? = { null },
    private val connectTimeoutMs: Int = DEFAULT_TIMEOUT_MS,
) : ProtocolProvider {

    override val id: ProtocolId = ProtocolId("sftp")

    override suspend fun connect(
        endpoint: Endpoint,
        trust: IdentityVerifier,
        auth: AuthSource,
        preferredHostKeyAlgorithm: String?,
        timeoutMs: Int?,
    ): RemoteSession = withContext(Dispatchers.IO) {
        SftpSecurity.ensureInitialized()
        val client = buildClient(timeoutMs ?: connectTimeoutMs)
        var unknownIdentity: ServerIdentity? = null
        var changedExpected: String? = null
        var changedReceived: ServerIdentity? = null

        client.addHostKeyVerifier(object : HostKeyVerifier {
            override fun verify(hostname: String, port: Int, key: PublicKey): Boolean {
                val wireBlob = SshFingerprint.encodePublicKeyWireBlob(key)
                val received = ServerIdentity(
                    host = endpoint.host,
                    port = endpoint.port,
                    algorithm = KeyType.fromKey(key).toString(),
                    publicKeyBytes = wireBlob,
                    sha256Fingerprint = SshFingerprint.sha256FromWireBlob(wireBlob),
                )
                return when (val verdict = runBlocking { trust.verify(endpoint, received) }) {
                    Verdict.Trusted -> true
                    is Verdict.Unknown -> {
                        unknownIdentity = verdict.identity
                        false
                    }
                    is Verdict.Changed -> {
                        changedExpected = verdict.expectedFingerprint
                        changedReceived = verdict.received
                        false
                    }
                }
            }

            override fun findExistingAlgorithms(hostname: String, port: Int): List<String> =
                if (preferredHostKeyAlgorithm != null) listOf(preferredHostKeyAlgorithm) else emptyList()
        })

        try {
            client.connect(endpoint.host, endpoint.port)
        } catch (t: Throwable) {
            safeClose(client)
            val unknown = unknownIdentity
            val expected = changedExpected
            val received = changedReceived
            when {
                unknown != null -> throw SftpConnectionException(
                    error = AppError.Connection(ConnectionError.HOST_KEY_CHANGED, unknown.sha256Fingerprint),
                    unknownIdentity = unknown,
                    cause = t,
                )
                expected != null && received != null -> throw SftpConnectionException(
                    error = AppError.Connection(ConnectionError.HOST_KEY_CHANGED, received.sha256Fingerprint),
                    changedExpectedFingerprint = expected,
                    changedReceivedIdentity = received,
                    cause = t,
                )
                else -> throw SftpConnectionException(SshErrorMapper.map(t), cause = t)
            }
        }

        try {
            authenticate(client, auth)
        } catch (t: Throwable) {
            safeClose(client)
            throw SftpConnectionException(SshErrorMapper.map(t), cause = t)
        }

        // Send SSH keep-alive packets every 30s so idle sessions don't drop silently.
        runCatching { client.connection.keepAlive.keepAliveInterval = KEEP_ALIVE_SECONDS }

        val sftp = try {
            client.newSFTPClient()
        } catch (t: Throwable) {
            safeClose(client)
            throw SftpConnectionException(
                AppError.Connection(ConnectionError.SFTP_DISABLED, t.message),
                cause = t,
            )
        }

        val fsId = FsId("sftp:${endpoint.host}:${endpoint.port}")
        val files = SftpFileSystem(fsId, sftp)
        val keySetup = SshKeySetup(
            provider = this@SftpProtocolProvider,
            endpoint = endpoint,
            trust = trust,
            preferredHostKeyAlgorithm = preferredHostKeyAlgorithm,
            sftp = sftp,
            auth = auth,
        )
        SftpRemoteSession(client, sftp, files, keySetup)
    }

    private fun buildClient(timeoutMs: Int): SSHClient {
        val config = DefaultConfig()
        // Prefer hardware-accelerated AES-GCM (via Android Conscrypt) ahead of pure-Java ChaCha20.
        config.cipherFactories = listOf(
            GcmCiphers.AES128GCM(),
            GcmCiphers.AES256GCM(),
            BlockCiphers.AES128CTR(),
            BlockCiphers.AES192CTR(),
            BlockCiphers.AES256CTR(),
            ChachaPolyCiphers.CHACHA_POLY_OPENSSH(),
        )
        val client = SSHClient(config)
        client.connectTimeout = timeoutMs
        client.timeout = timeoutMs
        socketFactoryProvider()?.let { client.socketFactory = it }
        return client
    }

    private suspend fun authenticate(client: SSHClient, auth: AuthSource) {
        val usernameBytes = auth.answer(listOf(Prompt("username", echo = true)))
            .firstOrNull()
            ?: throw IllegalStateException("Username is required")
        val username = usernameBytes.copyBytes().toString(Charsets.UTF_8)
        usernameBytes.clear()

        val methods = auth.methods()
        var lastError: Throwable? = null

        for (method in methods) {
            when (method) {
                AuthMethod.PUBLIC_KEY -> {
                    val keySecret = auth.answer(listOf(Prompt("private_key", echo = false))).firstOrNull()
                        ?: continue
                    val pkcs8 = keySecret.copyBytes()
                    keySecret.clear()
                    try {
                        val provider = pkcs8ToKeyProvider(pkcs8)
                        client.authPublickey(username, provider)
                        if (client.isAuthenticated) return
                    } catch (t: Throwable) {
                        lastError = t
                    } finally {
                        pkcs8.fill(0)
                    }
                }
                AuthMethod.PASSWORD -> {
                    val pwSecret = auth.answer(listOf(Prompt("password", echo = false))).firstOrNull()
                        ?: continue
                    val pwBytes = pwSecret.copyBytes()
                    pwSecret.clear()
                    val pwChars = pwBytes.toString(Charsets.UTF_8).toCharArray()
                    pwBytes.fill(0)
                    try {
                        client.authPassword(username, pwChars)
                        if (client.isAuthenticated) return
                    } catch (t: Throwable) {
                        lastError = t
                    } finally {
                        pwChars.fill('\u0000')
                    }
                }
                AuthMethod.KEYBOARD_INTERACTIVE -> {
                    val pwSecret = auth.answer(listOf(Prompt("password", echo = false))).firstOrNull()
                        ?: continue
                    val pwBytes = pwSecret.copyBytes()
                    pwSecret.clear()
                    val pwChars = pwBytes.toString(Charsets.UTF_8).toCharArray()
                    pwBytes.fill(0)
                    try {
                        val responder = object : ChallengeResponseProvider {
                            override fun getSubmethods(): List<String> = emptyList()
                            override fun init(name: Resource<*>?, instruction: String?, languageTag: String?) {
                                // No-op for single password prompt.
                            }
                            override fun getResponse(prompt: String?, echo: Boolean): CharArray =
                                pwChars.copyOf()
                            override fun shouldRetry(): Boolean = false
                        }
                        client.auth(username, AuthKeyboardInteractive(responder))
                        if (client.isAuthenticated) return
                    } catch (t: Throwable) {
                        lastError = t
                    } finally {
                        pwChars.fill('\u0000')
                    }
                }
            }
        }

        if (lastError != null) throw lastError
        throw net.schmizz.sshj.userauth.UserAuthException("No authentication method succeeded")
    }

    private fun pkcs8ToKeyProvider(pkcs8: ByteArray): KeyProvider {
        val kf = KeyFactory.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME)
        val privateKey = kf.generatePrivate(PKCS8EncodedKeySpec(pkcs8))
        val publicKey = extractEd25519PublicKey(privateKey)
        return object : KeyProvider {
            override fun getPrivate() = privateKey
            override fun getPublic() = publicKey
            override fun getType() = KeyType.ED25519
        }
    }

    private fun extractEd25519PublicKey(privateKey: java.security.PrivateKey): PublicKey {
        val privParams = org.bouncycastle.crypto.util.PrivateKeyFactory.createKey(privateKey.encoded)
            as org.bouncycastle.crypto.params.Ed25519PrivateKeyParameters
        val pubParams = privParams.generatePublicKey()
        val spki = org.bouncycastle.crypto.util.SubjectPublicKeyInfoFactory.createSubjectPublicKeyInfo(pubParams)
        val kf = KeyFactory.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME)
        return kf.generatePublic(java.security.spec.X509EncodedKeySpec(spki.encoded))
    }

    private fun safeClose(client: SSHClient) {
        runCatching { client.disconnect() }
        runCatching { client.close() }
    }

    companion object {
        const val DEFAULT_TIMEOUT_MS = 15_000
        const val KEEP_ALIVE_SECONDS = 30
    }
}

private class SftpRemoteSession(
    private val client: SSHClient,
    private val sftp: SFTPClient,
    override val files: SftpFileSystem,
    override val keySetup: KeySetup,
) : RemoteSession {
    override val isAlive: Boolean
        get() = client.isConnected && client.isAuthenticated

    override fun close() {
        runCatching { sftp.close() }
        runCatching { client.disconnect() }
        runCatching { client.close() }
    }
}

private class SshKeySetup(
    private val provider: SftpProtocolProvider,
    private val endpoint: Endpoint,
    private val trust: IdentityVerifier,
    private val preferredHostKeyAlgorithm: String?,
    private val sftp: SFTPClient,
    private val auth: AuthSource,
) : KeySetup {
    override suspend fun generateInstallAndVerify(comment: String): Result<GeneratedKeyMaterial> =
        withContext(Dispatchers.IO) {
            var pkcs8: ByteArray? = null
            try {
                SftpSecurity.ensureInitialized()
                val kpg = KeyPairGenerator.getInstance("Ed25519", BouncyCastleProvider.PROVIDER_NAME)
                val kp = kpg.generateKeyPair()
                pkcs8 = kp.private.encoded
                val authorizedLine = SshFingerprint.toAuthorizedKeysLine(kp.public, comment)

                val home = sftp.canonicalize(".").trimEnd('/')
                val sshDir = "$home/.ssh"
                val authKeysPath = "$sshDir/authorized_keys"

                if (sftp.statExistence(sshDir) == null) {
                    sftp.mkdir(sshDir)
                }
                sftp.chmod(sshDir, 0x1C0) // 0700

                val existingBytes = readFileOrEmpty(authKeysPath)
                val mergedBytes = AuthorizedKeysMerger.merge(existingBytes, authorizedLine)
                writeBytes(authKeysPath, mergedBytes)
                sftp.chmod(authKeysPath, 0x180) // 0600

                // Verify key login on a separate connection before returning success (F005-R3).
                val usernameSecret = auth.answer(listOf(Prompt("username", echo = true))).firstOrNull()
                    ?: throw IllegalStateException("Username unavailable for key verification")
                val usernameCopy = usernameSecret.copyBytes()
                usernameSecret.clear()
                val keyCopy = pkcs8.copyOf()

                val verifyAuth = object : AuthSource {
                    override suspend fun methods(): List<AuthMethod> = listOf(AuthMethod.PUBLIC_KEY)
                    override suspend fun answer(prompts: List<Prompt>): List<com.rud0lf.pocketsftp.core.api.Secret> =
                        prompts.mapNotNull { p ->
                            when (p.text) {
                                "username" -> com.rud0lf.pocketsftp.core.api.Secret(usernameCopy.copyOf())
                                "private_key" -> com.rud0lf.pocketsftp.core.api.Secret(keyCopy.copyOf())
                                else -> null
                            }
                        }
                }
                try {
                    provider.connect(endpoint, trust, verifyAuth, preferredHostKeyAlgorithm).use {
                        // Connected and authenticated strictly with the new key.
                    }
                } finally {
                    usernameCopy.fill(0)
                    keyCopy.fill(0)
                }

                Result.success(GeneratedKeyMaterial(pkcs8, authorizedLine))
            } catch (t: Throwable) {
                pkcs8?.fill(0)
                Result.failure(t)
            }
        }

    private fun readFileOrEmpty(path: String): ByteArray {
        return try {
            val attrs = sftp.statExistence(path) ?: return ByteArray(0)
            if (attrs.size == 0L) return ByteArray(0)
            val rf = sftp.open(path, EnumSet.of(OpenMode.READ))
            rf.use { file ->
                val out = ByteArrayOutputStream()
                val buf = ByteArray(4096)
                var offset = 0L
                while (true) {
                    val read = file.read(offset, buf, 0, buf.size)
                    if (read <= 0) break
                    out.write(buf, 0, read)
                    offset += read
                }
                out.toByteArray()
            }
        } catch (e: SFTPException) {
            if (e.statusCode == Response.StatusCode.NO_SUCH_FILE) ByteArray(0) else throw e
        }
    }

    private fun writeBytes(path: String, data: ByteArray) {
        val rf = sftp.open(path, EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC))
        rf.use { file ->
            var offset = 0L
            while (offset < data.size) {
                val len = minOf(16 * 1024, data.size - offset.toInt())
                file.write(offset, data, offset.toInt(), len)
                offset += len
            }
        }
    }
}

class SftpConnectionException(
    val error: AppError.Connection,
    val unknownIdentity: ServerIdentity? = null,
    val changedExpectedFingerprint: String? = null,
    val changedReceivedIdentity: ServerIdentity? = null,
    cause: Throwable? = null,
) : RuntimeException(error.detail ?: error.reason.name, cause)
