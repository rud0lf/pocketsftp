package com.rud0lf.pocketsftp.feature.browser

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.rud0lf.pocketsftp.core.api.BrowserGateway
import com.rud0lf.pocketsftp.core.api.BrowserSortField
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FolderSorter
import com.rud0lf.pocketsftp.core.api.FolderViewOptions
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PathNameValidator
import com.rud0lf.pocketsftp.core.api.PhoneAccessMode
import com.rud0lf.pocketsftp.core.api.ReconnectReason
import com.rud0lf.pocketsftp.core.api.ReconnectRequiredException
import com.rud0lf.pocketsftp.core.api.ReconnectStatus
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

enum class BrowserTab { PHONE, COMPUTER }

data class Breadcrumb(val label: String, val ref: NodeRef)

sealed interface BrowserOverlay {
    data object None : BrowserOverlay
    data object AddMenu : BrowserOverlay
    data object ViewOptions : BrowserOverlay
    data class NewFolder(val name: String = "", val error: String? = null) : BrowserOverlay
    data class Rename(val node: FileNode, val newName: String, val error: String? = null) : BrowserOverlay
    data class ConfirmDelete(val nodes: List<FileNode>) : BrowserOverlay
    data class ConfirmUpload(val sources: List<FileNode>, val destination: NodeRef) : BrowserOverlay
    data class ConfirmDownload(val sources: List<FileNode>) : BrowserOverlay
    data class FolderPicker(
        val currentDir: NodeRef,
        val folders: List<FileNode> = emptyList(),
        val stack: List<NodeRef> = emptyList(),
        val returnToUploadSources: List<FileNode> = emptyList(),
        val returnToConfirm: Boolean = false,
        val isLoading: Boolean = true,
        val error: String? = null,
        val newFolderDialogOpen: Boolean = false,
        val newFolderName: String = "",
        val newFolderError: String? = null,
    ) : BrowserOverlay
    data class ReconnectPrompt(
        val reason: ReconnectReason,
        val message: String,
    ) : BrowserOverlay
}

data class BrowserUiState(
    val tab: BrowserTab = BrowserTab.PHONE,
    val computerLabel: String = "Computer",
    val phoneAccessMode: PhoneAccessMode = PhoneAccessMode.PICKER_ONLY,
    val breadcrumbs: List<Breadcrumb> = emptyList(),
    val items: List<FileNode> = emptyList(),
    val viewOptions: FolderViewOptions = FolderViewOptions(),
    val selectedRefs: Set<NodeRef> = emptySet(),
    val isLoading: Boolean = false,
    val showSkeleton: Boolean = false,
    val isRefreshing: Boolean = false,
    val errorMessage: String? = null,
    val snackbarMessage: String? = null,
    val overlay: BrowserOverlay = BrowserOverlay.None,
    val destinationLabel: String = "/",
    val openTransfersEvent: Boolean = false,
    val requestNotificationsEvent: Boolean = false,
) {
    val isSelecting: Boolean get() = selectedRefs.isNotEmpty()
    val currentDir: Breadcrumb? get() = breadcrumbs.lastOrNull()
    val selectedNodes: List<FileNode> get() = items.filter { it.ref in selectedRefs }
    val selectedFileBytes: Long get() = selectedNodes.filter { it.kind == NodeKind.FILE }.sumOf { it.size ?: 0L }
    val selectionHasFolders: Boolean get() = selectedNodes.any { it.kind == NodeKind.DIRECTORY }
}

