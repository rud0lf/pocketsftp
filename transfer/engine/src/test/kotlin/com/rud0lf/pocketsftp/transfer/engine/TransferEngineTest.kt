package com.rud0lf.pocketsftp.transfer.engine

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.FileSystemResolver
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.ItemId
import com.rud0lf.pocketsftp.core.api.JobId
import com.rud0lf.pocketsftp.core.api.JobSummary
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.Target
import com.rud0lf.pocketsftp.core.api.TransferDirection
import com.rud0lf.pocketsftp.core.api.TransferItem
import com.rud0lf.pocketsftp.core.api.TransferJobRecord
import com.rud0lf.pocketsftp.core.api.TransferRequest
import com.rud0lf.pocketsftp.core.api.TransferState
import com.rud0lf.pocketsftp.core.api.TransferStore
import com.rud0lf.pocketsftp.core.api.testing.FakeFileSystem
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

class TransferReducerTest {
    @Test
    fun coversEveryStateTransition() {
        val tempErr = AppError.Connection(ConnectionError.TIMEOUT)
        assertEquals(TransferState.ACTIVE, TransferReducer.reduce(TransferState.QUEUED, TransferEvent.Start))
        assertEquals(TransferState.PAUSED, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.Pause))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.PAUSED, TransferEvent.Resume))
        assertEquals(TransferState.WAITING_NETWORK, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.NetworkLost))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.WAITING_NETWORK, TransferEvent.NetworkRestored))
        assertEquals(TransferState.CONFLICT, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.ConflictDetected))
        assertEquals(TransferState.SKIPPED, TransferReducer.reduce(TransferState.CONFLICT, TransferEvent.ConflictResolved(ConflictChoice.SKIP)))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.CONFLICT, TransferEvent.ConflictResolved(ConflictChoice.KEEP_BOTH)))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.CONFLICT, TransferEvent.ConflictResolved(ConflictChoice.REPLACE)))
        assertEquals(TransferState.DONE, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.Completed))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.RetryScheduled(tempErr)))
        assertEquals(TransferState.FAILED, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.Failed(tempErr)))
        assertEquals(TransferState.QUEUED, TransferReducer.reduce(TransferState.FAILED, TransferEvent.RetryRequested))
        assertEquals(TransferState.CANCELLED, TransferReducer.reduce(TransferState.QUEUED, TransferEvent.Cancel))
        assertEquals(TransferState.CANCELLED, TransferReducer.reduce(TransferState.ACTIVE, TransferEvent.Cancel))
        assertEquals(TransferState.CANCELLED, TransferReducer.reduce(TransferState.PAUSED, TransferEvent.Cancel))
        assertEquals(TransferState.CANCELLED, TransferReducer.reduce(TransferState.WAITING_NETWORK, TransferEvent.Cancel))
        assertEquals(TransferState.CANCELLED, TransferReducer.reduce(TransferState.CONFLICT, TransferEvent.Cancel))
        // Terminal DONE cannot be cancelled or paused
        assertEquals(TransferState.DONE, TransferReducer.reduce(TransferState.DONE, TransferEvent.Cancel))
        assertEquals(TransferState.DONE, TransferReducer.reduce(TransferState.DONE, TransferEvent.Pause))
    }

    @Test
    fun conflictNameGeneratorFormatsExtensionsAndDotfiles() = runTest {
        assertEquals("report (1).pdf", ConflictNameGenerator.candidate("report.pdf", 1))
        assertEquals("README (2)", ConflictNameGenerator.candidate("README", 2))
        assertEquals(".env (1)", ConflictNameGenerator.candidate(".env", 1))
        val taken = setOf("a (1).txt", "a (2).txt")
        assertEquals("a (3).txt", ConflictNameGenerator.findAvailable("a.txt") { it in taken })
    }
}

class TransferEngineTest {
    private class InMemoryTransferStore : TransferStore {
        private var nextJobId = 1L
        private var nextItemId = 1L
        private val jobMap = LinkedHashMap<JobId, TransferJobRecord>()
        private val itemList = MutableStateFlow<List<TransferItem>>(emptyList())

