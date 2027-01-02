package com.rud0lf.pocketsftp.transfer.engine

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.CommitMode
import com.rud0lf.pocketsftp.core.api.CommitResult
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.ExecutionHost
import com.rud0lf.pocketsftp.core.api.FileErrorCode
import com.rud0lf.pocketsftp.core.api.FileSystemResolver
import com.rud0lf.pocketsftp.core.api.ItemId
import com.rud0lf.pocketsftp.core.api.JobId
import com.rud0lf.pocketsftp.core.api.JobSummary
import com.rud0lf.pocketsftp.core.api.Recovery
import com.rud0lf.pocketsftp.core.api.Target
import com.rud0lf.pocketsftp.core.api.TransferItem
import com.rud0lf.pocketsftp.core.api.TransferProgressEvent
import com.rud0lf.pocketsftp.core.api.TransferQueue
import com.rud0lf.pocketsftp.core.api.TransferRequest
import com.rud0lf.pocketsftp.core.api.TransferState
import com.rud0lf.pocketsftp.core.api.TransferStore
import com.rud0lf.pocketsftp.core.api.WriteSpec
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.util.concurrent.ConcurrentHashMap

/**
 * Pure-Kotlin transfer engine (F013, F015, F016).
 * - Only sees [FileSystemResolver] and [TransferStore] contracts from :core:api.
 * - Moves up to [maxConcurrency] files at once (default 2, F013-R3).
 * - Throttles live progress updates to at most 2 per second (500 ms).
 * - Rewinds resume offsets by ~1 MiB (F015-R4).
 * - Retries retryable errors up to 3 times with exponential backoff (F015-R2).
 */