sealed interface BrowserAction {
    data class SwitchTab(val tab: BrowserTab) : BrowserAction
    data class OpenFolder(val node: FileNode) : BrowserAction
    data class JumpToBreadcrumb(val index: Int) : BrowserAction
    data object NavigateBack : BrowserAction
    data object Refresh : BrowserAction
    data class ToggleSelect(val node: FileNode) : BrowserAction
    data object SelectAll : BrowserAction
    data object ClearSelection : BrowserAction
    data object OpenAddMenu : BrowserAction
    data object OpenViewOptions : BrowserAction
    data object DismissOverlay : BrowserAction
    data class ChangeSort(val field: BrowserSortField) : BrowserAction
    data class ToggleHidden(val show: Boolean) : BrowserAction
    data object OpenNewFolder : BrowserAction
    data class NewFolderNameChanged(val name: String) : BrowserAction
    data object SubmitNewFolder : BrowserAction
    data class OpenRename(val node: FileNode) : BrowserAction
    data class RenameChanged(val name: String) : BrowserAction
    data object SubmitRename : BrowserAction
    data class OpenDelete(val nodes: List<FileNode>) : BrowserAction
    data object ConfirmDelete : BrowserAction
    data object StartTransferAction : BrowserAction
    data object OpenDestinationPicker : BrowserAction
    data class PickerOpenFolder(val folder: FileNode) : BrowserAction
    data class PickerJumpTo(val index: Int) : BrowserAction
    data object PickerUp : BrowserAction
    data object PickerChooseCurrent : BrowserAction
    data object PickerOpenNewFolder : BrowserAction
    data class PickerNewFolderNameChanged(val name: String) : BrowserAction
    data object PickerSubmitNewFolder : BrowserAction
    data object PickerDismissNewFolder : BrowserAction
    data object ConfirmEnqueueUpload : BrowserAction
    data object ConfirmEnqueueDownload : BrowserAction
    data object ConsumedOpenTransfers : BrowserAction
    data object ConsumedNotificationRequest : BrowserAction
    data object UsePickerInstead : BrowserAction
    data object AccessStateChanged : BrowserAction
    data object ClearSnackbar : BrowserAction
    data object CancelReconnect : BrowserAction
}

