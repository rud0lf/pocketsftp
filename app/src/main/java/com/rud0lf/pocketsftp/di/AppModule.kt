package com.rud0lf.pocketsftp.di

import android.content.Context
import com.rud0lf.pocketsftp.BuildConfig
import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.AuthKind
import com.rud0lf.pocketsftp.core.api.AuthMethod
import com.rud0lf.pocketsftp.core.api.AuthSource
import com.rud0lf.pocketsftp.core.api.BrowserGateway
import com.rud0lf.pocketsftp.core.api.BrowserSortField
import com.rud0lf.pocketsftp.core.api.Capability
import com.rud0lf.pocketsftp.core.api.ConnectGateway
import com.rud0lf.pocketsftp.core.api.ConnectionAttemptResult
import com.rud0lf.pocketsftp.core.api.ConnectionDraft
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.CredentialStore
import com.rud0lf.pocketsftp.core.api.Endpoint
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FolderViewOptions
import com.rud0lf.pocketsftp.core.api.IdentityVerifier
import com.rud0lf.pocketsftp.core.api.KeySetupOutcome
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PermissionAction
import com.rud0lf.pocketsftp.core.api.PermissionGateway
import com.rud0lf.pocketsftp.core.api.PermissionStatus
import com.rud0lf.pocketsftp.core.api.PhoneAccess
import com.rud0lf.pocketsftp.core.api.PhoneAccessMode
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.ProfileRepository
import com.rud0lf.pocketsftp.core.api.Prompt
import com.rud0lf.pocketsftp.core.api.ProtocolProvider
import com.rud0lf.pocketsftp.core.api.ReconnectReason
import com.rud0lf.pocketsftp.core.api.ReconnectRequiredException
import com.rud0lf.pocketsftp.core.api.ReconnectStatus
import com.rud0lf.pocketsftp.core.api.RemoteSession
import com.rud0lf.pocketsftp.core.api.Secret
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import com.rud0lf.pocketsftp.core.api.ServerIdentityStore
import com.rud0lf.pocketsftp.core.api.ServerProfile
import com.rud0lf.pocketsftp.core.api.Verdict
import com.rud0lf.pocketsftp.data.PocketDataGraph
import com.rud0lf.pocketsftp.platform.AndroidPermissionGateway
import com.rud0lf.pocketsftp.platform.CrashReporter
import com.rud0lf.pocketsftp.platform.LocalNetworkSocketFactory
import com.rud0lf.pocketsftp.platform.NoOpCrashReporter
import com.rud0lf.pocketsftp.protocol.sftp.SftpConnectionException
import com.rud0lf.pocketsftp.protocol.sftp.SftpFileException
import com.rud0lf.pocketsftp.protocol.sftp.SftpFileSystem
import com.rud0lf.pocketsftp.protocol.sftp.SftpProtocolProvider
import com.rud0lf.pocketsftp.protocol.sftp.SshErrorMapper
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import com.rud0lf.pocketsftp.core.api.FileSystemResolver
import com.rud0lf.pocketsftp.core.api.TransferQueue
import com.rud0lf.pocketsftp.core.api.TransferStore
import com.rud0lf.pocketsftp.transfer.engine.TransferEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.util.concurrent.atomic.AtomicLong
import javax.inject.Inject
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AppModule {
    @Provides
    @Singleton
    fun provideDataGraph(@ApplicationContext context: Context): PocketDataGraph =
        PocketDataGraph(context)

    @Provides
    @Singleton
    fun provideCredentialStore(graph: PocketDataGraph): CredentialStore = graph.credentialStore

    @Provides
    @Singleton
    fun provideIdentityStore(graph: PocketDataGraph): ServerIdentityStore = graph.identityStore

    @Provides
    @Singleton
    fun provideProfileRepository(graph: PocketDataGraph): ProfileRepository = graph.profileRepository

    @Provides
    @Singleton
    fun provideTransferStore(graph: PocketDataGraph): TransferStore = graph.transferStore

    @Provides
    @Singleton
    fun provideMediaStorePhoneAccess(@ApplicationContext context: Context): com.rud0lf.pocketsftp.storage.media.MediaStorePhoneAccess =
        com.rud0lf.pocketsftp.storage.media.MediaStorePhoneAccess(context)

    @Provides
    @Singleton
    fun provideSafUriFileSystem(@ApplicationContext context: Context): com.rud0lf.pocketsftp.storage.media.SafUriFileSystem =
        com.rud0lf.pocketsftp.storage.media.SafUriFileSystem(context.contentResolver)

    @Provides
    @Singleton
    fun provideFileSystemResolver(
        phoneAccess: PhoneAccess,
        mediaStorePhoneAccess: com.rud0lf.pocketsftp.storage.media.MediaStorePhoneAccess,
        safUriFileSystem: com.rud0lf.pocketsftp.storage.media.SafUriFileSystem,
        sessionHolder: ActiveBrowseSessionHolder,
        sessionConnector: SavedSessionConnector,
    ): FileSystemResolver = FileSystemResolver { fsId ->
        when {
            fsId.value.startsWith("sftp:") -> {
                sessionConnector.ensureConnected().getOrThrow()
                sessionHolder.session?.files
                    ?: throw ReconnectRequiredException(
                        ReconnectReason.UNREACHABLE,
                        "Reconnect to your computer before transferring.",
                    )
            }
            fsId == com.rud0lf.pocketsftp.storage.media.SafUriFileSystem.FS_ID -> safUriFileSystem
            fsId == mediaStorePhoneAccess.fileSystem.id -> mediaStorePhoneAccess.fileSystem
            else -> phoneAccess.fileSystem
        }
    }

    @Provides
    @Singleton
    fun provideExecutionHost(@ApplicationContext context: Context): com.rud0lf.pocketsftp.core.api.ExecutionHost =
        com.rud0lf.pocketsftp.transfer.android.AndroidExecutionHost(context)

    @Provides
    @Singleton
    fun provideTransferQueue(
        store: TransferStore,
        resolver: FileSystemResolver,
        executionHost: com.rud0lf.pocketsftp.core.api.ExecutionHost,
    ): TransferQueue = TransferEngine(
        store = store,
        resolver = resolver,
        executionHost = executionHost,
    )

    @Provides
    @Singleton
    fun provideSettingsGateway(impl: HiltSettingsGateway): com.rud0lf.pocketsftp.core.api.SettingsGateway = impl

    @Provides
    @Singleton
    fun providePermissionGateway(@ApplicationContext context: Context): PermissionGateway =
        AndroidPermissionGateway(context)

    @Provides
    @Singleton
    fun provideProtocolProvider(@ApplicationContext context: Context): ProtocolProvider {
        val socketFactory = LocalNetworkSocketFactory(context)
        return SftpProtocolProvider(socketFactoryProvider = { socketFactory })
    }

    @Provides
    @Singleton
    fun provideCrashReporter(): CrashReporter = NoOpCrashReporter()

    @Provides
    @Singleton
    fun provideConnectGateway(impl: HiltConnectGateway): ConnectGateway = impl

    @Provides
    @Singleton
    fun provideBrowserGateway(impl: HiltBrowserGateway): BrowserGateway = impl
}

