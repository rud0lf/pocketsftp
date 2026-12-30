package com.rud0lf.pocketsftp.data

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.FileErrorCode
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.ItemId
import com.rud0lf.pocketsftp.core.api.JobId
import com.rud0lf.pocketsftp.core.api.JobSummary
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.ResumeToken
import com.rud0lf.pocketsftp.core.api.TransferDirection
import com.rud0lf.pocketsftp.core.api.TransferItem
import com.rud0lf.pocketsftp.core.api.TransferJobRecord
import com.rud0lf.pocketsftp.core.api.TransferRequest
import com.rud0lf.pocketsftp.core.api.TransferState
import com.rud0lf.pocketsftp.core.api.TransferStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map
import java.time.Instant

class RoomTransferStore(
    private val dao: TransferDao,
) : TransferStore {

    override val jobs: Flow<List<JobSummary>> =
        combine(dao.observeJobs(), dao.observeAllItems()) { jobRows, itemRows ->
            val byJob = itemRows.groupBy { it.jobId }
            jobRows.map { job ->
                val items = byJob[job.id].orEmpty()
                val states = items.map { parseState(it.state) }
                JobSummary(
                    id = JobId(job.id),
                    profileId = ProfileId(job.profileId),
                    direction = parseDirection(job.direction),
                    destinationLabel = job.destinationId,
                    totalItems = items.size,
                    doneItems = states.count { it == TransferState.DONE },
                    skippedItems = states.count { it == TransferState.SKIPPED },
                    failedItems = states.count { it == TransferState.FAILED },
                    state = deriveJobState(states),
                    createdAt = Instant.ofEpochMilli(job.createdAtEpochMs),
                )
            }
        }

    override fun items(job: JobId): Flow<List<TransferItem>> =
        dao.observeItemsForJob(job.value).map { list -> list.map { it.toDomain() } }

    override fun allItems(): Flow<List<TransferItem>> =
        dao.observeAllItems().map { list -> list.map { it.toDomain() } }

    override suspend fun saveJob(request: TransferRequest, initialItems: List<TransferItem>): JobId {
        val jobId = dao.insertJob(
            TransferJobEntity(
                profileId = request.profileId.value,
                direction = request.direction.name,
                destinationFsId = request.destinationDir.fs.value,
                destinationId = request.destinationDir.id,
                defaultConflictChoice = request.defaultConflictChoice?.name,
                createdAtEpochMs = System.currentTimeMillis(),
            )
        )
        val entities = initialItems.mapIndexed { idx, item ->
            item.copy(jobId = JobId(jobId)).toEntity(orderIndex = idx)
        }
        dao.insertItems(entities)
        return JobId(jobId)
    }

    override suspend fun getJob(id: JobId): TransferJobRecord? =
        dao.getJob(id.value)?.let { row ->
            TransferJobRecord(
                id = JobId(row.id),
                profileId = ProfileId(row.profileId),
                direction = parseDirection(row.direction),
                destinationDir = NodeRef(FsId(row.destinationFsId), row.destinationId),
                defaultConflictChoice = row.defaultConflictChoice?.let(::parseChoice),
                createdAt = Instant.ofEpochMilli(row.createdAtEpochMs),
            )
        }

    override suspend fun getItem(id: ItemId): TransferItem? =
        dao.getItem(id.value)?.toDomain()

    override suspend fun itemsSnapshot(job: JobId): List<TransferItem> =
        dao.getItemsForJob(job.value).map { it.toDomain() }

    override suspend fun updateItem(item: TransferItem) {
        val existing = dao.getItem(item.id.value)
        dao.updateItem(item.toEntity(orderIndex = existing?.orderIndex ?: 0))
    }

    override suspend fun updateJobDefaultChoice(job: JobId, choice: ConflictChoice) {
        dao.updateJobDefaultChoice(job.value, choice.name)
    }

    override suspend fun activeItems(): List<TransferItem> =
        dao.getItemsByState(TransferState.ACTIVE.name).map { it.toDomain() }

    override suspend fun queuedItems(): List<TransferItem> =
        dao.getItemsByState(TransferState.QUEUED.name).map { it.toDomain() }

    override suspend fun clearFinished() {
        dao.deleteFinishedItems()
        dao.deleteOrphanJobs()
    }

    private fun deriveJobState(states: List<TransferState>): TransferState = when {
        states.isEmpty() -> TransferState.QUEUED
        states.any { it == TransferState.ACTIVE } -> TransferState.ACTIVE
        states.any { it == TransferState.CONFLICT } -> TransferState.CONFLICT
        states.any { it == TransferState.QUEUED } -> TransferState.QUEUED
        states.any { it == TransferState.WAITING_NETWORK } -> TransferState.WAITING_NETWORK
        states.any { it == TransferState.PAUSED } -> TransferState.PAUSED
        states.any { it == TransferState.FAILED } -> TransferState.FAILED
        states.all { it == TransferState.CANCELLED } -> TransferState.CANCELLED
        states.all { it == TransferState.SKIPPED } -> TransferState.SKIPPED
        else -> TransferState.DONE
    }

    private fun TransferItemEntity.toDomain() = TransferItem(
        id = ItemId(id),
        jobId = JobId(jobId),
        source = NodeRef(FsId(sourceFsId), sourceId),
        destinationDir = NodeRef(FsId(destFsId), destDirId),
        destinationName = destName,
        size = size,
        modifiedAt = modifiedAtEpochMs?.let(Instant::ofEpochMilli),
        bytesDone = bytesDone,
        resumeToken = resumeToken?.let(::ResumeToken),
        state = parseState(state),
        error = decodeError(errorKind, errorCode, errorDetail),
        attempts = attempts,
        choice = choice?.let(::parseChoice),
    )

    private fun TransferItem.toEntity(orderIndex: Int): TransferItemEntity {
        val (kind, code, detail) = encodeError(error)
        return TransferItemEntity(
            id = id.value,
            jobId = jobId.value,
            sourceFsId = source.fs.value,
            sourceId = source.id,
            destFsId = destinationDir.fs.value,
            destDirId = destinationDir.id,
            destName = destinationName,
            size = size,
            modifiedAtEpochMs = modifiedAt?.toEpochMilli(),
            bytesDone = bytesDone,
            resumeToken = resumeToken?.value,
            state = state.name,
            errorKind = kind,
            errorCode = code,
            errorDetail = detail,
            attempts = attempts,
            choice = choice?.name,
            orderIndex = orderIndex,
        )
    }

    private fun encodeError(error: AppError?): Triple<String?, String?, String?> = when (error) {
        null -> Triple(null, null, null)
        is AppError.Connection -> Triple("CONN", error.reason.name, error.detail)
        is AppError.File -> Triple("FILE", error.code.name, error.detail)
        is AppError.Unexpected -> Triple("OTHER", null, error.message)
    }

    private fun decodeError(kind: String?, code: String?, detail: String?): AppError? = when (kind) {
        "CONN" -> AppError.Connection(
            reason = ConnectionError.entries.firstOrNull { it.name == code } ?: ConnectionError.UNREACHABLE,
            detail = detail,
        )
        "FILE" -> AppError.File(
            code = FileErrorCode.entries.firstOrNull { it.name == code } ?: FileErrorCode.TEMPORARY_IO,
            detail = detail,
        )
        "OTHER" -> AppError.Unexpected(detail ?: "Unexpected error")
        else -> null
    }

    private fun parseState(raw: String) =
        TransferState.entries.firstOrNull { it.name == raw } ?: TransferState.QUEUED

    private fun parseDirection(raw: String) =
        TransferDirection.entries.firstOrNull { it.name == raw } ?: TransferDirection.UPLOAD

    private fun parseChoice(raw: String) =
        ConflictChoice.entries.firstOrNull { it.name == raw }
}
