package com.rud0lf.pocketsftp.core.api.testing

import com.rud0lf.pocketsftp.core.api.CommitMode
import com.rud0lf.pocketsftp.core.api.CommitResult
import com.rud0lf.pocketsftp.core.api.FileSystem
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.Recovery
import com.rud0lf.pocketsftp.core.api.WriteSpec
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

public abstract class FileSystemContractTest {
    protected abstract fun createFileSystem(): FileSystem
    protected abstract fun rootOf(fs: FileSystem): NodeRef

    @Test
    public fun createListRenameMoveDeleteDirectory() = runTest {
        val fs = createFileSystem()
        val root = rootOf(fs)

        val docs = fs.createDirectory(root, "Docs")
        val target = fs.createDirectory(root, "Archive")
        assertEquals(NodeKind.DIRECTORY, docs.kind)
        assertEquals(2, fs.list(root).first().size)

        val renamed = fs.rename(docs.ref, "Documents")
        assertEquals("Documents", renamed.name)
        assertNull(fs.child(root, "Docs"))
        assertNotNull(fs.child(root, "Documents"))

        val moved = fs.move(renamed.ref, target.ref)
        assertEquals(1, fs.list(target.ref).first().size)

        fs.delete(moved.ref)
        assertTrue(fs.list(target.ref).first().isEmpty())
    }

    @Test
    public fun safeWriteResumeCommitAndNoSilentOverwrite() = runTest {
        val fs = createFileSystem()
        val root = rootOf(fs)
        val modified = Instant.ofEpochSecond(1_736_899_200L)
        val payload = "Hello PocketSFTP!".repeat(10).toByteArray()

        // Write first part and leave uncommitted (simulate process stop closing handle)
        val resumeToken = fs.beginWrite(
            WriteSpec(
                dir = root,
                name = "note.txt",
                expectedSize = payload.size.toLong(),
                modifiedAt = modified,
                transferId = "t1",
            )
        ).use { tx1 ->
            tx1.write(payload.copyOfRange(0, 20), 20)
            assertEquals(20L, tx1.checkpoint())
            assertNull(fs.child(root, "note.txt"))
            tx1.token
        }

        val recovery = fs.recoverWrite(resumeToken)
        assertEquals(Recovery.Resumable(20L), recovery)

        // Resume and commit
        val commit1 = fs.beginWrite(
            WriteSpec(
                dir = root,
                name = "note.txt",
                expectedSize = payload.size.toLong(),
                modifiedAt = modified,
                transferId = "t1",
                resumeToken = resumeToken,
                resumeOffset = 10L,
            )
        ).use { tx2 ->
            val rest = payload.copyOfRange(10, payload.size)
            tx2.write(rest, rest.size)
            tx2.commit(CommitMode.FAIL_IF_EXISTS)
        }
        assertTrue(commit1 is CommitResult.Committed)
        val committed = (commit1 as CommitResult.Committed).node
        assertEquals(modified, committed.modifiedAt)

        // Read back and verify exact contents
        val actual = ByteArray(payload.size)
        fs.openRead(committed.ref, 0L).use { reader ->
            var total = 0
            while (total < actual.size) {
                val n = reader.read(actual, total, actual.size - total)
                if (n < 0) break
                total += n
            }
            assertEquals(payload.size, total)
        }
        assertArrayEquals(payload, actual)

        // Refuses overwrite when FAIL_IF_EXISTS
        val overwriteResult = fs.beginWrite(
            WriteSpec(
                dir = root,
                name = "note.txt",
                expectedSize = 3L,
                modifiedAt = modified,
                transferId = "t2",
            )
        ).use { tx3 ->
            tx3.write("abc".toByteArray(), 3)
            tx3.commit(CommitMode.FAIL_IF_EXISTS)
        }
        assertEquals(CommitResult.AlreadyExists, overwriteResult)
    }

    @Test(expected = IllegalArgumentException::class)
    public fun rejectsSlashInDirectoryName() = runTest {
        val fs = createFileSystem()
        fs.createDirectory(rootOf(fs), "bad/name")
    }
}
