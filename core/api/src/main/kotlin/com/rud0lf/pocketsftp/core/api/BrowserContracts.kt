package com.rud0lf.pocketsftp.core.api

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

public enum class BrowserSortField {
    NAME,
    SIZE,
    DATE,
}

public data class FolderViewOptions(
    public val sortField: BrowserSortField = BrowserSortField.NAME,
    public val showHidden: Boolean = false,
)

public enum class PhoneAccessMode {
    ALL_FILES,
    PICKER_ONLY,
    NEEDS_PROMPT,
}

public interface BrowserGateway {
    public val allFilesFlavor: Boolean
    public val reconnectStatus: StateFlow<ReconnectStatus>
        get() = MutableStateFlow(ReconnectStatus.Idle)
    public fun cancelReconnect() {}
    public fun phoneAccessMode(): PhoneAccessMode
    public fun requestAllFilesAccess(): PermissionAction
    public fun markPhoneAccessPrompted()

    public suspend fun loadComputerRoot(): Result<Pair<NodeRef, String>>
    public suspend fun loadPhoneRoot(): Result<Pair<NodeRef, String>>
    public fun listFolder(ref: NodeRef): Flow<List<FileNode>>
    public suspend fun listFolderOnce(ref: NodeRef): Result<List<FileNode>>
    public suspend fun createFolder(parent: NodeRef, name: String): Result<FileNode>
    public suspend fun renameItem(ref: NodeRef, newName: String): Result<FileNode>
    public suspend fun moveItem(ref: NodeRef, newDir: NodeRef): Result<FileNode>
    public suspend fun deleteItems(refs: List<NodeRef>): Result<List<NodeRef>>

    public suspend fun loadViewOptions(): FolderViewOptions
    public suspend fun saveViewOptions(options: FolderViewOptions)
    public suspend fun loadPrimaryLabel(): String?

    public suspend fun loadUploadDestination(): Result<NodeRef>
    public suspend fun saveUploadDestination(dest: NodeRef)
    public suspend fun listRemoteFolders(dir: NodeRef): Result<List<FileNode>>
    public suspend fun enqueueUpload(sources: List<NodeRef>, destinationDir: NodeRef): Result<JobId>
    public suspend fun enqueueDownload(sources: List<NodeRef>): Result<JobId>
}

public object FolderSorter {
    public fun apply(
        items: List<FileNode>,
        options: FolderViewOptions,
    ): List<FileNode> {
        val visible = if (options.showHidden) items else items.filterNot { it.name.startsWith('.') }
        val comparator = when (options.sortField) {
            BrowserSortField.NAME -> compareBy<FileNode> { it.name.lowercase() }
            BrowserSortField.SIZE -> compareByDescending<FileNode> { it.size ?: -1L }.thenBy { it.name.lowercase() }
            BrowserSortField.DATE -> compareByDescending<FileNode> { it.modifiedAt?.epochSecond ?: -1L }.thenBy { it.name.lowercase() }
        }
        return visible.sortedWith(compareBy<FileNode> { it.kind != NodeKind.DIRECTORY }.then(comparator))
    }
}