class TransferEngine(
    private val store: TransferStore,
    private val resolver: FileSystemResolver,
    private val executionHost: ExecutionHost? = null,
    private val maxConcurrency: Int = 2,
    private val retryBaseDelayMs: Long = 1_000L,
    private val resumeRewindBytes: Long = DEFAULT_REWIND_BYTES,
    private val scope: CoroutineScope = CoroutineScope(SupervisorJob() + Dispatchers.IO),
) : TransferQueue {

    private val _progress = MutableStateFlow<Map<ItemId, TransferProgressEvent>>(emptyMap())
    override val progress: Flow<Map<ItemId, TransferProgressEvent>> = _progress.asStateFlow()

    override val jobs: Flow<List<JobSummary>> = store.jobs

    override fun items(job: JobId): Flow<List<TransferItem>> = store.items(job)

    private val semaphore = Semaphore(maxConcurrency)
    private val activeJobs = ConcurrentHashMap<ItemId, Job>()
    private val dispatchMutex = Mutex()
    private val errorMapper: (Throwable) -> AppError = { err ->
        AppError.File(FileErrorCode.TEMPORARY_IO, detail = err.message ?: err::class.java.simpleName)
    }

    override suspend fun enqueue(request: TransferRequest): JobId {
        val initialItems = mutableListOf<TransferItem>()
        val destFs = resolver.resolve(request.destinationDir.fs)

        for (srcRef in request.sources) {
            val srcFs = resolver.resolve(srcRef.fs)
            val stat = srcFs.stat(srcRef)
            if (stat == null) {
                initialItems += makeItem(
                    srcRef = srcRef,
                    destDir = request.destinationDir,
                    destName = srcRef.id.substringAfterLast('/').ifEmpty { "file" },
                    size = null,
                    modifiedAt = null,
                    state = TransferState.FAILED,
                    error = AppError.File(FileErrorCode.NOT_FOUND, srcRef.id, "Source not found"),
                    choice = request.defaultConflictChoice,
                )
                continue
            }
            expandNode(
                srcFs = srcFs,
                destFs = destFs,
                node = stat,
                targetParentDir = request.destinationDir,
                direction = request.direction,
                defaultChoice = request.defaultConflictChoice,
                out = initialItems,
            )
        }

        val estimatedBytes = initialItems
            .filter { it.state == TransferState.QUEUED }
            .sumOf { it.size ?: 0L }
            .takeIf { it > 0L }
        val jobId = store.saveJob(request, initialItems)
        executionHost?.ensureRunning(estimatedBytes)
        kickScheduler()
        return jobId
    }

    private suspend fun expandNode(
        srcFs: com.rud0lf.pocketsftp.core.api.FileSystem,
        destFs: com.rud0lf.pocketsftp.core.api.FileSystem,
        node: com.rud0lf.pocketsftp.core.api.FileNode,
        targetParentDir: com.rud0lf.pocketsftp.core.api.NodeRef,
        direction: com.rud0lf.pocketsftp.core.api.TransferDirection,
        defaultChoice: ConflictChoice?,
        out: MutableList<TransferItem>,
    ) {
        val safeName = if (direction == com.rud0lf.pocketsftp.core.api.TransferDirection.DOWNLOAD) {
            com.rud0lf.pocketsftp.core.api.PathNameValidator.sanitizeForPhone(node.name)
        } else {
            node.name
        }

        when (node.kind) {
            com.rud0lf.pocketsftp.core.api.NodeKind.SYMLINK -> {
                // F012-R2 / F012-A3: Skip symlinks and report them in summary.
                out += makeItem(
                    srcRef = node.ref,
                    destDir = targetParentDir,
                    destName = safeName,
                    size = null,
                    modifiedAt = node.modifiedAt,
                    state = TransferState.SKIPPED,
                    error = AppError.File(FileErrorCode.INVALID_NAME, node.ref.id, "Skipped symbolic link"),
                    choice = defaultChoice,
                )
            }
            com.rud0lf.pocketsftp.core.api.NodeKind.DIRECTORY -> {
                // F012-R1: Preserve nested folder structure, including empty folders.
                val targetDir = destFs.child(targetParentDir, safeName)?.ref
                    ?: destFs.createDirectory(targetParentDir, safeName).ref
                val children = runCatching { srcFs.list(node.ref).first() }.getOrElse { err ->
                    out += makeItem(
                        srcRef = node.ref,
                        destDir = targetDir,
                        destName = safeName,
                        size = null,
                        modifiedAt = node.modifiedAt,
                        state = TransferState.FAILED,
                        error = errorMapper(err),
                        choice = defaultChoice,
                    )
                    return
                }
                for (child in children) {
                    expandNode(
                        srcFs = srcFs,
                        destFs = destFs,
                        node = child,
                        targetParentDir = targetDir,
                        direction = direction,
                        defaultChoice = defaultChoice,
                        out = out,
                    )
                }
            }
            else -> {
                out += makeItem(
                    srcRef = node.ref,
                    destDir = targetParentDir,
                    destName = safeName,
                    size = node.size,
                    modifiedAt = node.modifiedAt,
                    state = TransferState.QUEUED,
                    error = null,
                    choice = defaultChoice,
                )
            }
        }
    }

    private fun makeItem(
        srcRef: com.rud0lf.pocketsftp.core.api.NodeRef,
        destDir: com.rud0lf.pocketsftp.core.api.NodeRef,
        destName: String,
        size: Long?,
        modifiedAt: java.time.Instant?,
        state: TransferState,
        error: AppError?,
        choice: ConflictChoice?,
    ) = TransferItem(
        id = ItemId(0L),
        jobId = JobId(0L),
        source = srcRef,
        destinationDir = destDir,
        destinationName = destName,
        size = size,
        modifiedAt = modifiedAt,
        bytesDone = 0L,
        resumeToken = null,
        state = state,
        error = error,
        attempts = 0,
        choice = choice,
    )

    suspend fun recoverOnStartup() {
        val active = store.activeItems()
        for (item in active) {
            val token = item.resumeToken
            if (token == null) {
                store.updateItem(item.copy(state = TransferState.QUEUED))
                continue
            }
            val destFs = runCatching { resolver.resolve(item.destinationDir.fs) }.getOrNull()
            val recovery = destFs?.let { runCatching { it.recoverWrite(token) }.getOrNull() } ?: Recovery.Lost
            when (recovery) {
                is Recovery.Committed -> {
                    store.updateItem(
                        item.copy(
                            state = TransferState.DONE,
                            bytesDone = recovery.node.size ?: item.size ?: item.bytesDone,
                            error = null,
                        )
                    )
                }
                is Recovery.Resumable -> {
                    val safeOffset = (minOf(item.bytesDone, recovery.bytesWritten) - resumeRewindBytes)
                        .coerceAtLeast(0L)
                    store.updateItem(
                        item.copy(
                            state = TransferState.QUEUED,
                            bytesDone = safeOffset,
                        )
                    )
                }
                Recovery.Lost -> {
                    store.updateItem(
                        item.copy(
                            state = TransferState.QUEUED,
                            bytesDone = 0L,
                            resumeToken = null,
                        )
                    )
                }
            }
        }
    }

    override suspend fun pause(target: Target) {
        for (item in targetItems(target)) {
            val next = TransferReducer.reduce(item.state, TransferEvent.Pause)
            if (next != item.state) {
                store.updateItem(item.copy(state = next))
                activeJobs.remove(item.id)?.cancel()
            }
        }
    }

    override suspend fun resume(target: Target) {
        for (item in targetItems(target)) {
            val next = TransferReducer.reduce(item.state, TransferEvent.Resume)
            if (next != item.state) {
                store.updateItem(item.copy(state = next, error = null))
            }
        }
        kickScheduler()
    }

    override suspend fun cancel(target: Target) {
        for (item in targetItems(target)) {
            val next = TransferReducer.reduce(item.state, TransferEvent.Cancel)
            if (next != item.state) {
                activeJobs.remove(item.id)?.cancel()
                store.updateItem(item.copy(state = next, resumeToken = null))
                clearProgress(item.id)
            }
        }
    }

    override suspend fun retry(target: Target) {
        for (item in targetItems(target)) {
            val next = TransferReducer.reduce(item.state, TransferEvent.RetryRequested)
            if (next != item.state) {
                store.updateItem(item.copy(state = next, attempts = 0, error = null))
            }
        }
        kickScheduler()
    }

    override suspend fun resolve(item: ItemId, choice: ConflictChoice, applyToJob: Boolean) {
        val current = store.getItem(item) ?: return
        val nextState = TransferReducer.reduce(current.state, TransferEvent.ConflictResolved(choice))
        store.updateItem(current.copy(choice = choice, state = nextState, error = null))

        if (applyToJob) {
            store.updateJobDefaultChoice(current.jobId, choice)
            val siblings = store.itemsSnapshot(current.jobId)
            for (sibling in siblings) {
                if (sibling.id != current.id && sibling.state == TransferState.CONFLICT) {
                    val siblingNext = TransferReducer.reduce(sibling.state, TransferEvent.ConflictResolved(choice))
                    store.updateItem(sibling.copy(choice = choice, state = siblingNext, error = null))
                }
            }
        }
        kickScheduler()
    }

    private suspend fun targetItems(target: Target): List<TransferItem> = when (target) {
        Target.All -> store.allItems().first()
        is Target.Job -> store.itemsSnapshot(target.id)
        is Target.Item -> listOfNotNull(store.getItem(target.id))
    }

    private suspend fun kickScheduler() = dispatchMutex.withLock {
        val queued = store.queuedItems()
        for (item in queued) {
            if (activeJobs.containsKey(item.id)) continue
            val job = scope.launch {
                semaphore.withPermit {
                    runItem(item.id)
                }
            }
            activeJobs[item.id] = job
            job.invokeOnCompletion { activeJobs.remove(item.id) }
        }
    }

    private suspend fun runItem(itemId: ItemId) {
        var current = store.getItem(itemId) ?: return
        if (current.state != TransferState.QUEUED) return

        val jobRecord = store.getJob(current.jobId)
        var choice = current.choice ?: jobRecord?.defaultConflictChoice

        try {
            val srcFs = resolver.resolve(current.source.fs)
            val destFs = resolver.resolve(current.destinationDir.fs)

            // Verify source metadata before resume (F015-R3).
            val liveStat = srcFs.stat(current.source)
                ?: throw IllegalStateException("Source file not found")
            val sourceChanged = (current.size != null && liveStat.size != null && current.size != liveStat.size) ||
                (current.modifiedAt != null && liveStat.modifiedAt != null && current.modifiedAt != liveStat.modifiedAt)

            var resumeOffset = current.bytesDone
            var resumeToken = current.resumeToken
            if (sourceChanged) {
                resumeOffset = 0L
                resumeToken = null
            } else if (resumeToken != null) {
                when (val rec = destFs.recoverWrite(resumeToken)) {
                    is Recovery.Committed -> {
                        store.updateItem(
                            current.copy(
                                state = TransferState.DONE,
                                bytesDone = rec.node.size ?: liveStat.size ?: resumeOffset,
                                error = null,
                            )
                        )
                        clearProgress(itemId)
                        return
                    }
                    is Recovery.Resumable -> {
                        resumeOffset = (minOf(resumeOffset, rec.bytesWritten) - resumeRewindBytes)
                            .coerceAtLeast(0L)
                    }
                    Recovery.Lost -> {
                        resumeOffset = 0L
                        resumeToken = null
                    }
                }
            }

            // Conflict check (F016).
            var targetName = current.destinationName
            val existing = destFs.child(current.destinationDir, targetName)
            if (existing != null && resumeToken == null) {
                if (choice == null) {
                    store.updateItem(
                        current.copy(
                            state = TransferReducer.reduce(current.state, TransferEvent.ConflictDetected),
                            error = null,
                        )
                    )
                    return
                }
                when (choice) {
                    ConflictChoice.SKIP -> {
                        store.updateItem(current.copy(state = TransferState.SKIPPED, choice = choice))
                        clearProgress(itemId)
                        return
                    }
                    ConflictChoice.KEEP_BOTH -> {
                        targetName = ConflictNameGenerator.findAvailable(targetName) { candidate ->
                            destFs.child(current.destinationDir, candidate) != null
                        }
                    }
                    ConflictChoice.REPLACE -> Unit
                }
            }

            current = current.copy(
                state = TransferReducer.reduce(current.state, TransferEvent.Start),
                destinationName = targetName,
                size = liveStat.size ?: current.size,
                modifiedAt = liveStat.modifiedAt ?: current.modifiedAt,
                bytesDone = resumeOffset,
                resumeToken = resumeToken,
                choice = choice,
                error = null,
            )
            store.updateItem(current)

            val commitMode = if (choice == ConflictChoice.REPLACE) CommitMode.REPLACE else CommitMode.FAIL_IF_EXISTS
            val spec = WriteSpec(
                dir = current.destinationDir,
                name = targetName,
                expectedSize = current.size,
                modifiedAt = current.modifiedAt,
                transferId = current.id.value.toString(),
                resumeToken = resumeToken,
                resumeOffset = resumeOffset,
            )

            var written = resumeOffset
            val startNanos = System.nanoTime()
            var lastUiEmitMs = 0L
            var lastCheckpointMs = System.currentTimeMillis()
            val buf = ByteArray(BUFFER_SIZE)

            val tx = destFs.beginWrite(spec)
            current = current.copy(resumeToken = tx.token)
            store.updateItem(current)

            val commitResult = try {
                srcFs.openRead(current.source, resumeOffset).use { reader ->
                    while (true) {
                        val read = reader.read(buf, 0, buf.size)
                        if (read < 0) break
                        tx.write(buf, read)
                        written += read

                        val nowMs = System.currentTimeMillis()
                        if (nowMs - lastUiEmitMs >= PROGRESS_INTERVAL_MS) {
                            lastUiEmitMs = nowMs
                            val elapsedSec = ((System.nanoTime() - startNanos) / 1_000_000_000.0).coerceAtLeast(0.001)
                            val bps = ((written - resumeOffset) / elapsedSec).toLong().coerceAtLeast(0L)
                            _progress.update {
                                it + (itemId to TransferProgressEvent(itemId, written, current.size, bps))
                            }
                        }
                        if (nowMs - lastCheckpointMs >= CHECKPOINT_INTERVAL_MS) {
                            lastCheckpointMs = nowMs
                            val safe = tx.checkpoint()
                            current = current.copy(bytesDone = safe)
                            store.updateItem(current)
                        }
                    }
                }
                tx.commit(commitMode)
            } catch (ce: CancellationException) {
                val latest = store.getItem(itemId)
                if (latest?.state == TransferState.CANCELLED) {
                    runCatching { tx.abort() }
                }
                tx.close()
                throw ce
            } catch (t: Throwable) {
                tx.close()
                throw t
            } finally {
                tx.close()
            }

            when (commitResult) {
                is CommitResult.Committed -> {
                    store.updateItem(
                        current.copy(
                            state = TransferReducer.reduce(current.state, TransferEvent.Completed),
                            bytesDone = commitResult.node.size ?: written,
                            resumeToken = null,
                            error = null,
                        )
                    )
                    clearProgress(itemId)
                }
                CommitResult.AlreadyExists -> {
                    store.updateItem(
                        current.copy(
                            state = TransferReducer.reduce(current.state, TransferEvent.ConflictDetected),
                            resumeToken = null,
                        )
                    )
                    clearProgress(itemId)
                }
                is CommitResult.Failed -> handleFailure(current, commitResult.error)
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            val appError = errorMapper(t)
            handleFailure(current, appError)
        }
    }

    private suspend fun handleFailure(item: TransferItem, error: AppError) {
        clearProgress(item.id)
        val nextAttempts = item.attempts + 1
        // F015-R2: Retry temporary/retryable errors up to 3 times with backoff. Never retry LOGIN_REJECTED.
        if (error.retryable && nextAttempts < MAX_ATTEMPTS) {
            val backoffMs = retryBaseDelayMs * (1L shl (nextAttempts - 1))
            store.updateItem(
                item.copy(
                    state = TransferReducer.reduce(item.state, TransferEvent.RetryScheduled(error)),
                    attempts = nextAttempts,
                    error = error,
                )
            )
            delay(backoffMs)
            kickScheduler()
        } else {
            store.updateItem(
                item.copy(
                    state = TransferReducer.reduce(item.state, TransferEvent.Failed(error)),
                    attempts = nextAttempts,
                    error = error,
                )
            )
        }
    }

    private fun clearProgress(itemId: ItemId) {
        _progress.update { it - itemId }
    }

    companion object {
        const val MAX_ATTEMPTS = 3
        const val DEFAULT_REWIND_BYTES = 1L * 1024L * 1024L
        const val PROGRESS_INTERVAL_MS = 500L
        const val CHECKPOINT_INTERVAL_MS = 10_000L
        const val BUFFER_SIZE = 256 * 1024
    }
}
