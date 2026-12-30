package com.rud0lf.pocketsftp.transfer.engine

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.TransferState

sealed interface TransferEvent {
    data object Start : TransferEvent
    data object Pause : TransferEvent
    data object Resume : TransferEvent
    data object NetworkLost : TransferEvent
    data object NetworkRestored : TransferEvent
    data object ConflictDetected : TransferEvent
    data class ConflictResolved(val choice: ConflictChoice) : TransferEvent
    data object Completed : TransferEvent
    data class RetryScheduled(val error: AppError) : TransferEvent
    data class Failed(val error: AppError) : TransferEvent
    data object RetryRequested : TransferEvent
    data object Cancel : TransferEvent
}

/**
 * Pure state machine for transfer items (F013-R1, F013-A1).
 * Exhaustively tested in TransferEngineTest.
 */
object TransferReducer {
    fun reduce(state: TransferState, event: TransferEvent): TransferState = when (event) {
        TransferEvent.Start -> when (state) {
            TransferState.QUEUED -> TransferState.ACTIVE
            else -> state
        }
        TransferEvent.Pause -> when (state) {
            TransferState.QUEUED, TransferState.ACTIVE, TransferState.WAITING_NETWORK -> TransferState.PAUSED
            else -> state
        }
        TransferEvent.Resume -> when (state) {
            TransferState.PAUSED, TransferState.WAITING_NETWORK -> TransferState.QUEUED
            else -> state
        }
        TransferEvent.NetworkLost -> when (state) {
            TransferState.ACTIVE, TransferState.QUEUED -> TransferState.WAITING_NETWORK
            else -> state
        }
        TransferEvent.NetworkRestored -> when (state) {
            TransferState.WAITING_NETWORK -> TransferState.QUEUED
            else -> state
        }
        TransferEvent.ConflictDetected -> when (state) {
            TransferState.ACTIVE, TransferState.QUEUED -> TransferState.CONFLICT
            else -> state
        }
        is TransferEvent.ConflictResolved -> when (state) {
            TransferState.CONFLICT -> if (event.choice == ConflictChoice.SKIP) {
                TransferState.SKIPPED
            } else {
                TransferState.QUEUED
            }
            else -> state
        }
        TransferEvent.Completed -> when (state) {
            TransferState.ACTIVE -> TransferState.DONE
            else -> state
        }
        is TransferEvent.RetryScheduled -> when (state) {
            TransferState.ACTIVE -> TransferState.QUEUED
            else -> state
        }
        is TransferEvent.Failed -> when (state) {
            TransferState.ACTIVE, TransferState.QUEUED -> TransferState.FAILED
            else -> state
        }
        TransferEvent.RetryRequested -> when (state) {
            TransferState.FAILED, TransferState.CANCELLED -> TransferState.QUEUED
            else -> state
        }
        TransferEvent.Cancel -> when (state) {
            TransferState.QUEUED,
            TransferState.ACTIVE,
            TransferState.PAUSED,
            TransferState.WAITING_NETWORK,
            TransferState.CONFLICT,
            -> TransferState.CANCELLED
            else -> state
        }
    }
}

/**
 * Generates non-colliding filenames for [ConflictChoice.KEEP_BOTH] (F016-R2).
 * Example: "report.pdf" -> "report (1).pdf" -> "report (2).pdf".
 */
object ConflictNameGenerator {
    fun candidate(originalName: String, attempt: Int): String {
        require(attempt >= 1) { "Attempt must be >= 1" }
        val dot = originalName.lastIndexOf('.')
        return if (dot > 0) {
            val base = originalName.substring(0, dot)
            val ext = originalName.substring(dot)
            "$base ($attempt)$ext"
        } else {
            "$originalName ($attempt)"
        }
    }

    suspend fun findAvailable(
        originalName: String,
        exists: suspend (String) -> Boolean,
    ): String {
        var attempt = 1
        while (true) {
            val candidate = candidate(originalName, attempt)
            if (!exists(candidate)) return candidate
            attempt += 1
        }
    }
}
