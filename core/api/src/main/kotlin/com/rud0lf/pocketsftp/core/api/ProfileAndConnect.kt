package com.rud0lf.pocketsftp.core.api

import kotlinx.coroutines.flow.Flow

public enum class AuthKind {
    PASSWORD,
    PUBLIC_KEY,
}

public data class ServerProfile(
    public val id: ProfileId = ProfileId(0L),
    public val label: String,
    public val protocol: ProtocolId = ProtocolId("sftp"),
    public val host: String,
    public val port: Int = 22,
    public val username: String,
    public val authKind: AuthKind = AuthKind.PASSWORD,
    public val passwordSecretId: SecretId? = null,
    public val privateKeySecretId: SecretId? = null,
    public val startFolder: String? = null,
    public val rememberPassword: Boolean = true,
)

public enum class ProfileFieldError {
    HOST_REQUIRED,
    USERNAME_REQUIRED,
    PASSWORD_REQUIRED,
    PORT_OUT_OF_RANGE,
}

public object ProfileValidator {
    public fun validate(
        host: String,
        portText: String,
        username: String,
        password: String,
        requirePassword: Boolean = true,
    ): Set<ProfileFieldError> {
        val errors = LinkedHashSet<ProfileFieldError>()
        if (host.isBlank()) errors += ProfileFieldError.HOST_REQUIRED
        if (username.isBlank()) errors += ProfileFieldError.USERNAME_REQUIRED
        if (requirePassword && password.isEmpty()) errors += ProfileFieldError.PASSWORD_REQUIRED
        val port = portText.trim().toIntOrNull()
        if (port == null || port !in 1..65535) errors += ProfileFieldError.PORT_OUT_OF_RANGE
        return errors
    }
}

public interface ProfileRepository {
    public val profiles: Flow<List<ServerProfile>>
    public suspend fun getPrimary(): ServerProfile?
    public suspend fun save(profile: ServerProfile): ProfileId
    public suspend fun delete(id: ProfileId)
}

public interface ServerIdentityStore {
    public suspend fun get(host: String, port: Int): ServerIdentity?
    public suspend fun save(identity: ServerIdentity)
    public suspend fun delete(host: String, port: Int)
}

public data class ConnectionDraft(
    public val existingId: ProfileId? = null,
    public val label: String,
    public val host: String,
    public val port: Int,
    public val username: String,
    public val password: String,
    public val rememberPassword: Boolean,
)

public sealed interface ConnectionAttemptResult {
    public data class Connected(
        public val profileId: ProfileId,
        public val authKind: AuthKind,
        public val canSetupKey: Boolean,
    ) : ConnectionAttemptResult

    public data class NeedsTrust(public val identity: ServerIdentity) : ConnectionAttemptResult

    public data class IdentityChanged(
        public val expectedFingerprint: String,
        public val received: ServerIdentity,
    ) : ConnectionAttemptResult

    public data class Failed(public val error: AppError) : ConnectionAttemptResult
}

public sealed interface KeySetupOutcome {
    public data object Success : KeySetupOutcome
    public data class Failure(public val error: AppError, public val message: String) : KeySetupOutcome
}

/**
 * Decouples :feature:connect from :data, :protocol:sftp, and :platform.
 * Concrete implementation is wired in :app.
 */
public interface ConnectGateway {
    public val permissionStatus: PermissionStatus
    public fun localNetworkPermissionAction(): PermissionAction
    public suspend fun loadPrimaryProfile(): ServerProfile?
    public suspend fun loadSavedPassword(id: SecretId): String?
    public suspend fun testAndConnect(
        draft: ConnectionDraft,
        trustIdentity: ServerIdentity? = null,
        replacingChangedKey: Boolean = false,
    ): ConnectionAttemptResult
    public suspend fun setupKeyLogin(draft: ConnectionDraft): KeySetupOutcome
    public suspend fun removeProfile(id: ProfileId)
}
