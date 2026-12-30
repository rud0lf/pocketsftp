package com.rud0lf.pocketsftp.feature.transfers

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.ItemId
import com.rud0lf.pocketsftp.core.api.Target
import com.rud0lf.pocketsftp.core.api.TransferItem
import com.rud0lf.pocketsftp.core.api.TransferProgressEvent
import com.rud0lf.pocketsftp.core.api.TransferQueue
import com.rud0lf.pocketsftp.core.api.TransferState
import com.rud0lf.pocketsftp.core.api.TransferStore
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class TransfersUiState(
    val items: List<TransferItem> = emptyList(),
    val progress: Map<ItemId, TransferProgressEvent> = emptyMap(),
    val activeConflict: TransferItem? = null,
    val applyToAll: Boolean = false,
) {
    val hasActiveOrQueued: Boolean
        get() = items.any { it.state == TransferState.ACTIVE || it.state == TransferState.QUEUED || it.state == TransferState.WAITING_NETWORK }
    val hasPaused: Boolean
        get() = items.any { it.state == TransferState.PAUSED }
    val hasFailed: Boolean
        get() = items.any { it.state == TransferState.FAILED }
    val hasClearable: Boolean
        get() = items.any {
            it.state == TransferState.DONE ||
                it.state == TransferState.SKIPPED ||
                it.state == TransferState.FAILED ||
                it.state == TransferState.CANCELLED
        }
    val doneCount: Int
        get() = items.count { it.state == TransferState.DONE }
}

sealed interface TransfersAction {
    data object PauseAll : TransfersAction
    data object ResumeAll : TransfersAction
    data object RetryFailed : TransfersAction
    data object ClearFinished : TransfersAction
    data class PauseItem(val id: ItemId) : TransfersAction
    data class ResumeItem(val id: ItemId) : TransfersAction
    data class CancelItem(val id: ItemId) : TransfersAction
    data class RetryItem(val id: ItemId) : TransfersAction
    data class OpenConflict(val item: TransferItem) : TransfersAction
    data object DismissConflict : TransfersAction
    data class ToggleApplyToAll(val checked: Boolean) : TransfersAction
    data class ResolveConflict(val choice: ConflictChoice) : TransfersAction
}

@HiltViewModel
class TransfersViewModel @Inject constructor(
    private val queue: TransferQueue,
    private val store: TransferStore,
) : ViewModel() {

    private val conflictItemId = MutableStateFlow<ItemId?>(null)
    private val applyToAll = MutableStateFlow(false)

    val state: StateFlow<TransfersUiState> = combine(
        store.allItems(),
        queue.progress,
        conflictItemId,
        applyToAll,
    ) { items, progress, openConflictId, applyAll ->
        val conflict = openConflictId?.let { id ->
            items.firstOrNull { it.id == id && it.state == TransferState.CONFLICT }
        }
        TransfersUiState(
            items = items,
            progress = progress,
            activeConflict = conflict,
            applyToAll = applyAll,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = TransfersUiState(),
    )

    fun onAction(action: TransfersAction) {
        when (action) {
            TransfersAction.PauseAll -> viewModelScope.launch { queue.pause(Target.All) }
            TransfersAction.ResumeAll -> viewModelScope.launch { queue.resume(Target.All) }
            TransfersAction.RetryFailed -> viewModelScope.launch {
                state.value.items
                    .filter { it.state == TransferState.FAILED }
                    .forEach { queue.retry(Target.Item(it.id)) }
            }
            TransfersAction.ClearFinished -> viewModelScope.launch {
                store.clearFinished()
            }
            is TransfersAction.PauseItem -> viewModelScope.launch { queue.pause(Target.Item(action.id)) }
            is TransfersAction.ResumeItem -> viewModelScope.launch { queue.resume(Target.Item(action.id)) }
            is TransfersAction.CancelItem -> viewModelScope.launch { queue.cancel(Target.Item(action.id)) }
            is TransfersAction.RetryItem -> viewModelScope.launch { queue.retry(Target.Item(action.id)) }
            is TransfersAction.OpenConflict -> {
                conflictItemId.value = action.item.id
                applyToAll.value = false
            }
            TransfersAction.DismissConflict -> conflictItemId.value = null
            is TransfersAction.ToggleApplyToAll -> applyToAll.value = action.checked
            is TransfersAction.ResolveConflict -> {
                val id = conflictItemId.value ?: return
                val all = applyToAll.value
                conflictItemId.value = null
                viewModelScope.launch { queue.resolve(id, action.choice, all) }
            }
        }
    }
}