@HiltViewModel
class BrowserViewModel @Inject constructor(
    private val gateway: BrowserGateway,
    savedStateHandle: SavedStateHandle,
) : ViewModel() {

    private val initialTab: BrowserTab = when (savedStateHandle.get<String>(ARG_INITIAL_TAB)) {
        TAB_COMPUTER -> BrowserTab.COMPUTER
        else -> BrowserTab.PHONE
    }

    private val _state = MutableStateFlow(
        BrowserUiState(
            tab = initialTab,
            phoneAccessMode = gateway.phoneAccessMode(),
        )
    )
    val state: StateFlow<BrowserUiState> = _state.asStateFlow()
    val reconnectStatus: StateFlow<ReconnectStatus> = gateway.reconnectStatus

    private var rawItems: List<FileNode> = emptyList()
    private var skeletonJob: Job? = null
    private var loadJob: Job? = null
    private var rootJob: Job? = null
    private var requestSeq: Long = 0L
    private val phoneStack = mutableListOf<Breadcrumb>()
    private val computerStack = mutableListOf<Breadcrumb>()

    init {
        rootJob = viewModelScope.launch {
            val opts = gateway.loadViewOptions()
            val label = gateway.loadPrimaryLabel() ?: "Computer"
            _state.update { it.copy(viewOptions = opts, computerLabel = label) }
            // Always load the tab this ViewModel belongs to (fixes phone files appearing on Computer tab).
            loadCurrentTabRoot(_state.value.tab)
        }
    }

    fun onAction(action: BrowserAction) {
        when (action) {
            is BrowserAction.SwitchTab -> {
                if (action.tab == _state.value.tab) return
                rootJob?.cancel()
                loadJob?.cancel()
                skeletonJob?.cancel()
                requestSeq += 1L
                val stack = stackFor(action.tab)
                rawItems = emptyList()
                _state.update {
                    it.copy(
                        tab = action.tab,
                        breadcrumbs = stack.toList(),
                        items = emptyList(),
                        selectedRefs = emptySet(),
                        isLoading = stack.isEmpty(),
                        showSkeleton = false,
                        errorMessage = null,
                        overlay = BrowserOverlay.None,
                    )
                }
                if (stack.isEmpty()) {
                    rootJob = viewModelScope.launch { loadCurrentTabRoot(action.tab) }
                } else {
                    loadFolder(stack.last().ref, isRefresh = false)
                }
            }
            is BrowserAction.OpenFolder -> {
                val tab = _state.value.tab
                val crumb = Breadcrumb(action.node.name, action.node.ref)
                stackFor(tab).add(crumb)
                _state.update { it.copy(breadcrumbs = stackFor(tab).toList(), selectedRefs = emptySet()) }
                loadFolder(crumb.ref, isRefresh = false)
            }
            is BrowserAction.JumpToBreadcrumb -> {
                val tab = _state.value.tab
                val stack = stackFor(tab)
                if (action.index in stack.indices) {
                    while (stack.size > action.index + 1) stack.removeAt(stack.lastIndex)
                    _state.update { it.copy(breadcrumbs = stack.toList(), selectedRefs = emptySet()) }
                    loadFolder(stack.last().ref, isRefresh = false)
                }
            }
            BrowserAction.NavigateBack -> handleBack()
            BrowserAction.Refresh -> {
                val ref = _state.value.currentDir?.ref ?: return
                loadFolder(ref, isRefresh = true)
            }
            is BrowserAction.ToggleSelect -> {
                val wasSelecting = _state.value.isSelecting
                _state.update { state ->
                    val next = if (action.node.ref in state.selectedRefs) {
                        state.selectedRefs - action.node.ref
                    } else {
                        state.selectedRefs + action.node.ref
                    }
                    state.copy(selectedRefs = next)
                }
                if (!wasSelecting && _state.value.isSelecting && _state.value.tab == BrowserTab.PHONE) {
                    viewModelScope.launch {
                        gateway.loadUploadDestination().onSuccess { dest ->
                            _state.update { it.copy(destinationLabel = dest.id) }
                        }.onFailure { err ->
                            // Silently ignore on initial selection if no saved creds yet; user sees prompt on Change destination / Upload.
                            if (err !is ReconnectRequiredException) {
                                _state.update { it.copy(snackbarMessage = err.message) }
                            }
                        }
                    }
                }
            }
            BrowserAction.SelectAll -> {
                _state.update { state -> state.copy(selectedRefs = state.items.map { it.ref }.toSet(), overlay = BrowserOverlay.None) }
            }
            BrowserAction.ClearSelection -> _state.update { it.copy(selectedRefs = emptySet()) }
            BrowserAction.OpenAddMenu -> _state.update { it.copy(overlay = BrowserOverlay.AddMenu) }
            BrowserAction.OpenViewOptions -> _state.update { it.copy(overlay = BrowserOverlay.ViewOptions) }
            BrowserAction.DismissOverlay -> _state.update { it.copy(overlay = BrowserOverlay.None) }
            is BrowserAction.ChangeSort -> {
                val next = _state.value.viewOptions.copy(sortField = action.field)
                applyViewOptions(next)
            }
            is BrowserAction.ToggleHidden -> {
                val next = _state.value.viewOptions.copy(showHidden = action.show)
                applyViewOptions(next)
            }
            BrowserAction.OpenNewFolder -> _state.update { it.copy(overlay = BrowserOverlay.NewFolder()) }
            is BrowserAction.NewFolderNameChanged -> {
                val cur = _state.value.overlay as? BrowserOverlay.NewFolder ?: return
                _state.update { it.copy(overlay = cur.copy(name = action.name, error = null)) }
            }
            BrowserAction.SubmitNewFolder -> submitNewFolder()
            is BrowserAction.OpenRename -> _state.update {
                it.copy(overlay = BrowserOverlay.Rename(action.node, action.node.name))
            }
            is BrowserAction.RenameChanged -> {
                val cur = _state.value.overlay as? BrowserOverlay.Rename ?: return
                _state.update { it.copy(overlay = cur.copy(newName = action.name, error = null)) }
            }
            BrowserAction.SubmitRename -> submitRename()
            is BrowserAction.OpenDelete -> _state.update {
                it.copy(overlay = BrowserOverlay.ConfirmDelete(action.nodes))
            }
            BrowserAction.ConfirmDelete -> submitDelete()
            BrowserAction.StartTransferAction -> openTransferConfirm()
            BrowserAction.OpenDestinationPicker -> openDestinationPicker()
            is BrowserAction.PickerOpenFolder -> loadPickerFolder(action.folder.ref, pushToStack = true)
            is BrowserAction.PickerJumpTo -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                if (action.index in p.stack.indices) {
                    val nextStack = p.stack.take(action.index + 1)
                    loadPickerFolder(nextStack.last(), pushToStack = false, explicitStack = nextStack)
                }
            }
            BrowserAction.PickerUp -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                if (p.stack.size > 1) {
                    val nextStack = p.stack.dropLast(1)
                    loadPickerFolder(nextStack.last(), pushToStack = false, explicitStack = nextStack)
                }
            }
            BrowserAction.PickerChooseCurrent -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                viewModelScope.launch {
                    gateway.saveUploadDestination(p.currentDir)
                    _state.update {
                        it.copy(
                            destinationLabel = p.currentDir.id,
                            overlay = if (p.returnToConfirm) {
                                BrowserOverlay.ConfirmUpload(
                                    sources = p.returnToUploadSources,
                                    destination = p.currentDir,
                                )
                            } else {
                                BrowserOverlay.None
                            },
                        )
                    }
                }
            }
            BrowserAction.PickerOpenNewFolder -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                _state.update {
                    it.copy(overlay = p.copy(newFolderDialogOpen = true, newFolderName = "", newFolderError = null))
                }
            }
            is BrowserAction.PickerNewFolderNameChanged -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                _state.update {
                    it.copy(overlay = p.copy(newFolderName = action.name, newFolderError = null))
                }
            }
            BrowserAction.PickerDismissNewFolder -> {
                val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
                _state.update {
                    it.copy(overlay = p.copy(newFolderDialogOpen = false, newFolderError = null))
                }
            }
            BrowserAction.PickerSubmitNewFolder -> submitPickerNewFolder()
            BrowserAction.ConfirmEnqueueUpload -> enqueueSelectedUpload()
            BrowserAction.ConfirmEnqueueDownload -> enqueueSelectedDownload()
            BrowserAction.ConsumedOpenTransfers -> _state.update { it.copy(openTransfersEvent = false) }
            BrowserAction.ConsumedNotificationRequest -> _state.update { it.copy(requestNotificationsEvent = false) }
            BrowserAction.UsePickerInstead -> {
                gateway.markPhoneAccessPrompted()
                _state.update { it.copy(phoneAccessMode = PhoneAccessMode.PICKER_ONLY) }
            }
            BrowserAction.AccessStateChanged -> {
                val mode = gateway.phoneAccessMode()
                _state.update { it.copy(phoneAccessMode = mode) }
                if (mode == PhoneAccessMode.ALL_FILES && _state.value.tab == BrowserTab.PHONE) {
                    viewModelScope.launch { loadCurrentTabRoot(BrowserTab.PHONE) }
                }
            }
            BrowserAction.ClearSnackbar -> _state.update { it.copy(snackbarMessage = null) }
            BrowserAction.CancelReconnect -> {
                gateway.cancelReconnect()
                loadJob?.cancel()
                skeletonJob?.cancel()
                _state.update {
                    it.copy(
                        isLoading = false,
                        showSkeleton = false,
                        isRefreshing = false,
                        overlay = BrowserOverlay.ReconnectPrompt(
                            ReconnectReason.UNREACHABLE,
                            "Reconnection cancelled. Tap Reconnect when you\u2019re ready.",
                        ),
                    )
                }
            }
        }
    }

    /** Returns true if Back was consumed inside the browser (clear selection or go up one folder). */
    fun handleBack(): Boolean {
        val current = _state.value
        if (current.overlay != BrowserOverlay.None) {
            _state.update { it.copy(overlay = BrowserOverlay.None) }
            return true
        }
        if (current.isSelecting) {
            _state.update { it.copy(selectedRefs = emptySet()) }
            return true
        }
        val stack = stackFor(current.tab)
        if (stack.size > 1) {
            stack.removeAt(stack.lastIndex)
            _state.update { it.copy(breadcrumbs = stack.toList()) }
            loadFolder(stack.last().ref, isRefresh = false)
            return true
        }
        return false
    }

    private fun stackFor(tab: BrowserTab) = if (tab == BrowserTab.PHONE) phoneStack else computerStack

    private suspend fun loadCurrentTabRoot(tab: BrowserTab) {
        if (tab != _state.value.tab) return
        val token = ++requestSeq
        if (tab == BrowserTab.PHONE && gateway.phoneAccessMode() != PhoneAccessMode.ALL_FILES) {
            _state.update {
                it.copy(
                    phoneAccessMode = gateway.phoneAccessMode(),
                    breadcrumbs = emptyList(),
                    items = emptyList(),
                    isLoading = false,
                    showSkeleton = false,
                )
            }
            return
        }
        val result = if (tab == BrowserTab.PHONE) gateway.loadPhoneRoot() else gateway.loadComputerRoot()
        if (token != requestSeq || tab != _state.value.tab) return
        result.onSuccess { (ref, label) ->
            val stack = stackFor(tab)
            stack.clear()
            stack.add(Breadcrumb(label, ref))
            _state.update {
                it.copy(
                    breadcrumbs = stack.toList(),
                    destinationLabel = if (tab == BrowserTab.COMPUTER) ref.id else it.destinationLabel,
                    errorMessage = null,
                )
            }
            loadFolder(ref, isRefresh = false)
        }.onFailure { err ->
            if (err is ReconnectRequiredException) {
                _state.update {
                    it.copy(
                        isLoading = false,
                        showSkeleton = false,
                        errorMessage = err.message,
                        overlay = BrowserOverlay.ReconnectPrompt(err.reason, err.message),
                    )
                }
            } else {
                _state.update {
                    it.copy(
                        isLoading = false,
                        showSkeleton = false,
                        errorMessage = err.message ?: "Can\u2019t reach your computer",
                    )
                }
            }
        }
    }

    private fun loadFolder(ref: NodeRef, isRefresh: Boolean) {
        skeletonJob?.cancel()
        loadJob?.cancel()
        val token = ++requestSeq
        if (isRefresh) {
            _state.update { it.copy(isRefreshing = true, errorMessage = null) }
        } else {
            _state.update { it.copy(isLoading = true, showSkeleton = false, errorMessage = null) }
            // F006-R6: Show skeleton rows only after 300 ms.
            skeletonJob = viewModelScope.launch {
                delay(300L)
                if (token == requestSeq) {
                    _state.update { if (it.isLoading) it.copy(showSkeleton = true) else it }
                }
            }
        }
        loadJob = viewModelScope.launch {
            gateway.listFolderOnce(ref).onSuccess { list ->
                if (token != requestSeq) return@onSuccess
                skeletonJob?.cancel()
                rawItems = list
                val sorted = FolderSorter.apply(list, _state.value.viewOptions)
                _state.update {
                    it.copy(
                        items = sorted,
                        isLoading = false,
                        showSkeleton = false,
                        isRefreshing = false,
                        errorMessage = null,
                    )
                }
            }.onFailure { err ->
                if (token != requestSeq) return@onFailure
                skeletonJob?.cancel()
                _state.update {
                    it.copy(
                        isLoading = false,
                        showSkeleton = false,
                        isRefreshing = false,
                        errorMessage = err.message ?: "Could not open folder",
                        overlay = if (err is ReconnectRequiredException) {
                            BrowserOverlay.ReconnectPrompt(err.reason, err.message)
                        } else {
                            it.overlay
                        },
                    )
                }
            }
        }
    }

    companion object {
        const val ARG_INITIAL_TAB = "initialTab"
        const val TAB_PHONE = "phone"
        const val TAB_COMPUTER = "computer"
    }

    private fun applyViewOptions(options: FolderViewOptions) {
        val sorted = FolderSorter.apply(rawItems, options)
        _state.update { it.copy(viewOptions = options, items = sorted) }
        viewModelScope.launch { gateway.saveViewOptions(options) }
    }

    private fun submitNewFolder() {
        val overlay = _state.value.overlay as? BrowserOverlay.NewFolder ?: return
        val parent = _state.value.currentDir?.ref ?: return
        val name = overlay.name.trim()
        if (!PathNameValidator.isValidName(name)) {
            _state.update { it.copy(overlay = overlay.copy(error = "Names can\u2019t be empty or contain /")) }
            return
        }
        if (rawItems.any { it.name.equals(name, ignoreCase = false) }) {
            _state.update { it.copy(overlay = overlay.copy(error = "A folder with this name exists")) }
            return
        }
        viewModelScope.launch {
            gateway.createFolder(parent, name).onSuccess {
                _state.update { it.copy(overlay = BrowserOverlay.None) }
                loadFolder(parent, isRefresh = true)
            }.onFailure { err ->
                if (err is ReconnectRequiredException) {
                    _state.update { it.copy(overlay = BrowserOverlay.ReconnectPrompt(err.reason, err.message)) }
                } else {
                    _state.update { it.copy(overlay = overlay.copy(error = err.message ?: "Could not create folder")) }
                }
            }
        }
    }

    private fun submitRename() {
        val overlay = _state.value.overlay as? BrowserOverlay.Rename ?: return
        val name = overlay.newName.trim()
        if (!PathNameValidator.isValidName(name)) {
            _state.update { it.copy(overlay = overlay.copy(error = "Names can\u2019t be empty or contain /")) }
            return
        }
        if (name != overlay.node.name && rawItems.any { it.name == name }) {
            _state.update { it.copy(overlay = overlay.copy(error = "An item with this name already exists")) }
            return
        }
        val parent = _state.value.currentDir?.ref ?: return
        viewModelScope.launch {
            gateway.renameItem(overlay.node.ref, name).onSuccess {
                _state.update { it.copy(overlay = BrowserOverlay.None, selectedRefs = emptySet()) }
                loadFolder(parent, isRefresh = true)
            }.onFailure { err ->
                if (err is ReconnectRequiredException) {
                    _state.update { it.copy(overlay = BrowserOverlay.ReconnectPrompt(err.reason, err.message)) }
                } else {
                    _state.update { it.copy(overlay = overlay.copy(error = err.message ?: "Could not rename item")) }
                }
            }
        }
    }

    private fun submitDelete() {
        val overlay = _state.value.overlay as? BrowserOverlay.ConfirmDelete ?: return
        val parent = _state.value.currentDir?.ref ?: return
        viewModelScope.launch {
            gateway.deleteItems(overlay.nodes.map { it.ref }).onSuccess { failed ->
                val message = if (failed.isEmpty()) null else "${failed.size} item(s) could not be deleted"
                _state.update { it.copy(overlay = BrowserOverlay.None, selectedRefs = emptySet(), snackbarMessage = message) }
                loadFolder(parent, isRefresh = true)
            }.onFailure { err ->
                showReconnectOrSnackbar(err, "Delete failed")
            }
        }
    }

    private fun openTransferConfirm() {
        val current = _state.value
        val selected = current.selectedNodes
        if (selected.isEmpty()) return
        if (current.tab == BrowserTab.PHONE) {
            viewModelScope.launch {
                gateway.loadUploadDestination().onSuccess { dest ->
                    _state.update {
                        it.copy(
                            destinationLabel = dest.id,
                            overlay = BrowserOverlay.ConfirmUpload(selected, dest),
                        )
                    }
                }.onFailure { err ->
                    showReconnectOrSnackbar(err, "Connect your computer first")
                }
            }
        } else {
            _state.update { it.copy(overlay = BrowserOverlay.ConfirmDownload(selected)) }
        }
    }

    private fun openDestinationPicker() {
        val current = _state.value
        val confirm = current.overlay as? BrowserOverlay.ConfirmUpload
        if (confirm != null) {
            loadPickerFolder(
                dir = confirm.destination,
                pushToStack = false,
                explicitStack = buildRemotePathStack(confirm.destination),
                returnSources = confirm.sources,
                returnToConfirm = true,
            )
            return
        }
        val selected = current.selectedNodes
        viewModelScope.launch {
            gateway.loadUploadDestination().onSuccess { dest ->
                _state.update { it.copy(destinationLabel = dest.id) }
                loadPickerFolder(
                    dir = dest,
                    pushToStack = false,
                    explicitStack = buildRemotePathStack(dest),
                    returnSources = selected,
                    returnToConfirm = false,
                )
            }.onFailure { err ->
                showReconnectOrSnackbar(err, "Connect your computer first")
            }
        }
    }

    private fun buildRemotePathStack(target: NodeRef): List<NodeRef> {
        val normalized = target.id.trim().ifEmpty { "/" }
        if (normalized == "/") return listOf(NodeRef(target.fs, "/"))
        val segments = normalized.trimStart('/').trimEnd('/').split('/').filter { it.isNotEmpty() }
        val stack = mutableListOf(NodeRef(target.fs, "/"))
        var acc = ""
        for (seg in segments) {
            acc = "$acc/$seg"
            stack += NodeRef(target.fs, acc)
        }
        return stack
    }

    private fun submitPickerNewFolder() {
        val p = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return
        val name = p.newFolderName.trim()
        if (!PathNameValidator.isValidName(name)) {
            _state.update { it.copy(overlay = p.copy(newFolderError = "Names can\u2019t be empty or contain /")) }
            return
        }
        if (p.folders.any { it.name == name }) {
            _state.update { it.copy(overlay = p.copy(newFolderError = "A folder with this name exists")) }
            return
        }
        viewModelScope.launch {
            gateway.createFolder(p.currentDir, name).onSuccess {
                loadPickerFolder(
                    dir = p.currentDir,
                    pushToStack = false,
                    explicitStack = p.stack,
                    returnSources = p.returnToUploadSources,
                    returnToConfirm = p.returnToConfirm,
                )
            }.onFailure { err ->
                val cur = _state.value.overlay as? BrowserOverlay.FolderPicker ?: return@onFailure
                _state.update { it.copy(overlay = cur.copy(newFolderError = err.message ?: "Could not create folder")) }
            }
        }
    }

    private fun loadPickerFolder(
        dir: NodeRef,
        pushToStack: Boolean,
        explicitStack: List<NodeRef>? = null,
        returnSources: List<FileNode>? = null,
        returnToConfirm: Boolean? = null,
    ) {
        val prev = _state.value.overlay as? BrowserOverlay.FolderPicker
        val nextStack = explicitStack ?: if (pushToStack) {
            (prev?.stack.orEmpty()) + dir
        } else {
            prev?.stack.orEmpty().ifEmpty { buildRemotePathStack(dir) }
        }
        val sources = returnSources ?: prev?.returnToUploadSources.orEmpty()
        val backToConfirm = returnToConfirm ?: prev?.returnToConfirm ?: false
        _state.update {
            it.copy(
                overlay = BrowserOverlay.FolderPicker(
                    currentDir = dir,
                    stack = nextStack,
                    returnToUploadSources = sources,
                    returnToConfirm = backToConfirm,
                    isLoading = true,
                )
            )
        }
        viewModelScope.launch {
            gateway.listRemoteFolders(dir).onSuccess { folders ->
                val sorted = folders.filter { f -> f.kind == NodeKind.DIRECTORY }.sortedBy { it.name.lowercase() }
                _state.update {
                    it.copy(
                        overlay = BrowserOverlay.FolderPicker(
                            currentDir = dir,
                            folders = sorted,
                            stack = nextStack,
                            returnToUploadSources = sources,
                            returnToConfirm = backToConfirm,
                            isLoading = false,
                        )
                    )
                }
            }.onFailure { err ->
                if (err is ReconnectRequiredException) {
                    _state.update {
                        it.copy(overlay = BrowserOverlay.ReconnectPrompt(err.reason, err.message))
                    }
                } else {
                    _state.update {
                        it.copy(
                            overlay = BrowserOverlay.FolderPicker(
                                currentDir = dir,
                                stack = nextStack,
                                returnToUploadSources = sources,
                                returnToConfirm = backToConfirm,
                                isLoading = false,
                                error = err.message ?: "Could not open folder",
                            )
                        )
                    }
                }
            }
        }
    }

    private fun enqueueSelectedUpload() {
        val confirm = _state.value.overlay as? BrowserOverlay.ConfirmUpload ?: return
        _state.update { it.copy(overlay = BrowserOverlay.None, requestNotificationsEvent = true) }
        viewModelScope.launch {
            gateway.enqueueUpload(confirm.sources.map { it.ref }, confirm.destination)
                .onSuccess {
                    _state.update {
                        it.copy(
                            selectedRefs = emptySet(),
                            openTransfersEvent = true,
                            snackbarMessage = "Added to transfer queue",
                        )
                    }
                }
                .onFailure { err ->
                    showReconnectOrSnackbar(err, "Could not start upload")
                }
        }
    }

    private fun enqueueSelectedDownload() {
        val confirm = _state.value.overlay as? BrowserOverlay.ConfirmDownload ?: return
        _state.update { it.copy(overlay = BrowserOverlay.None, requestNotificationsEvent = true) }
        viewModelScope.launch {
            gateway.enqueueDownload(confirm.sources.map { it.ref })
                .onSuccess {
                    _state.update {
                        it.copy(
                            selectedRefs = emptySet(),
                            openTransfersEvent = true,
                            snackbarMessage = "Added to transfer queue",
                        )
                    }
                }
                .onFailure { err ->
                    showReconnectOrSnackbar(err, "Could not start download")
                }
        }
    }

    private fun showReconnectOrSnackbar(err: Throwable, fallback: String) {
        if (err is ReconnectRequiredException) {
            _state.update { it.copy(overlay = BrowserOverlay.ReconnectPrompt(err.reason, err.message)) }
        } else {
            _state.update { it.copy(snackbarMessage = err.message ?: fallback) }
        }
    }
}