@Singleton
class ActiveBrowseSessionHolder @Inject constructor() {
    @Volatile
    var session: RemoteSession? = null

    @Volatile
    var profileId: ProfileId? = null

    fun replace(newSession: RemoteSession, id: ProfileId) {
        synchronized(this) {
            runCatching { session?.close() }
            session = newSession
            profileId = id
        }
    }

    /** Closes and clears [stale] only if it is still the active session (prevents racing a fresh reconnect). */
    fun invalidate(stale: RemoteSession) {
        synchronized(this) {
            if (session === stale) {
                runCatching { stale.close() }
                session = null
                profileId = null
            }
        }
    }

    fun clear() {
        synchronized(this) {
            runCatching { session?.close() }
            session = null
            profileId = null
        }
    }
}

@Singleton
class SavedSessionConnector @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileRepository: ProfileRepository,
    private val credentialStore: CredentialStore,
    private val identityStore: ServerIdentityStore,
    private val permissionGateway: PermissionGateway,
    private val protocolProvider: ProtocolProvider,
    private val sessionHolder: ActiveBrowseSessionHolder,
) {
    private val mutex = kotlinx.coroutines.sync.Mutex()
    private val cancelGeneration = AtomicLong(0L)
    private val _status = MutableStateFlow<ReconnectStatus>(ReconnectStatus.Idle)
    val status: StateFlow<ReconnectStatus> = _status.asStateFlow()

    /** Immediately dismisses live progress and prevents any in-flight retry from re-trying or committing. */
    fun cancelReconnect() {
        cancelGeneration.incrementAndGet()
        _status.value = ReconnectStatus.Idle
    }

    private fun hasAnyActiveNetwork(): Boolean {
        val cm = context.getSystemService(android.net.ConnectivityManager::class.java) ?: return true
        return cm.activeNetwork != null
    }

    /**
     * Checks that an active, alive SFTP session exists. If disconnected, attempts to reconnect
     * seamlessly using the saved key (or remembered password) with up to [MAX_RETRIES] retries
     * for transient network errors (6 s timeout each). Fails fast if there is no active network,
     * and stops immediately on auth/key/permission failures.
     */
    suspend fun ensureConnected(): Result<Unit> = withContext(Dispatchers.IO) {
        val existing = sessionHolder.session
        if (existing != null && existing.isAlive) return@withContext Result.success(Unit)
        val gen = cancelGeneration.get()
        val label = profileRepository.getPrimary()?.label ?: "your computer"

        try {
            var lastError: ReconnectRequiredException? = null
            for (attempt in 1..(MAX_RETRIES + 1)) {
                if (gen != cancelGeneration.get()) {
                    return@withContext Result.failure(
                        ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                        )
                    )
                }
                if (!hasAnyActiveNetwork()) {
                    return@withContext Result.failure(
                        ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "No network connection. Turn on Wi-Fi and reconnect to $label.",
                        )
                    )
                }
                val result = connectOnceLocked(gen, label, attempt, MAX_RETRIES + 1)
                if (result.isSuccess) return@withContext result
                val err = result.exceptionOrNull() as? ReconnectRequiredException
                    ?: return@withContext result
                lastError = err
                if (err.reason != ReconnectReason.UNREACHABLE) {
                    return@withContext Result.failure(err)
                }
            }
            Result.failure(
                lastError ?: ReconnectRequiredException(
                    ReconnectReason.UNREACHABLE,
                    "Can\u2019t reach $label. Make sure it\u2019s awake on Wi-Fi and try again.",
                )
            )
        } finally {
            if (gen == cancelGeneration.get()) {
                _status.value = ReconnectStatus.Idle
            }
        }
    }

    /**
     * Runs [block] against a live [SftpFileSystem]. If the backend closed the socket mid-call
     * (half-open TCP drop), invalidates the stale session and transparently reconnects and replays
     * [block] up to [MAX_RETRIES] times before surfacing [ReconnectRequiredException].
     */
    suspend fun <T> withRemoteSession(block: suspend (SftpFileSystem) -> T): T =
        withContext(Dispatchers.IO) {
            val gen = cancelGeneration.get()
            val label = profileRepository.getPrimary()?.label ?: "your computer"
            var attemptNumber = 0
            try {
                while (true) {
                    if (gen != cancelGeneration.get()) {
                        throw ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                        )
                    }
                    val active = sessionHolder.session?.takeIf { it.isAlive } ?: run {
                        attemptNumber += 1
                        if (!hasAnyActiveNetwork()) {
                            throw ReconnectRequiredException(
                                ReconnectReason.UNREACHABLE,
                                "No network connection. Turn on Wi-Fi and reconnect to $label.",
                            )
                        }
                        connectOnceLocked(gen, label, attemptNumber, MAX_RETRIES + 1).getOrElse { err ->
                            val req = err as? ReconnectRequiredException
                            if (req != null && req.reason != ReconnectReason.UNREACHABLE) throw req
                            if (attemptNumber >= MAX_RETRIES + 1) {
                                throw req ?: ReconnectRequiredException(
                                    ReconnectReason.UNREACHABLE,
                                    "Can\u2019t reach $label. Make sure it\u2019s awake on Wi-Fi and try again.",
                                    err,
                                )
                            }
                            continue
                        }
                        sessionHolder.session ?: throw ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "Not connected to $label yet.",
                        )
                    }

                    val sftp = active.files as? SftpFileSystem
                        ?: throw ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "Not connected to $label yet.",
                        )

                    try {
                        val value = block(sftp)
                        if (gen == cancelGeneration.get()) {
                            _status.value = ReconnectStatus.Idle
                        }
                        return@withContext value
                    } catch (t: Throwable) {
                        if (t is CancellationException) throw t
                        if (gen != cancelGeneration.get()) {
                            throw ReconnectRequiredException(
                                ReconnectReason.UNREACHABLE,
                                "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                                t,
                            )
                        }
                        if (!isTransportDrop(t)) throw t
                        sessionHolder.invalidate(active)
                        if (attemptNumber >= MAX_RETRIES + 1) {
                            throw ReconnectRequiredException(
                                reason = ReconnectReason.UNREACHABLE,
                                message = "Lost connection to $label. Make sure it\u2019s awake on Wi-Fi and reconnect.",
                                cause = t,
                            )
                        }
                    }
                }
            } finally {
                if (gen == cancelGeneration.get()) {
                    _status.value = ReconnectStatus.Idle
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable")
        }

    private suspend fun connectOnceLocked(
        gen: Long,
        label: String,
        attempt: Int,
        totalAttempts: Int,
    ): Result<Unit> {
        if (gen == cancelGeneration.get()) {
            _status.value = ReconnectStatus.Reconnecting(label, attempt, totalAttempts)
        }
        mutex.lock()
        try {
            if (gen != cancelGeneration.get()) {
                return Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.UNREACHABLE,
                        "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                    )
                )
            }
            val current = sessionHolder.session
            if (current != null && current.isAlive) return Result.success(Unit)
            if (current != null) sessionHolder.invalidate(current)

            val profile = profileRepository.getPrimary()
                ?: return Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.NO_SAVED_CREDENTIALS,
                        "Add your computer to connect.",
                    )
                )
            if (permissionGateway.status(Capability.LOCAL_NETWORK) == PermissionStatus.DENIED) {
                return Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.LOCAL_NETWORK_DENIED,
                        "Allow Local network permission to reach ${profile.label}.",
                    )
                )
            }
            val storedIdentity = identityStore.get(profile.host, profile.port)
                ?: return Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.HOST_KEY_CHANGED,
                        "Open your computer settings to verify ${profile.label} again.",
                    )
                )
            val savedKey = profile.privateKeySecretId?.let { credentialStore.get(it) }
            val savedPw = profile.passwordSecretId?.let { credentialStore.get(it) }
            if (savedKey == null && savedPw == null) {
                return Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.NO_SAVED_CREDENTIALS,
                        "Connection to ${profile.label} ended. Reconnect to continue.",
                    )
                )
            }

            if (gen == cancelGeneration.get()) {
                _status.value = ReconnectStatus.Reconnecting(profile.label, attempt, totalAttempts)
            }

            val authSource = object : AuthSource {
                override suspend fun methods(): List<AuthMethod> = buildList {
                    if (savedKey != null) add(AuthMethod.PUBLIC_KEY)
                    if (savedPw != null) {
                        add(AuthMethod.PASSWORD)
                        add(AuthMethod.KEYBOARD_INTERACTIVE)
                    }
                }

                override suspend fun answer(prompts: List<Prompt>): List<Secret> = prompts.mapNotNull { p ->
                    when (p.text) {
                        "username" -> Secret(profile.username.toByteArray(Charsets.UTF_8))
                        "private_key" -> savedKey?.copyBytes()?.let(::Secret)
                        "password" -> savedPw?.copyBytes()?.let(::Secret)
                        else -> null
                    }
                }
            }
            val verifier = IdentityVerifier { _, received ->
                if (received.sha256Fingerprint == storedIdentity.sha256Fingerprint) {
                    Verdict.Trusted
                } else {
                    Verdict.Changed(storedIdentity.sha256Fingerprint, received)
                }
            }

            return try {
                val session = protocolProvider.connect(
                    endpoint = Endpoint(profile.host, profile.port),
                    trust = verifier,
                    auth = authSource,
                    preferredHostKeyAlgorithm = storedIdentity.algorithm,
                    timeoutMs = AUTO_RECONNECT_TIMEOUT_MS,
                )
                if (gen != cancelGeneration.get()) {
                    runCatching { session.close() }
                    return Result.failure(
                        ReconnectRequiredException(
                            ReconnectReason.UNREACHABLE,
                            "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                        )
                    )
                }
                sessionHolder.replace(session, profile.id)
                Result.success(Unit)
            } catch (e: SftpConnectionException) {
                val req = when {
                    e.changedReceivedIdentity != null -> ReconnectRequiredException(
                        ReconnectReason.HOST_KEY_CHANGED,
                        "This computer\u2019s identity changed. Reconnect to review it.",
                        e,
                    )
                    e.error.reason == ConnectionError.LOGIN_REJECTED -> ReconnectRequiredException(
                        ReconnectReason.LOGIN_REJECTED,
                        "Your login for ${profile.label} was rejected. Reconnect to update it.",
                        e,
                    )
                    e.error.reason == ConnectionError.LOCAL_NETWORK_DENIED -> ReconnectRequiredException(
                        ReconnectReason.LOCAL_NETWORK_DENIED,
                        "Allow Local network permission to reach ${profile.label}.",
                        e,
                    )
                    else -> ReconnectRequiredException(
                        ReconnectReason.UNREACHABLE,
                        "Can\u2019t reach ${profile.label}. Make sure it\u2019s awake on Wi-Fi.",
                        e,
                    )
                }
                Result.failure(req)
            } catch (t: Throwable) {
                if (t is CancellationException) throw t
                Result.failure(
                    ReconnectRequiredException(
                        ReconnectReason.UNREACHABLE,
                        "Can\u2019t reach ${profile.label}. Make sure it\u2019s awake on Wi-Fi.",
                        t,
                    )
                )
            } finally {
                savedKey?.clear()
                savedPw?.clear()
            }
        } finally {
            mutex.unlock()
        }
    }

    private fun isTransportDrop(error: Throwable): Boolean {
        if (error is ReconnectRequiredException || error is CancellationException || error is SftpFileException) {
            return false
        }
        return SshErrorMapper.isTransportDrop(error)
    }

    private companion object {
        const val MAX_RETRIES = 2
        const val AUTO_RECONNECT_TIMEOUT_MS = 6_000
    }
}

