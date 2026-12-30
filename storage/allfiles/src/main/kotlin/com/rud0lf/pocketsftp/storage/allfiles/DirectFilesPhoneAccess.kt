package com.rud0lf.pocketsftp.storage.allfiles

import android.os.Environment
import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ByteReader
import com.rud0lf.pocketsftp.core.api.Capability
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
import com.rud0lf.pocketsftp.core.api.PhoneAccess
import com.rud0lf.pocketsftp.core.api.Recovery
import com.rud0lf.pocketsftp.core.api.ResumeToken
import com.rud0lf.pocketsftp.core.api.WriteSpec
import com.rud0lf.pocketsftp.core.api.WriteTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.RandomAccessFile
import java.nio.file.Files
import java.nio.file.LinkOption
import java.nio.file.StandardCopyOption
import java.time.Instant

/**
 * Direct internal storage [PhoneAccess] implementation isolated to `:storage:allfiles`
 * (included only in the `allFiles` build flavor, F009).
 */
class DirectFilesPhoneAccess(
    private val rootDir: File = Environment.getExternalStorageDirectory(),
) : PhoneAccess {
    override val fileSystem: FileSystem = DirectFileSystem(rootDir)
    override val requirement: Capability = Capability.ALL_FILES_ACCESS

    override val roots: Flow<List<FileNode>> = flow {
        val rootNode = FileNode(
            ref = NodeRef(fileSystem.id, rootDir.absolutePath),
            name = "Internal storage",
            kind = NodeKind.DIRECTORY,
            size = null,
            modifiedAt = Instant.ofEpochMilli(rootDir.lastModified()),
        )
        emit(listOf(rootNode))
    }.flowOn(Dispatchers.IO)
}