        override val jobs: Flow<List<JobSummary>> = itemList.map { items ->
            jobMap.values.map { job ->
                val ji = items.filter { it.jobId == job.id }
                JobSummary(
                    id = job.id,
                    profileId = job.profileId,
                    direction = job.direction,
                    destinationLabel = job.destinationDir.id,
                    totalItems = ji.size,
                    doneItems = ji.count { it.state == TransferState.DONE },
                    skippedItems = ji.count { it.state == TransferState.SKIPPED },
                    failedItems = ji.count { it.state == TransferState.FAILED },
                    state = ji.firstOrNull()?.state ?: TransferState.QUEUED,
                    createdAt = job.createdAt,
                )
            }
        }

        override fun items(job: JobId): Flow<List<TransferItem>> =
            itemList.map { list -> list.filter { it.jobId == job } }

        override fun allItems(): Flow<List<TransferItem>> = itemList

        override suspend fun saveJob(request: TransferRequest, initialItems: List<TransferItem>): JobId {
            val jid = JobId(nextJobId++)
            jobMap[jid] = TransferJobRecord(
                id = jid,
                profileId = request.profileId,
                direction = request.direction,
                destinationDir = request.destinationDir,
                defaultConflictChoice = request.defaultConflictChoice,
                createdAt = Instant.now(),
            )
            val created = initialItems.map { it.copy(id = ItemId(nextItemId++), jobId = jid) }
            itemList.value = itemList.value + created
            return jid
        }

        override suspend fun getJob(id: JobId): TransferJobRecord? = jobMap[id]
        override suspend fun getItem(id: ItemId): TransferItem? = itemList.value.firstOrNull { it.id == id }
        override suspend fun itemsSnapshot(job: JobId): List<TransferItem> = itemList.value.filter { it.jobId == job }
        override suspend fun updateItem(item: TransferItem) {
            itemList.value = itemList.value.map { if (it.id == item.id) item else it }
        }
        override suspend fun updateJobDefaultChoice(job: JobId, choice: ConflictChoice) {
            jobMap[job]?.let { jobMap[job] = it.copy(defaultConflictChoice = choice) }
        }
        override suspend fun activeItems(): List<TransferItem> = itemList.value.filter { it.state == TransferState.ACTIVE }
        override suspend fun queuedItems(): List<TransferItem> = itemList.value.filter { it.state == TransferState.QUEUED }
        override suspend fun clearFinished() {
            val keep = itemList.value.filter {
                it.state !in setOf(TransferState.DONE, TransferState.SKIPPED, TransferState.FAILED, TransferState.CANCELLED)
            }
            itemList.value = keep
            val keepJobs = keep.map { it.jobId }.toSet()
            jobMap.keys.retainAll(keepJobs)
        }
    }

    @Test
    fun transfersFilePreservingBytesAndModifiedTime() = runTest {
        val phone = FakeFileSystem(id = FsId("phone"))
        val computer = FakeFileSystem(id = FsId("sftp"))
        val mtime = Instant.ofEpochSecond(1_736_899_200L)
        val bytes = "PocketSFTP transfer payload".repeat(50).toByteArray()
        val src = phone.seedFile(phone.rootRef, "photo.jpg", bytes, modifiedAt = mtime)

        val store = InMemoryTransferStore()
        val resolver = FileSystemResolver { fsId -> if (fsId == phone.id) phone else computer }
        val engine = TransferEngine(store, resolver, retryBaseDelayMs = 1L)

        val jobId = engine.enqueue(
            TransferRequest(ProfileId(1), TransferDirection.UPLOAD, listOf(src.ref), computer.rootRef)
        )

        val doneItem = store.items(jobId).first { it.isNotEmpty() && it.first().state == TransferState.DONE }.first()
        assertEquals(TransferState.DONE, doneItem.state)
        val copied = computer.child(computer.rootRef, "photo.jpg")!!
        assertArrayEquals(bytes, computer.readBytes(copied.ref))
        assertEquals(mtime, copied.modifiedAt)
    }

