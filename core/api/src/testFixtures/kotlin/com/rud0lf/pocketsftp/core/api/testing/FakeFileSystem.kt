package com.rud0lf.pocketsftp.core.api.testing

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ByteReader
import com.rud0lf.pocketsftp.core.api.CommitMode
import com.rud0lf.pocketsftp.core.api.CommitResult
import com.rud0lf.pocketsftp.core.api.FileErrorCode
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FileSystem
import com.rud0lf.pocketsftp.core.api.FsCapability
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PathNameValidator
import com.rud0lf.pocketsftp.core.api.Recovery
import com.rud0lf.pocketsftp.core.api.ResumeToken
import com.rud0lf.pocketsftp.core.api.WriteSpec
import com.rud0lf.pocketsftp.core.api.WriteTransaction
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import java.io.ByteArrayOutputStream
import java.time.Instant

public class FakeFileSystem(
    public override val id: FsId = FsId("fake"),
    public override val capabilities: Set<FsCapability> = FsCapability.entries.toSet(),
    public val rootRef: NodeRef = NodeRef(id, "/"),
) : FileSystem {

    private data class Entry(
        val ref: NodeRef,
        var parentPath: String?,
        var name: String,
        val kind: NodeKind,
        var data: ByteArray = ByteArray(0),
        var modifiedAt: Instant = Instant.now(),
    ) {
        fun path(): String = when (parentPath) {
            null -> "/"
            "/" -> "/$name"
            else -> "$parentPath/$name"
        }

        fun toNode(): FileNode = FileNode(
            ref = NodeRef(ref.fs, path()),
            name = name,
            kind = kind,
            size = if (kind == NodeKind.FILE) data.size.toLong() else null,
            modifiedAt = modifiedAt,
        )
    }

    private data class PendingWrite(
        val spec: WriteSpec,
        val stream: ByteArrayOutputStream = ByteArrayOutputStream(),
        var committedNode: FileNode? = null,
        var aborted: Boolean = false,
    )

    private val entries = LinkedHashMap<String, Entry>().apply {
        put("/", Entry(rootRef, null, "", NodeKind.DIRECTORY))
    }
    private val pending = LinkedHashMap<ResumeToken, PendingWrite>()
    private val version = MutableStateFlow(0)

    private fun bump() {
        version.value += 1
    }

    private fun requireValidName(name: String) {
        if (!PathNameValidator.isValidName(name)) {
            throw IllegalArgumentException("Invalid name: $name")
        }
    }

    public fun seedFile(parent: NodeRef, name: String, bytes: ByteArray, modifiedAt: Instant = Instant.now()): FileNode {
        requireValidName(name)
        val path = childPath(parent.id, name)
        val entry = Entry(NodeRef(id, path), parent.id, name, NodeKind.FILE, bytes.copyOf(), modifiedAt)
        entries[path] = entry
        bump()
        return entry.toNode()
    }

    public fun readBytes(ref: NodeRef): ByteArray {
        val entry = entries[ref.id] ?: throw NoSuchElementException("Not found: ${ref.id}")
        return entry.data.copyOf()
    }

    private fun childPath(dir: String, name: String): String =
        if (dir == "/") "/$name" else "$dir/$name"

    override fun list(dir: NodeRef): Flow<List<FileNode>> = version.map {
        entries.values
            .filter { it.parentPath == dir.id }
            .map { it.toNode() }
            .sortedWith(compareBy<FileNode> { it.kind != NodeKind.DIRECTORY }.thenBy { it.name.lowercase() })
    }

    override suspend fun stat(ref: NodeRef): FileNode? = entries[ref.id]?.toNode()

    override suspend fun child(dir: NodeRef, name: String): FileNode? =
        entries[childPath(dir.id, name)]?.toNode()

    override suspend fun createDirectory(dir: NodeRef, name: String): FileNode {
        requireValidName(name)
        check(dir.id in entries && entries[dir.id]!!.kind == NodeKind.DIRECTORY) { "Parent not a directory: ${dir.id}" }
        val path = childPath(dir.id, name)
        check(path !in entries) { "Already exists: $path" }
        val entry = Entry(NodeRef(id, path), dir.id, name, NodeKind.DIRECTORY)
        entries[path] = entry
        bump()
        return entry.toNode()
    }

    override suspend fun rename(ref: NodeRef, newName: String): FileNode {
        requireValidName(newName)
        val entry = entries[ref.id] ?: throw NoSuchElementException("Not found: ${ref.id}")
        val parent = requireNotNull(entry.parentPath) { "Cannot rename root" }
        val newPath = childPath(parent, newName)
        check(newPath !in entries) { "Target already exists: $newPath" }
        return relocate(entry, parent, newName)
    }

    override suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode {
        val entry = entries[ref.id] ?: throw NoSuchElementException("Not found: ${ref.id}")
        check(newDir.id in entries && entries[newDir.id]!!.kind == NodeKind.DIRECTORY) { "Target not a directory: ${newDir.id}" }
        val newPath = childPath(newDir.id, entry.name)
        check(newPath !in entries) { "Target already exists: $newPath" }
        return relocate(entry, newDir.id, entry.name)
    }

    private fun relocate(entry: Entry, newParent: String, newName: String): FileNode {
        val oldPath = entry.path()
        val newPath = childPath(newParent, newName)
        entries.remove(oldPath)
        entry.parentPath = newParent
        entry.name = newName
        entries[newPath] = entry

        if (entry.kind == NodeKind.DIRECTORY) {
            val prefix = "$oldPath/"
            val children = entries.keys.filter { it.startsWith(prefix) }.toList()
            children.forEach { oldChildPath ->
                val child = entries.remove(oldChildPath)!!
                val updatedParent = newPath + child.parentPath!!.removePrefix(oldPath)
                child.parentPath = updatedParent
                entries[child.path()] = child
            }
        }
        bump()
        return entry.toNode()
    }

    override suspend fun delete(ref: NodeRef) {
        val entry = entries[ref.id] ?: return
        check(entry.parentPath != null) { "Cannot delete root" }
        if (entry.kind == NodeKind.DIRECTORY) {
            check(entries.values.none { it.parentPath == ref.id }) { "Directory not empty: ${ref.id}" }
        }
        entries.remove(ref.id)
        bump()
    }

    override suspend fun openRead(ref: NodeRef, offset: Long): ByteReader {
        val entry = entries[ref.id] ?: throw NoSuchElementException("Not found: ${ref.id}")
        require(entry.kind == NodeKind.FILE) { "Not a file: ${ref.id}" }
        var pos = offset.toInt().coerceIn(0, entry.data.size)
        return object : ByteReader {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (pos >= entry.data.size) return -1
                val count = minOf(length, entry.data.size - pos)
                System.arraycopy(entry.data, pos, buffer, offset, count)
                pos += count
                return count
            }

            override fun close() = Unit
        }
    }

    override suspend fun beginWrite(spec: WriteSpec): WriteTransaction {
        requireValidName(spec.name)
        val token = spec.resumeToken ?: ResumeToken("fake:${spec.transferId}:${spec.name}")
        val pw = pending.getOrPut(token) { PendingWrite(spec) }
        val existingBytes = pw.stream.toByteArray()
        val startOffset = spec.resumeOffset.coerceIn(0, existingBytes.size.toLong())
        if (startOffset < existingBytes.size.toLong()) {
            pw.stream.reset()
            pw.stream.write(existingBytes, 0, startOffset.toInt())
        }

        return object : WriteTransaction {
            override val token: ResumeToken = token
            override var offset: Long = startOffset
                private set

            override suspend fun write(buffer: ByteArray, length: Int) {
                check(!pw.aborted && pw.committedNode == null) { "Transaction already closed" }
                pw.stream.write(buffer, 0, length)
                offset += length
            }

            override suspend fun checkpoint(): Long = pw.stream.size().toLong()

            override suspend fun commit(mode: CommitMode): CommitResult {
                if (pw.aborted) {
                    return CommitResult.Failed(AppError.File(FileErrorCode.TEMPORARY_IO, detail = "Aborted"))
                }
                val bytes = pw.stream.toByteArray()
                val expected = spec.expectedSize
                if (expected != null && bytes.size.toLong() != expected) {
                    return CommitResult.Failed(
                        AppError.File(
                            FileErrorCode.TEMPORARY_IO,
                            detail = "Size mismatch: expected $expected, got ${bytes.size}",
                        )
                    )
                }
                val targetPath = childPath(spec.dir.id, spec.name)
                if (mode == CommitMode.FAIL_IF_EXISTS && targetPath in entries) {
                    return CommitResult.AlreadyExists
                }
                val entry = Entry(
                    ref = NodeRef(id, targetPath),
                    parentPath = spec.dir.id,
                    name = spec.name,
                    kind = NodeKind.FILE,
                    data = bytes,
                    modifiedAt = spec.modifiedAt ?: Instant.now(),
                )
                entries[targetPath] = entry
                val node = entry.toNode()
                pw.committedNode = node
                bump()
                return CommitResult.Committed(node)
            }

            override suspend fun abort() {
                pw.aborted = true
                pending.remove(token)
            }

            override fun close() = Unit
        }
    }

    override suspend fun recoverWrite(token: ResumeToken): Recovery {
        val pw = pending[token] ?: return Recovery.Lost
        val committed = pw.committedNode
        return if (committed != null) {
            Recovery.Committed(committed)
        } else {
            Recovery.Resumable(pw.stream.size().toLong())
        }
    }
}