@Singleton
class HiltConnectGateway @Inject constructor(
    private val profileRepository: ProfileRepository,
    private val credentialStore: CredentialStore,
    private val identityStore: ServerIdentityStore,
    private val permissionGateway: PermissionGateway,
    private val protocolProvider: ProtocolProvider,
    private val sessionHolder: ActiveBrowseSessionHolder,
) : ConnectGateway {

    override val permissionStatus: PermissionStatus
        get() = permissionGateway.status(Capability.LOCAL_NETWORK)

    override fun localNetworkPermissionAction(): PermissionAction =
        permissionGateway.request(Capability.LOCAL_NETWORK)

    override suspend fun loadPrimaryProfile(): ServerProfile? = profileRepository.getPrimary()

    override suspend fun loadSavedPassword(id: com.rud0lf.pocketsftp.core.api.SecretId): String? =
        withContext(Dispatchers.IO) {
            val secret = credentialStore.get(id) ?: return@withContext null
            val bytes = secret.copyBytes()
            secret.clear()
            try {
                bytes.toString(Charsets.UTF_8)
            } finally {
                bytes.fill(0)
            }
        }

    override suspend fun testAndConnect(
        draft: ConnectionDraft,
        trustIdentity: ServerIdentity?,
        replacingChangedKey: Boolean,
    ): ConnectionAttemptResult = withContext(Dispatchers.IO) {
        if (permissionGateway.status(Capability.LOCAL_NETWORK) == PermissionStatus.DENIED) {
            return@withContext ConnectionAttemptResult.Failed(
                AppError.Connection(ConnectionError.LOCAL_NETWORK_DENIED)
            )
        }

        val endpoint = Endpoint(host = draft.host, port = draft.port)
        val storedIdentity = identityStore.get(endpoint.host, endpoint.port)

        val verifier = IdentityVerifier { _, received ->
            val currentTrusted = when {
                trustIdentity != null && trustIdentity.sha256Fingerprint == received.sha256Fingerprint -> {
                    trustIdentity
                }
                else -> storedIdentity
            }
            when {
                currentTrusted == null -> Verdict.Unknown(received)
                currentTrusted.sha256Fingerprint == received.sha256Fingerprint -> Verdict.Trusted
                else -> Verdict.Changed(currentTrusted.sha256Fingerprint, received)
            }
        }

        val existing = draft.existingId?.let { profileRepository.getPrimary() }
        val sameTarget = existing != null &&
            existing.host == draft.host &&
            existing.port == draft.port &&
            existing.username == draft.username
        val savedKeySecret = if (sameTarget) existing.privateKeySecretId?.let { credentialStore.get(it) } else null

        val authSource = object : AuthSource {
            override suspend fun methods(): List<AuthMethod> = buildList {
                if (savedKeySecret != null && (draft.password.isEmpty() || existing?.authKind == AuthKind.PUBLIC_KEY)) {
                    add(AuthMethod.PUBLIC_KEY)
                }
                if (draft.password.isNotEmpty()) {
                    add(AuthMethod.PASSWORD)
                    add(AuthMethod.KEYBOARD_INTERACTIVE)
                }
            }

            override suspend fun answer(prompts: List<Prompt>): List<Secret> = prompts.mapNotNull { p ->
                when (p.text) {
                    "username" -> Secret(draft.username.toByteArray(Charsets.UTF_8))
                    "password" -> if (draft.password.isNotEmpty()) Secret(draft.password.toByteArray(Charsets.UTF_8)) else null
                    "private_key" -> savedKeySecret?.copyBytes()?.let(::Secret)
                    else -> null
                }
            }
        }

        try {
            val session = protocolProvider.connect(
                endpoint = endpoint,
                trust = verifier,
                auth = authSource,
                preferredHostKeyAlgorithm = storedIdentity?.algorithm,
            )

            // Persist trust only after explicit user approval (F004-R1).
            if (trustIdentity != null) {
                identityStore.save(trustIdentity)
            }

            val passwordSecretId = if (draft.rememberPassword && draft.password.isNotEmpty()) {
                existing?.passwordSecretId?.let { credentialStore.delete(it) }
                credentialStore.put(Secret(draft.password.toByteArray(Charsets.UTF_8)))
            } else if (!draft.rememberPassword) {
                existing?.passwordSecretId?.let { credentialStore.delete(it) }
                null
            } else {
                existing?.passwordSecretId
            }

            val keepKey = sameTarget && existing.privateKeySecretId != null && existing.authKind == AuthKind.PUBLIC_KEY
            val profile = ServerProfile(
                id = existing?.id ?: ProfileId(0L),
                label = draft.label.ifBlank { draft.host },
                host = draft.host,
                port = draft.port,
                username = draft.username,
                authKind = if (keepKey) AuthKind.PUBLIC_KEY else AuthKind.PASSWORD,
                passwordSecretId = passwordSecretId,
                privateKeySecretId = if (sameTarget) existing.privateKeySecretId else null,
                startFolder = existing?.startFolder,
                rememberPassword = draft.rememberPassword,
            )
            val savedId = profileRepository.save(profile)
            sessionHolder.replace(session, savedId)

            ConnectionAttemptResult.Connected(
                profileId = savedId,
                authKind = profile.authKind,
                canSetupKey = profile.authKind != AuthKind.PUBLIC_KEY && session.keySetup != null,
            )
        } catch (e: SftpConnectionException) {
            val unknown = e.unknownIdentity
            val expected = e.changedExpectedFingerprint
            val received = e.changedReceivedIdentity
            when {
                unknown != null -> ConnectionAttemptResult.NeedsTrust(unknown)
                expected != null && received != null ->
                    ConnectionAttemptResult.IdentityChanged(
                        expectedFingerprint = expected,
                        received = received,
                    )
                else -> ConnectionAttemptResult.Failed(e.error)
            }
        } catch (t: Throwable) {
            ConnectionAttemptResult.Failed(SshErrorMapper.map(t))
        } finally {
            savedKeySecret?.clear()
        }
    }

    override suspend fun setupKeyLogin(draft: ConnectionDraft): KeySetupOutcome =
        withContext(Dispatchers.IO) {
            val session = sessionHolder.session ?: return@withContext KeySetupOutcome.Failure(
                error = AppError.Unexpected("No active session"),
                message = "Reconnect before setting up key login.",
            )
            val keySetup = session.keySetup ?: return@withContext KeySetupOutcome.Failure(
                error = AppError.Unexpected("Key setup unavailable"),
                message = "Key setup is not supported for this connection.",
            )
            val profileId = sessionHolder.profileId ?: draft.existingId
                ?: return@withContext KeySetupOutcome.Failure(
                    error = AppError.Unexpected("Missing profile"),
                    message = "Save the computer profile first.",
                )

            val material = keySetup.generateInstallAndVerify(comment = "pocketsftp@phone").getOrElse { err ->
                return@withContext KeySetupOutcome.Failure(
                    error = SshErrorMapper.map(err),
                    message = err.message ?: err::class.java.simpleName,
                )
            }

            try {
                // F005-R3: Remove saved password ONLY after key login verification passes.
                val keySecretId = credentialStore.put(Secret(material.privateKeyPkcs8))
                val current = profileRepository.getPrimary()
                if (current != null && current.id == profileId) {
                    current.passwordSecretId?.let { credentialStore.delete(it) }
                    profileRepository.save(
                        current.copy(
                            authKind = AuthKind.PUBLIC_KEY,
                            passwordSecretId = null,
                            privateKeySecretId = keySecretId,
                            rememberPassword = false,
                        )
                    )
                }
                KeySetupOutcome.Success
            } finally {
                material.clear()
            }
        }

    override suspend fun removeProfile(id: ProfileId) {
        withContext(Dispatchers.IO) {
            sessionHolder.clear()
            profileRepository.delete(id)
        }
    }
}

