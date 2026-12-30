package com.rud0lf.pocketsftp.core.api

import kotlinx.coroutines.flow.Flow
import java.time.Instant

public enum class TransferState {
    QUEUED,
    ACTIVE,
    PAUSED,
    WAITING_NETWORK,
    CONFLICT,
    DONE,
    SKIPPED,
    FAILED,
    CANCELLED,
}

public enum class ConflictChoice {
    KEEP_BOTH,
    REPLACE,
    SKIP,
}

public enum class ConnectionError {
    UNREACHABLE,
    TIMEOUT,
    REFUSED,
    LOGIN_REJECTED,
    SFTP_DISABLED,
    HOST_KEY_CHANGED,
    LOCAL_NETWORK_DENIED,
}

public sealed interface AppError {
    public val retryable: Boolean

    public data class Connection(
        public val reason: ConnectionError,
        public val detail: String? = null,
    ) : AppError {
        public override val retryable: Boolean =
            reason == ConnectionError.UNREACHABLE || reason == ConnectionError.TIMEOUT
    }

    public data class File(
        public val code: FileErrorCode,
        public val path: String? = null,
        public val detail: String? = null,
    ) : AppError {
        public override val retryable: Boolean = code == FileErrorCode.TEMPORARY_IO
    }

    public data class Unexpected(public val message: String) : AppError {
        public override val retryable: Boolean = false
    }
}

public enum class FileErrorCode {
    NOT_FOUND,
    PERMISSION_DENIED,
    ALREADY_EXISTS,
    NO_SPACE,
    INVALID_NAME,
    TEMPORARY_IO,
}

@JvmInline
public value class JobId(public val value: Long)

@JvmInline
public value class ItemId(public val value: Long)

@JvmInline
public value class ProfileId(public val value: Long)

public enum class TransferDirection {
    UPLOAD,
    DOWNLOAD,
}

public data class JobSummary(
    public val id: JobId,
    public val profileId: ProfileId,
    public val direction: TransferDirection,
    public val destinationLabel: String,
    public val totalItems: Int,
    public val doneItems: Int,
    public val skippedItems: Int,
    public val failedItems: Int,
    public val state: TransferState,
    public val createdAt: Instant,
)

public data class TransferItem(
    public val id: ItemId,
    public val jobId: JobId,
    public val source: NodeRef,
    public val destinationDir: NodeRef,
    public val destinationName: String,
    public val size: Long?,
    public val modifiedAt: Instant?,
    public val bytesDone: Long,
    public val resumeToken: ResumeToken?,
    public val state: TransferState,
    public val error: AppError?,
    public val attempts: Int,
    public val choice: ConflictChoice?,
)

public data class TransferRequest(
    public val profileId: ProfileId,
    public val direction: TransferDirection,
    public val sources: List<NodeRef>,
    public val destinationDir: NodeRef,
    public val defaultConflictChoice: ConflictChoice? = null,
)

public sealed interface Target {
    public data object All : Target
    public data class Job(public val id: JobId) : Target
    public data class Item(public val id: ItemId) : Target
}

public data class TransferJobRecord(
    public val id: JobId,
    public val profileId: ProfileId,
    public val direction: TransferDirection,
    public val destinationDir: NodeRef,
    public val defaultConflictChoice: ConflictChoice?,
    public val createdAt: Instant,
)

public data class TransferProgressEvent(
    public val itemId: ItemId,
    public val bytesDone: Long,
    public val totalBytes: Long?,
    public val bytesPerSecond: Long,
)

public interface TransferQueue {
    public val jobs: Flow<List<JobSummary>>
    public val progress: Flow<Map<ItemId, TransferProgressEvent>>
    public fun items(job: JobId): Flow<List<TransferItem>>
    public suspend fun enqueue(request: TransferRequest): JobId
    public suspend fun pause(target: Target)
    public suspend fun resume(target: Target)
    public suspend fun cancel(target: Target)
    public suspend fun retry(target: Target)
    public suspend fun resolve(item: ItemId, choice: ConflictChoice, applyToJob: Boolean)
}

public interface TransferStore {
    public val jobs: Flow<List<JobSummary>>
    public fun items(job: JobId): Flow<List<TransferItem>>
    public fun allItems(): Flow<List<TransferItem>>
    public suspend fun saveJob(request: TransferRequest, initialItems: List<TransferItem>): JobId
    public suspend fun getJob(id: JobId): TransferJobRecord?
    public suspend fun getItem(id: ItemId): TransferItem?
    public suspend fun itemsSnapshot(job: JobId): List<TransferItem>
    public suspend fun updateItem(item: TransferItem)
    public suspend fun updateJobDefaultChoice(job: JobId, choice: ConflictChoice)
    public suspend fun activeItems(): List<TransferItem>
    public suspend fun queuedItems(): List<TransferItem>
    public suspend fun clearFinished()
}

public fun interface FileSystemResolver {
    public suspend fun resolve(fsId: FsId): FileSystem
}

public sealed interface StartResult {
    public data object Started : StartResult
    public data class NeedsForeground(public val reason: String) : StartResult
}

public interface ExecutionHost {
    public fun ensureRunning(estimatedBytes: Long?): StartResult
}
