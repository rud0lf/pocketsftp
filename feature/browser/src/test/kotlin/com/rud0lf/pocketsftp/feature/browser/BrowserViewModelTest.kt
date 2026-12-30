package com.rud0lf.pocketsftp.feature.browser

import androidx.lifecycle.SavedStateHandle
import com.rud0lf.pocketsftp.core.api.BrowserGateway
import com.rud0lf.pocketsftp.core.api.BrowserSortField
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FolderViewOptions
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PermissionAction
import com.rud0lf.pocketsftp.core.api.PhoneAccessMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BrowserViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val fs = FsId("test")
    private val root = NodeRef(fs, "/home/alex")

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private fun phoneHandle() = SavedStateHandle(mapOf(BrowserViewModel.ARG_INITIAL_TAB to BrowserViewModel.TAB_PHONE))
    private fun computerHandle() = SavedStateHandle(mapOf(BrowserViewModel.ARG_INITIAL_TAB to BrowserViewModel.TAB_COMPUTER))

    private class FakeBrowserGateway(
        private val rootRef: NodeRef,
        private val initialItems: MutableList<FileNode>,
        private val phoneRootRef: NodeRef = NodeRef(FsId("phone:allfiles"), "/storage/emulated/0"),
    ) : BrowserGateway {
        override val allFilesFlavor: Boolean = true
        var savedOptions: FolderViewOptions = FolderViewOptions()
        var phoneRootCalls = 0
        var computerRootCalls = 0
        override fun phoneAccessMode(): PhoneAccessMode = PhoneAccessMode.ALL_FILES
        override fun requestAllFilesAccess(): PermissionAction = PermissionAction.None
        override fun markPhoneAccessPrompted() = Unit
        override suspend fun loadComputerRoot(): Result<Pair<NodeRef, String>> {
            computerRootCalls += 1
            return Result.success(rootRef to "Home")
        }
        override suspend fun loadPhoneRoot(): Result<Pair<NodeRef, String>> {
            phoneRootCalls += 1
            return Result.success(phoneRootRef to "Internal")
        }
        override fun listFolder(ref: NodeRef): Flow<List<FileNode>> = emptyFlow()
        override suspend fun listFolderOnce(ref: NodeRef): Result<List<FileNode>> = Result.success(initialItems.toList())
        override suspend fun createFolder(parent: NodeRef, name: String): Result<FileNode> {
            val node = FileNode(NodeRef(parent.fs, "${parent.id}/$name"), name, NodeKind.DIRECTORY, null, Instant.now())
            initialItems += node
            return Result.success(node)
        }
        override suspend fun renameItem(ref: NodeRef, newName: String): Result<FileNode> {
            val idx = initialItems.indexOfFirst { it.ref == ref }
            val old = initialItems[idx]
            val updated = old.copy(name = newName, ref = NodeRef(ref.fs, "${rootRef.id}/$newName"))
            initialItems[idx] = updated
            return Result.success(updated)
        }
        override suspend fun moveItem(ref: NodeRef, newDir: NodeRef): Result<FileNode> = error("unused")
        override suspend fun deleteItems(refs: List<NodeRef>): Result<List<NodeRef>> {
            initialItems.removeAll { it.ref in refs }
            return Result.success(emptyList())
        }
        override suspend fun loadViewOptions(): FolderViewOptions = savedOptions
        override suspend fun saveViewOptions(options: FolderViewOptions) { savedOptions = options }
        override suspend fun loadPrimaryLabel(): String = "Home laptop"
        override suspend fun loadUploadDestination(): Result<NodeRef> = Result.success(rootRef)
        override suspend fun saveUploadDestination(dest: NodeRef) = Unit
        override suspend fun listRemoteFolders(dir: NodeRef): Result<List<FileNode>> =
            Result.success(initialItems.filter { it.kind == NodeKind.DIRECTORY })
        override suspend fun enqueueUpload(sources: List<NodeRef>, destinationDir: NodeRef): Result<com.rud0lf.pocketsftp.core.api.JobId> =
            Result.success(com.rud0lf.pocketsftp.core.api.JobId(1L))
        override suspend fun enqueueDownload(sources: List<NodeRef>): Result<com.rud0lf.pocketsftp.core.api.JobId> =
            Result.success(com.rud0lf.pocketsftp.core.api.JobId(2L))
    }

    @Test
    fun computerTabNeverLoadsPhoneRoot() = runTest {
        val gw = FakeBrowserGateway(root, mutableListOf())
        val vm = BrowserViewModel(gw, computerHandle())
        advanceUntilIdle()

        assertEquals(BrowserTab.COMPUTER, vm.state.value.tab)
        assertEquals(0, gw.phoneRootCalls)
        assertEquals(1, gw.computerRootCalls)
        assertEquals(root, vm.state.value.currentDir?.ref)
    }

    @Test
    fun hiddenFilesOffByDefaultAndFoldersFirst() = runTest {
        val items = mutableListOf(
            FileNode(NodeRef(fs, "/home/alex/z.txt"), "z.txt", NodeKind.FILE, 100L, Instant.now()),
            FileNode(NodeRef(fs, "/home/alex/.env"), ".env", NodeKind.FILE, 10L, Instant.now()),
            FileNode(NodeRef(fs, "/home/alex/Docs"), "Docs", NodeKind.DIRECTORY, null, Instant.now()),
        )
        val vm = BrowserViewModel(FakeBrowserGateway(root, items), phoneHandle())
        advanceUntilIdle()

        assertEquals(listOf("Docs", "z.txt"), vm.state.value.items.map { it.name })
        vm.onAction(BrowserAction.ToggleHidden(true))
        advanceUntilIdle()
        assertEquals(listOf("Docs", ".env", "z.txt"), vm.state.value.items.map { it.name })
    }

    @Test
    fun backClearsSelectionBeforeLeavingFolder() = runTest {
        val doc = FileNode(NodeRef(fs, "/home/alex/a.txt"), "a.txt", NodeKind.FILE, 200L, Instant.now())
        val vm = BrowserViewModel(FakeBrowserGateway(root, mutableListOf(doc)), computerHandle())
        advanceUntilIdle()

        vm.onAction(BrowserAction.ToggleSelect(doc))
        assertTrue(vm.state.value.isSelecting)
        assertTrue(vm.handleBack())
        assertFalse(vm.state.value.isSelecting)
    }

    @Test
    fun newFolderRejectsSlashAndDuplicate() = runTest {
        val docs = FileNode(NodeRef(fs, "/home/alex/Docs"), "Docs", NodeKind.DIRECTORY, null, Instant.now())
        val vm = BrowserViewModel(FakeBrowserGateway(root, mutableListOf(docs)), computerHandle())
        advanceUntilIdle()

        vm.onAction(BrowserAction.OpenNewFolder)
        vm.onAction(BrowserAction.NewFolderNameChanged("bad/name"))
        vm.onAction(BrowserAction.SubmitNewFolder)
        assertNotNull((vm.state.value.overlay as BrowserOverlay.NewFolder).error)

        vm.onAction(BrowserAction.NewFolderNameChanged("Docs"))
        vm.onAction(BrowserAction.SubmitNewFolder)
        assertNotNull((vm.state.value.overlay as BrowserOverlay.NewFolder).error)
    }

    @Test
    fun sortBySizeOrdersLargestFilesFirstAfterFolders() = runTest {
        val items = mutableListOf(
            FileNode(NodeRef(fs, "/home/alex/small.txt"), "small.txt", NodeKind.FILE, 10L, Instant.now()),
            FileNode(NodeRef(fs, "/home/alex/big.bin"), "big.bin", NodeKind.FILE, 5000L, Instant.now()),
            FileNode(NodeRef(fs, "/home/alex/Folder"), "Folder", NodeKind.DIRECTORY, null, Instant.now()),
        )
        val gw = FakeBrowserGateway(root, items)
        val vm = BrowserViewModel(gw, computerHandle())
        advanceUntilIdle()

        vm.onAction(BrowserAction.ChangeSort(BrowserSortField.SIZE))
        advanceUntilIdle()
        assertEquals(listOf("Folder", "big.bin", "small.txt"), vm.state.value.items.map { it.name })
        assertEquals(BrowserSortField.SIZE, gw.savedOptions.sortField)
    }

    @Test
    fun destinationPickerStartsAtSavedFolderWithFullRootBreadcrumbs() = runTest {
        val photos = NodeRef(fs, "/home/alex/Photos")
        val gw = FakeBrowserGateway(photos, mutableListOf())
        val vm = BrowserViewModel(gw, phoneHandle())
        advanceUntilIdle()

        vm.onAction(BrowserAction.OpenDestinationPicker)
        advanceUntilIdle()

        val picker = vm.state.value.overlay as BrowserOverlay.FolderPicker
        assertEquals(photos, picker.currentDir)
        assertEquals(listOf("/", "/home", "/home/alex", "/home/alex/Photos"), picker.stack.map { it.id })

        vm.onAction(BrowserAction.PickerJumpTo(0))
        advanceUntilIdle()
        val atRoot = vm.state.value.overlay as BrowserOverlay.FolderPicker
        assertEquals("/", atRoot.currentDir.id)
        assertEquals(listOf("/"), atRoot.stack.map { it.id })
    }

    @Test
    fun reconnectRequiredShowsPromptAndPreservesSelection() = runTest {
        val doc = FileNode(NodeRef(fs, "/phone/a.txt"), "a.txt", NodeKind.FILE, 200L, Instant.now())
        val baseGw = FakeBrowserGateway(root, mutableListOf(doc))
        val disconnectedGw = object : BrowserGateway by baseGw {
            override suspend fun loadUploadDestination(): Result<NodeRef> =
                Result.failure(
                    com.rud0lf.pocketsftp.core.api.ReconnectRequiredException(
                        com.rud0lf.pocketsftp.core.api.ReconnectReason.NO_SAVED_CREDENTIALS,
                        "Connection ended. Reconnect to continue.",
                    )
                )
        }
        val vm = BrowserViewModel(disconnectedGw, phoneHandle())
        advanceUntilIdle()

        vm.onAction(BrowserAction.ToggleSelect(doc))
        advanceUntilIdle()
        assertTrue(vm.state.value.isSelecting)

        vm.onAction(BrowserAction.OpenDestinationPicker)
        advanceUntilIdle()
        val prompt = vm.state.value.overlay as BrowserOverlay.ReconnectPrompt
        assertEquals(com.rud0lf.pocketsftp.core.api.ReconnectReason.NO_SAVED_CREDENTIALS, prompt.reason)
        // Selection is kept intact so the user doesn't have to re-select files after reconnecting.
        assertEquals(setOf(doc.ref), vm.state.value.selectedRefs)
    }
}