    @Test
    fun conflictParksItemAndKeepBothNeverOverwritesExisting() = runTest {
        val phone = FakeFileSystem(id = FsId("phone"))
        val computer = FakeFileSystem(id = FsId("sftp"))
        val newBytes = "NEW-FILE".toByteArray()
        val oldBytes = "OLD-FILE".toByteArray()
        val src = phone.seedFile(phone.rootRef, "report.pdf", newBytes)
        val existing = computer.seedFile(computer.rootRef, "report.pdf", oldBytes)

        val store = InMemoryTransferStore()
        val resolver = FileSystemResolver { fsId -> if (fsId == phone.id) phone else computer }
        val engine = TransferEngine(store, resolver, retryBaseDelayMs = 1L)

        val jobId = engine.enqueue(
            TransferRequest(ProfileId(1), TransferDirection.UPLOAD, listOf(src.ref), computer.rootRef)
        )

        val parked = store.items(jobId).first { it.isNotEmpty() && it.first().state == TransferState.CONFLICT }.first()
        assertArrayEquals(oldBytes, computer.readBytes(existing.ref))

        engine.resolve(parked.id, ConflictChoice.KEEP_BOTH, applyToJob = false)
        val done = store.items(jobId).first { it.first().state == TransferState.DONE }.first()
        assertEquals("report (1).pdf", done.destinationName)
        assertArrayEquals(oldBytes, computer.readBytes(existing.ref))
        assertArrayEquals(newBytes, computer.readBytes(computer.child(computer.rootRef, "report (1).pdf")!!.ref))
    }

    @Test
    fun cancelMarksQueuedItemCancelled() = runTest {
        val phone = FakeFileSystem(id = FsId("phone"))
        val computer = FakeFileSystem(id = FsId("sftp"))
        val src = phone.seedFile(phone.rootRef, "big.bin", ByteArray(16))

        val store = InMemoryTransferStore()
        val resolver = FileSystemResolver { fsId -> if (fsId == phone.id) phone else computer }
        val engine = TransferEngine(store, resolver, maxConcurrency = 1)
        val jid = store.saveJob(
            TransferRequest(ProfileId(1), TransferDirection.UPLOAD, listOf(src.ref), computer.rootRef),
            listOf(
                TransferItem(
                    ItemId(0), JobId(0), src.ref, computer.rootRef, "big.bin", 16L, null, 0L, null,
                    TransferState.PAUSED, null, 0, null
                )
            ),
        )
        val item = store.itemsSnapshot(jid).first()
        engine.cancel(Target.Item(item.id))
        assertTrue(store.getItem(item.id)?.state == TransferState.CANCELLED)
    }

    @Test
    fun folderTransferPreservesNestedAndEmptyFolders() = runTest {
        val phone = FakeFileSystem(id = FsId("phone"))
        val computer = FakeFileSystem(id = FsId("sftp"))
        val project = phone.createDirectory(phone.rootRef, "Project")
        val sub = phone.createDirectory(project.ref, "docs")
        phone.createDirectory(project.ref, "empty")
        phone.seedFile(sub.ref, "readme.md", "# Hi".toByteArray())

        val store = InMemoryTransferStore()
        val resolver = FileSystemResolver { fsId -> if (fsId == phone.id) phone else computer }
        val engine = TransferEngine(store, resolver, retryBaseDelayMs = 1L)

        val jid = engine.enqueue(
            TransferRequest(ProfileId(1), TransferDirection.UPLOAD, listOf(project.ref), computer.rootRef)
        )
        val done = store.items(jid).first { it.isNotEmpty() && it.all { i -> i.state == TransferState.DONE } }
        assertEquals(1, done.size)

        val remoteProject = computer.child(computer.rootRef, "Project")!!
        val remoteEmpty = computer.child(remoteProject.ref, "empty")
        val remoteDocs = computer.child(remoteProject.ref, "docs")!!
        val remoteFile = computer.child(remoteDocs.ref, "readme.md")!!
        assertTrue(remoteEmpty != null)
        assertArrayEquals("# Hi".toByteArray(), computer.readBytes(remoteFile.ref))
    }
}
