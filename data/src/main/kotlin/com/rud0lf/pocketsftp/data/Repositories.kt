package com.rud0lf.pocketsftp.data

import com.rud0lf.pocketsftp.core.api.AuthKind
import com.rud0lf.pocketsftp.core.api.CredentialStore
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.ProfileRepository
import com.rud0lf.pocketsftp.core.api.ProtocolId
import com.rud0lf.pocketsftp.core.api.Secret
import com.rud0lf.pocketsftp.core.api.SecretId
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import com.rud0lf.pocketsftp.core.api.ServerIdentityStore
import com.rud0lf.pocketsftp.core.api.ServerProfile
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.UUID

class RoomCredentialStore(
    private val dao: SecretDao,
    private val cipher: ByteCipher,
) : CredentialStore {
    override suspend fun put(secret: Secret): SecretId {
        val raw = secret.copyBytes()
        return try {
            val encrypted = cipher.encrypt(raw)
            val id = UUID.randomUUID().toString()
            dao.upsert(
                SecretEntity(
                    id = id,
                    kind = "generic",
                    ciphertext = encrypted.ciphertext,
                    iv = encrypted.iv,
                    keyVersion = encrypted.keyVersion,
                )
            )
            SecretId(id)
        } finally {
            raw.fill(0)
        }
    }

    override suspend fun get(id: SecretId): Secret? {
        val row = dao.get(id.value) ?: return null
        val plaintext = cipher.decrypt(
            EncryptedPayload(ciphertext = row.ciphertext, iv = row.iv, keyVersion = row.keyVersion)
        ) ?: return null
        return Secret(plaintext)
    }

    override suspend fun delete(id: SecretId) {
        dao.delete(id.value)
    }
}

class RoomServerIdentityStore(
    private val dao: ServerIdentityDao,
) : ServerIdentityStore {
    override suspend fun get(host: String, port: Int): ServerIdentity? {
        val row = dao.get(host.lowercase(), port) ?: return null
        return ServerIdentity(
            host = row.host,
            port = row.port,
            algorithm = row.algorithm,
            publicKeyBytes = row.publicKeyBytes,
            sha256Fingerprint = row.sha256Fingerprint,
        )
    }

    override suspend fun save(identity: ServerIdentity) {
        dao.upsert(
            ServerIdentityEntity(
                host = identity.host.lowercase(),
                port = identity.port,
                algorithm = identity.algorithm,
                publicKeyBytes = identity.publicKeyBytes,
                sha256Fingerprint = identity.sha256Fingerprint,
                trustedAtEpochMs = System.currentTimeMillis(),
            )
        )
    }

    override suspend fun delete(host: String, port: Int) {
        dao.delete(host.lowercase(), port)
    }
}

class RoomProfileRepository(
    private val profileDao: ServerProfileDao,
    private val credentialStore: CredentialStore,
    private val identityStore: ServerIdentityStore,
) : ProfileRepository {
    override val profiles: Flow<List<ServerProfile>> =
        profileDao.observeAll().map { list -> list.map { it.toDomain() } }

    override suspend fun getPrimary(): ServerProfile? = profileDao.getFirst()?.toDomain()

    override suspend fun save(profile: ServerProfile): ProfileId {
        val id = profileDao.upsert(profile.toEntity())
        return ProfileId(id)
    }

    override suspend fun delete(id: ProfileId) {
        val existing = profileDao.getById(id.value)
        if (existing != null) {
            existing.passwordSecretId?.let { credentialStore.delete(SecretId(it)) }
            existing.privateKeySecretId?.let { credentialStore.delete(SecretId(it)) }
            identityStore.delete(existing.host, existing.port)
        }
        profileDao.deleteById(id.value)
    }

    private fun ServerProfileEntity.toDomain() = ServerProfile(
        id = ProfileId(id),
        label = label,
        protocol = ProtocolId(protocol),
        host = host,
        port = port,
        username = username,
        authKind = AuthKind.entries.firstOrNull { it.name == authKind } ?: AuthKind.PASSWORD,
        passwordSecretId = passwordSecretId?.let(::SecretId),
        privateKeySecretId = privateKeySecretId?.let(::SecretId),
        startFolder = startFolder,
        rememberPassword = rememberPassword,
    )

    private fun ServerProfile.toEntity() = ServerProfileEntity(
        id = id.value,
        label = label,
        protocol = protocol.value,
        host = host.trim(),
        port = port,
        username = username.trim(),
        authKind = authKind.name,
        passwordSecretId = passwordSecretId?.value,
        privateKeySecretId = privateKeySecretId?.value,
        startFolder = startFolder,
        rememberPassword = rememberPassword,
    )
}
