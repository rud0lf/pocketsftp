package com.rud0lf.pocketsftp.core.api

@JvmInline
public value class ProtocolId(public val value: String)

@JvmInline
public value class SecretId(public val value: String)

public class Secret(private val raw: ByteArray) {
    public fun copyBytes(): ByteArray = raw.copyOf()
    public fun clear(): Unit = raw.fill(0)
    public override fun toString(): String = "Secret(***)"
}

public data class Endpoint(
    public val host: String,
    public val port: Int = 22,
    public val protocol: ProtocolId = ProtocolId("sftp"),
)

public data class ServerIdentity(
    public val host: String,
    public val port: Int,
    public val algorithm: String,
    public val publicKeyBytes: ByteArray,
    public val sha256Fingerprint: String,
) {
    public override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is ServerIdentity) return false
        return host == other.host &&
            port == other.port &&
            algorithm == other.algorithm &&
            publicKeyBytes.contentEquals(other.publicKeyBytes) &&
            sha256Fingerprint == other.sha256Fingerprint
    }

    public override fun hashCode(): Int {
        var result = host.hashCode()
        result = 31 * result + port
        result = 31 * result + algorithm.hashCode()
        result = 31 * result + publicKeyBytes.contentHashCode()
        result = 31 * result + sha256Fingerprint.hashCode()
        return result
    }
}

public sealed interface Verdict {
    public data object Trusted : Verdict
    public data class Unknown(public val identity: ServerIdentity) : Verdict
    public data class Changed(
        public val expectedFingerprint: String,
        public val received: ServerIdentity,
    ) : Verdict
}

public fun interface IdentityVerifier {
    public suspend fun verify(endpoint: Endpoint, identity: ServerIdentity): Verdict
}

public enum class AuthMethod {
    PASSWORD,
    KEYBOARD_INTERACTIVE,
    PUBLIC_KEY,
}

public data class Prompt(
    public val text: String,
    public val echo: Boolean,
)

public interface AuthSource {
    public suspend fun methods(): List<AuthMethod>
    public suspend fun answer(prompts: List<Prompt>): List<Secret>
}

public class GeneratedKeyMaterial(
    public val privateKeyPkcs8: ByteArray,
    public val publicKeyAuthorizedLine: String,
) {
    public fun clear(): Unit = privateKeyPkcs8.fill(0)
    public override fun toString(): String = "GeneratedKeyMaterial(***)"
}

public interface KeySetup {
    /**
     * Generates an Ed25519 key pair, safely installs the public key into ~/.ssh/authorized_keys,
     * tests key authentication on a separate connection, and returns the private key ONLY if
     * key login succeeded (F005-R1..R5).
     */
    public suspend fun generateInstallAndVerify(comment: String): Result<GeneratedKeyMaterial>
}

public interface RemoteSession : AutoCloseable {
    public val files: FileSystem
    public val keySetup: KeySetup?
    public val isAlive: Boolean get() = true
}

public enum class ReconnectReason {
    NO_SAVED_CREDENTIALS,
    LOGIN_REJECTED,
    HOST_KEY_CHANGED,
    LOCAL_NETWORK_DENIED,
    UNREACHABLE,
}

public class ReconnectRequiredException(
    public val reason: ReconnectReason,
    override val message: String,
    cause: Throwable? = null,
) : RuntimeException(message, cause)

public sealed interface ReconnectStatus {
    public data object Idle : ReconnectStatus
    public data class Reconnecting(
        public val label: String,
        public val attempt: Int,
        public val maxAttempts: Int,
    ) : ReconnectStatus
}

public interface ProtocolProvider {
    public val id: ProtocolId
    public suspend fun connect(
        endpoint: Endpoint,
        trust: IdentityVerifier,
        auth: AuthSource,
        preferredHostKeyAlgorithm: String? = null,
        timeoutMs: Int? = null,
    ): RemoteSession
}

public interface CredentialStore {
    public suspend fun put(secret: Secret): SecretId
    public suspend fun get(id: SecretId): Secret?
    public suspend fun delete(id: SecretId)
}