class DirectFileSystem(
    private val rootDir: File,
    override val id: FsId = FsId("phone:allfiles"),
) : FileSystem {

    override val capabilities: Set<FsCapability> = setOf(
        FsCapability.RESUME,
        FsCapability.ATOMIC_REPLACE,
        FsCapability.RENAME,
        FsCapability.MOVE,
        FsCapability.DELETE,
        FsCapability.CREATE_DIRECTORY,
        FsCapability.SET_MODIFIED_TIME,
        FsCapability.FSYNC,
    )

    private fun resolve(ref: NodeRef): File = File(ref.id)

    private fun File.toNode(): FileNode {
        val isLink = Files.isSymbolicLink(toPath())
        val kind = when {
            isLink -> NodeKind.SYMLINK
            isDirectory -> NodeKind.DIRECTORY
            isFile -> NodeKind.FILE
            else -> NodeKind.OTHER
        }
        return FileNode(
            ref = NodeRef(id, absolutePath),
            name = name.ifEmpty { rootDir.name },
            kind = kind,
            size = if (kind == NodeKind.FILE) length() else null,
            modifiedAt = Instant.ofEpochMilli(lastModified()),
        )
    }

    override fun list(dir: NodeRef): Flow<List<FileNode>> = flow {
        val target = resolve(dir)
        val children = target.listFiles()?.map { it.toNode() } ?: emptyList()
        emit(children)
    }.flowOn(Dispatchers.IO)

    override suspend fun stat(ref: NodeRef): FileNode? = withContext(Dispatchers.IO) {
        val f = resolve(ref)
        if (!Files.exists(f.toPath(), LinkOption.NOFOLLOW_LINKS)) null else f.toNode()
    }

    override suspend fun child(dir: NodeRef, name: String): FileNode? {
        require(PathNameValidator.isValidName(name)) { "Invalid name" }
        return stat(NodeRef(id, File(resolve(dir), name).absolutePath))
    }

    override suspend fun createDirectory(dir: NodeRef, name: String): FileNode = withContext(Dispatchers.IO) {
        require(PathNameValidator.isValidName(name)) { "Invalid name" }
        val target = File(resolve(dir), name)
        check(!target.exists()) { "A folder with this name exists" }
        check(target.mkdir()) { "Could not create folder: ${target.absolutePath}" }
        target.toNode()
    }

    override suspend fun rename(ref: NodeRef, newName: String): FileNode = withContext(Dispatchers.IO) {
        require(PathNameValidator.isValidName(newName)) { "Invalid name" }
        val source = resolve(ref)
        val target = File(source.parentFile ?: rootDir, newName)
        check(!target.exists()) { "Target already exists" }
        check(source.renameTo(target)) { "Could not rename" }
        target.toNode()
    }

    override suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode = withContext(Dispatchers.IO) {
        val source = resolve(ref)
        val target = File(resolve(newDir), source.name)
        check(!target.exists()) { "Target already exists" }
        Files.move(source.toPath(), target.toPath())
        target.toNode()
    }

    override suspend fun delete(ref: NodeRef): Unit = withContext(Dispatchers.IO) {
        val target = resolve(ref)
        deleteNoFollow(target)
    }

    private fun deleteNoFollow(file: File) {
        val path = file.toPath()
        if (!Files.exists(path, LinkOption.NOFOLLOW_LINKS)) return
        if (!Files.isSymbolicLink(path) && Files.isDirectory(path, LinkOption.NOFOLLOW_LINKS)) {
            file.listFiles()?.forEach { deleteNoFollow(it) }
        }
        Files.deleteIfExists(path)
    }

    override suspend fun openRead(ref: NodeRef, offset: Long): ByteReader = withContext(Dispatchers.IO) {
        val raf = RandomAccessFile(resolve(ref), "r")
        if (offset > 0) raf.seek(offset)
        object : ByteReader {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                withContext(Dispatchers.IO) { raf.read(buffer, offset, length) }
            override fun close() = raf.close()
        }
    }

    override suspend fun beginWrite(spec: WriteSpec): WriteTransaction = withContext(Dispatchers.IO) {
        require(PathNameValidator.isValidName(spec.name)) { "Invalid name" }
        val dir = resolve(spec.dir)
        val partName = ".${spec.name}.${spec.transferId}.part"
        val partFile = File(dir, partName)
        val targetFile = File(dir, spec.name)
        val token = spec.resumeToken ?: ResumeToken("${partFile.absolutePath}|${targetFile.absolutePath}")
        val raf = RandomAccessFile(partFile, "rw")
        val initialOffset = spec.resumeOffset.coerceIn(0L, raf.length())
        raf.setLength(initialOffset)
        raf.seek(initialOffset)

        object : WriteTransaction {
            override val token: ResumeToken = token
            override var offset: Long = initialOffset
                private set

            override suspend fun write(buffer: ByteArray, length: Int) = withContext(Dispatchers.IO) {
                raf.write(buffer, 0, length)
                offset += length
            }

            override suspend fun checkpoint(): Long = withContext(Dispatchers.IO) {
                raf.fd.sync()
                raf.filePointer
            }

            override suspend fun commit(mode: CommitMode): CommitResult = withContext(Dispatchers.IO) {
                try {
                    raf.fd.sync()
                    raf.close()
                    val expected = spec.expectedSize
                    if (expected != null && partFile.length() != expected) {
                        return@withContext CommitResult.Failed(
                            AppError.File(FileErrorCode.TEMPORARY_IO, partFile.absolutePath, "Size mismatch")
                        )
                    }
                    if (mode == CommitMode.FAIL_IF_EXISTS && targetFile.exists()) {
                        return@withContext CommitResult.AlreadyExists
                    }
                    spec.modifiedAt?.let { partFile.setLastModified(it.toEpochMilli()) }
                    try {
                        Files.move(
                            partFile.toPath(),
                            targetFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                            StandardCopyOption.ATOMIC_MOVE,
                        )
                    } catch (_: Exception) {
                        Files.move(
                            partFile.toPath(),
                            targetFile.toPath(),
                            StandardCopyOption.REPLACE_EXISTING,
                        )
                    }
                    CommitResult.Committed(targetFile.toNode())
                } catch (e: Exception) {
                    CommitResult.Failed(AppError.File(FileErrorCode.TEMPORARY_IO, targetFile.absolutePath, e.message))
                }
            }

            override suspend fun abort(): Unit = withContext(Dispatchers.IO) {
                try { raf.close() } catch (_: Exception) {}
                partFile.delete()
                Unit
            }

            override fun close() {
                try { raf.close() } catch (_: Exception) {}
            }
        }
    }

    override suspend fun recoverWrite(token: ResumeToken): Recovery = withContext(Dispatchers.IO) {
        val parts = token.value.split('|')
        if (parts.size != 2) return@withContext Recovery.Lost
        val partFile = File(parts[0])
        val targetFile = File(parts[1])
        when {
            targetFile.exists() -> Recovery.Committed(targetFile.toNode())
            partFile.exists() -> Recovery.Resumable(partFile.length())
            else -> Recovery.Lost
        }
    }
}