@Singleton
class HiltBrowserGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val phoneAccess: PhoneAccess,
    private val mediaStorePhoneAccess: com.rud0lf.pocketsftp.storage.media.MediaStorePhoneAccess,
    private val permissionGateway: PermissionGateway,
    private val profileRepository: ProfileRepository,
    private val sessionHolder: ActiveBrowseSessionHolder,
    private val sessionConnector: SavedSessionConnector,
    private val transferQueue: TransferQueue,
) : BrowserGateway {
    private val prefs = context.getSharedPreferences("pocketsftp_browser_prefs", Context.MODE_PRIVATE)

    override val allFilesFlavor: Boolean = BuildConfig.ALL_FILES_FLAVOR
    override val reconnectStatus: StateFlow<ReconnectStatus> = sessionConnector.status
    override fun cancelReconnect() = sessionConnector.cancelReconnect()

    override fun phoneAccessMode(): PhoneAccessMode {
        if (!allFilesFlavor || phoneAccess.requirement == null) return PhoneAccessMode.PICKER_ONLY
        return when (permissionGateway.status(Capability.ALL_FILES_ACCESS)) {
            PermissionStatus.GRANTED -> PhoneAccessMode.ALL_FILES
            else -> if (prefs.getBoolean(KEY_PROMPTED_ACCESS, false)) {
                PhoneAccessMode.PICKER_ONLY
            } else {
                PhoneAccessMode.NEEDS_PROMPT
            }
        }
    }

    override fun requestAllFilesAccess(): PermissionAction {
        markPhoneAccessPrompted()
        return permissionGateway.request(Capability.ALL_FILES_ACCESS)
    }

    override fun markPhoneAccessPrompted() {
        prefs.edit().putBoolean(KEY_PROMPTED_ACCESS, true).apply()
    }

    override suspend fun loadComputerRoot(): Result<Pair<NodeRef, String>> = runCatching {
        sessionConnector.withRemoteSession { sftp ->
            NodeRef(sftp.id, "/") to "/"
        }
    }

    override suspend fun loadPhoneRoot(): Result<Pair<NodeRef, String>> = runCatching {
        val root = phoneAccess.roots.first().first()
        root.ref to root.name
    }

    override fun listFolder(ref: NodeRef): Flow<List<FileNode>> =
        if (ref.fs.value.startsWith("sftp:")) {
            flow { emit(sessionConnector.withRemoteSession { sftp -> sftp.listOnce(ref) }) }
                .flowOn(Dispatchers.IO)
        } else {
            phoneAccess.fileSystem.list(ref)
        }

    override suspend fun listFolderOnce(ref: NodeRef): Result<List<FileNode>> = runCatching {
        if (ref.fs.value.startsWith("sftp:")) {
            sessionConnector.withRemoteSession { sftp -> sftp.listOnce(ref) }
        } else {
            phoneAccess.fileSystem.list(ref).first()
        }
    }

    override suspend fun createFolder(parent: NodeRef, name: String): Result<FileNode> = runCatching {
        if (parent.fs.value.startsWith("sftp:")) {
            sessionConnector.withRemoteSession { sftp -> sftp.createDirectory(parent, name) }
        } else {
            phoneAccess.fileSystem.createDirectory(parent, name)
        }
    }

    override suspend fun renameItem(ref: NodeRef, newName: String): Result<FileNode> = runCatching {
        if (ref.fs.value.startsWith("sftp:")) {
            sessionConnector.withRemoteSession { sftp -> sftp.rename(ref, newName) }
        } else {
            phoneAccess.fileSystem.rename(ref, newName)
        }
    }

    override suspend fun moveItem(ref: NodeRef, newDir: NodeRef): Result<FileNode> = runCatching {
        if (ref.fs.value.startsWith("sftp:")) {
            sessionConnector.withRemoteSession { sftp -> sftp.move(ref, newDir) }
        } else {
            phoneAccess.fileSystem.move(ref, newDir)
        }
    }

    override suspend fun deleteItems(refs: List<NodeRef>): Result<List<NodeRef>> = runCatching {
        val failed = mutableListOf<NodeRef>()
        for (ref in refs) {
            try {
                if (ref.fs.value.startsWith("sftp:")) {
                    sessionConnector.withRemoteSession { sftp -> sftp.delete(ref) }
                } else {
                    phoneAccess.fileSystem.delete(ref)
                }
            } catch (e: ReconnectRequiredException) {
                throw e
            } catch (_: Throwable) {
                failed += ref
            }
        }
        failed
    }

    override suspend fun loadViewOptions(): FolderViewOptions {
        val fieldName = prefs.getString(KEY_SORT_FIELD, BrowserSortField.NAME.name)
        val field = BrowserSortField.entries.firstOrNull { it.name == fieldName } ?: BrowserSortField.NAME
        val hidden = prefs.getBoolean(KEY_SHOW_HIDDEN, false)
        return FolderViewOptions(sortField = field, showHidden = hidden)
    }

    override suspend fun saveViewOptions(options: FolderViewOptions) {
        prefs.edit()
            .putString(KEY_SORT_FIELD, options.sortField.name)
            .putBoolean(KEY_SHOW_HIDDEN, options.showHidden)
            .apply()
    }

    override suspend fun loadPrimaryLabel(): String? = profileRepository.getPrimary()?.label

    override suspend fun loadUploadDestination(): Result<NodeRef> = runCatching {
        sessionConnector.withRemoteSession { sftp ->
            val saved = prefs.getString(KEY_LAST_UPLOAD_DEST, null)
            if (saved != null) NodeRef(sftp.id, saved) else sftp.canonicalHome()
        }
    }

    override suspend fun saveUploadDestination(dest: NodeRef) {
        prefs.edit().putString(KEY_LAST_UPLOAD_DEST, dest.id).apply()
    }

    override suspend fun listRemoteFolders(dir: NodeRef): Result<List<FileNode>> = runCatching {
        sessionConnector.withRemoteSession { sftp ->
            sftp.listOnce(dir).filter { it.kind == com.rud0lf.pocketsftp.core.api.NodeKind.DIRECTORY }
        }
    }

    override suspend fun enqueueUpload(
        sources: List<NodeRef>,
        destinationDir: NodeRef,
    ): Result<com.rud0lf.pocketsftp.core.api.JobId> = runCatching {
        // Verify/reconnect BEFORE putting items into the transfer queue.
        sessionConnector.ensureConnected().getOrThrow()
        val profileId = sessionHolder.profileId ?: profileRepository.getPrimary()?.id
            ?: throw ReconnectRequiredException(ReconnectReason.NO_SAVED_CREDENTIALS, "Add your computer first.")
        saveUploadDestination(destinationDir)
        transferQueue.enqueue(
            com.rud0lf.pocketsftp.core.api.TransferRequest(
                profileId = profileId,
                direction = com.rud0lf.pocketsftp.core.api.TransferDirection.UPLOAD,
                sources = sources,
                destinationDir = destinationDir,
            )
        )
    }

    override suspend fun enqueueDownload(
        sources: List<NodeRef>,
    ): Result<com.rud0lf.pocketsftp.core.api.JobId> = runCatching {
        // Verify/reconnect BEFORE putting items into the transfer queue.
        sessionConnector.ensureConnected().getOrThrow()
        val profileId = sessionHolder.profileId ?: profileRepository.getPrimary()?.id
            ?: throw ReconnectRequiredException(ReconnectReason.NO_SAVED_CREDENTIALS, "Add your computer first.")
        val destRoot = mediaStorePhoneAccess.roots.first().first().ref
        transferQueue.enqueue(
            com.rud0lf.pocketsftp.core.api.TransferRequest(
                profileId = profileId,
                direction = com.rud0lf.pocketsftp.core.api.TransferDirection.DOWNLOAD,
                sources = sources,
                destinationDir = destRoot,
            )
        )
    }

    private companion object {
        const val KEY_PROMPTED_ACCESS = "prompted_all_files_access"
        const val KEY_SORT_FIELD = "sort_field"
        const val KEY_SHOW_HIDDEN = "show_hidden"
        const val KEY_LAST_UPLOAD_DEST = "last_upload_dest"
    }
}

@Singleton
class HiltSettingsGateway @Inject constructor(
    @ApplicationContext private val context: Context,
    private val profileRepository: ProfileRepository,
    private val crashReporter: CrashReporter,
) : com.rud0lf.pocketsftp.core.api.SettingsGateway {
    private val prefs = context.getSharedPreferences("pocketsftp_browser_prefs", Context.MODE_PRIVATE)

    override suspend fun load(): com.rud0lf.pocketsftp.core.api.AppSettingsState {
        val primary = profileRepository.getPrimary()
        val conflictRaw = prefs.getString(KEY_DEFAULT_CONFLICT, null)
        val conflict = conflictRaw?.let { raw ->
            com.rud0lf.pocketsftp.core.api.ConflictChoice.entries.firstOrNull { it.name == raw }
        }
        val crashEnabled = prefs.getBoolean(KEY_CRASH_REPORTING, false)
        crashReporter.setEnabled(crashEnabled)
        return com.rud0lf.pocketsftp.core.api.AppSettingsState(
            downloadLocation = "Download/PocketSFTP",
            showHiddenFiles = prefs.getBoolean(KEY_SHOW_HIDDEN, false),
            defaultConflictChoice = conflict,
            keyLoginActive = primary?.authKind == AuthKind.PUBLIC_KEY,
            computerLabel = primary?.label,
            crashReportingEnabled = crashEnabled,
        )
    }

    override suspend fun setShowHiddenFiles(show: Boolean) {
        prefs.edit().putBoolean(KEY_SHOW_HIDDEN, show).apply()
    }

    override suspend fun setDefaultConflictChoice(choice: com.rud0lf.pocketsftp.core.api.ConflictChoice?) {
        prefs.edit().putString(KEY_DEFAULT_CONFLICT, choice?.name).apply()
    }

    override suspend fun setCrashReportingEnabled(enabled: Boolean) {
        prefs.edit().putBoolean(KEY_CRASH_REPORTING, enabled).apply()
        crashReporter.setEnabled(enabled)
    }

    private companion object {
        const val KEY_SHOW_HIDDEN = "show_hidden"
        const val KEY_DEFAULT_CONFLICT = "default_conflict"
        const val KEY_CRASH_REPORTING = "crash_reporting_opt_in"
    }
}
