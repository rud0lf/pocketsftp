package com.rud0lf.pocketsftp.protocol.sftp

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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import net.schmizz.sshj.sftp.FileAttributes
import net.schmizz.sshj.sftp.FileMode
import net.schmizz.sshj.sftp.OpenMode
import net.schmizz.sshj.sftp.PacketType
import net.schmizz.sshj.sftp.RemoteResourceInfo
import net.schmizz.sshj.sftp.Response
import net.schmizz.sshj.sftp.SFTPClient
import net.schmizz.sshj.sftp.SFTPException
import java.time.Instant
import java.util.EnumSet
import java.util.concurrent.TimeUnit

class SftpFileSystem(
    override val id: FsId,
    private val sftp: SFTPClient,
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

    suspend fun canonicalHome(): NodeRef = withContext(Dispatchers.IO) {
        NodeRef(id, sftp.canonicalize("."))
    }

    override fun list(dir: NodeRef): Flow<List<FileNode>> = flow {
        emit(listOnce(dir))
    }.flowOn(Dispatchers.IO)

    suspend fun listOnce(dir: NodeRef): List<FileNode> = withContext(Dispatchers.IO) {
        try {
            sftp.ls(dir.id).mapNotNull { info ->
                if (!PathNameValidator.isValidName(info.name)) return@mapNotNull null
                info.toNode()
            }
        } catch (e: SFTPException) {
            throw SftpFileException(mapSftpError(e, dir.id))
        }
    }

    override suspend fun stat(ref: NodeRef): FileNode? = withContext(Dispatchers.IO) {
        try {
            val attrs = sftp.lstat(ref.id)
            val name = ref.id.substringAfterLast('/').ifEmpty { "/" }
            FileNode(
                ref = ref,
                name = name,
                kind = attrs.type.toNodeKind(),
                size = if (attrs.type == FileMode.Type.REGULAR) attrs.size else null,
                modifiedAt = Instant.ofEpochSecond(attrs.mtime),
            )
        } catch (e: SFTPException) {
            if (e.statusCode == Response.StatusCode.NO_SUCH_FILE) null
            else throw SftpFileException(mapSftpError(e, ref.id))
        }
    }

    override suspend fun child(dir: NodeRef, name: String): FileNode? {
        require(PathNameValidator.isValidName(name)) { "Invalid name" }
        return stat(NodeRef(id, joinPath(dir.id, name)))
    }

    override suspend fun createDirectory(dir: NodeRef, name: String): FileNode = withContext(Dispatchers.IO) {
        if (!PathNameValidator.isValidName(name)) {
            throw SftpFileException(AppError.File(FileErrorCode.INVALID_NAME, dir.id))
        }
        val targetPath = joinPath(dir.id, name)
        if (stat(NodeRef(id, targetPath)) != null) {
            throw SftpFileException(AppError.File(FileErrorCode.ALREADY_EXISTS, targetPath))
        }
        try {
            sftp.mkdir(targetPath)
            stat(NodeRef(id, targetPath))
                ?: FileNode(NodeRef(id, targetPath), name, NodeKind.DIRECTORY, null, Instant.now())
        } catch (e: SFTPException) {
            throw SftpFileException(mapSftpError(e, targetPath))
        }
    }

    override suspend fun rename(ref: NodeRef, newName: String): FileNode = withContext(Dispatchers.IO) {
        if (!PathNameValidator.isValidName(newName)) {
            throw SftpFileException(AppError.File(FileErrorCode.INVALID_NAME, ref.id))
        }
        val parent = ref.id.substringBeforeLast('/').ifEmpty { "/" }
        val targetPath = joinPath(parent, newName)
        if (targetPath == ref.id) {
            return@withContext stat(ref) ?: throw SftpFileException(AppError.File(FileErrorCode.NOT_FOUND, ref.id))
        }
        if (stat(NodeRef(id, targetPath)) != null) {
            throw SftpFileException(AppError.File(FileErrorCode.ALREADY_EXISTS, targetPath))
        }
        try {
            sftp.rename(ref.id, targetPath)
            stat(NodeRef(id, targetPath))
                ?: FileNode(NodeRef(id, targetPath), newName, NodeKind.FILE, null, Instant.now())
        } catch (e: SFTPException) {
            throw SftpFileException(mapSftpError(e, targetPath))
        }
    }

    override suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode = withContext(Dispatchers.IO) {
        val name = ref.id.substringAfterLast('/')
        if (!PathNameValidator.isValidName(name)) {
            throw SftpFileException(AppError.File(FileErrorCode.INVALID_NAME, ref.id))
        }
        val targetPath = joinPath(newDir.id, name)
        if (targetPath == ref.id) {
            return@withContext stat(ref) ?: throw SftpFileException(AppError.File(FileErrorCode.NOT_FOUND, ref.id))
        }
        if (stat(NodeRef(id, targetPath)) != null) {
            throw SftpFileException(AppError.File(FileErrorCode.ALREADY_EXISTS, targetPath))
        }
        try {
            sftp.rename(ref.id, targetPath)
            stat(NodeRef(id, targetPath))
                ?: FileNode(NodeRef(id, targetPath), name, NodeKind.FILE, null, Instant.now())
        } catch (e: SFTPException) {
            throw SftpFileException(mapSftpError(e, targetPath))
        }
    }

    override suspend fun delete(ref: NodeRef): Unit = withContext(Dispatchers.IO) {
        try {
            val attrs = sftp.lstat(ref.id)
            if (attrs.type == FileMode.Type.DIRECTORY) {
                deleteDirectoryRecursive(ref.id)
            } else {
                sftp.rm(ref.id)
            }
        } catch (e: SFTPException) {
            if (e.statusCode != Response.StatusCode.NO_SUCH_FILE) {
                throw SftpFileException(mapSftpError(e, ref.id))
            }
        }
    }

    private fun deleteDirectoryRecursive(path: String) {
        val children = sftp.ls(path)
        for (child in children) {
            if (!PathNameValidator.isValidName(child.name)) continue
            val childPath = child.path
            if (child.attributes.type == FileMode.Type.DIRECTORY) {
                deleteDirectoryRecursive(childPath)
            } else {
                sftp.rm(childPath)
            }
        }
        sftp.rmdir(path)
    }

    override suspend fun openRead(ref: NodeRef, offset: Long): ByteReader = withContext(Dispatchers.IO) {
        val rf = sftp.open(ref.id, EnumSet.of(OpenMode.READ))
        var pos = offset
        object : ByteReader {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                withContext(Dispatchers.IO) {
                    val count = rf.read(pos, buffer, offset, length)
                    if (count > 0) pos += count
                    count
                }

            override fun close() {
                rf.close()
            }
        }
    }

    override suspend fun beginWrite(spec: WriteSpec): WriteTransaction = withContext(Dispatchers.IO) {
        if (!PathNameValidator.isValidName(spec.name)) {
            throw SftpFileException(AppError.File(FileErrorCode.INVALID_NAME, spec.dir.id))
        }
        val engine = sftp.sftpEngine
        val partName = ".${spec.name}.${spec.transferId}.part"
        val partPath = joinPath(spec.dir.id, partName)
        val targetPath = joinPath(spec.dir.id, spec.name)
        val token = spec.resumeToken ?: ResumeToken("$partPath|$targetPath")

        val isResume = spec.resumeToken != null && spec.resumeOffset > 0L
        val openModes = if (isResume) {
            EnumSet.of(OpenMode.WRITE, OpenMode.CREAT)
        } else {
            EnumSet.of(OpenMode.WRITE, OpenMode.CREAT, OpenMode.TRUNC)
        }
        val handle = engine.request(
            engine.newRequest(PacketType.OPEN)
                .putString(partPath)
                .putUInt32(OpenMode.toMask(openModes).toLong())
                .putUInt32(0)
        ).retrieve(IO_TIMEOUT_SEC, TimeUnit.SECONDS)
            .ensurePacketTypeIs(PacketType.HANDLE)
            .readBytes()

        var pos = if (isResume) spec.resumeOffset else 0L
        var closed = false

        fun closeHandle() {
            if (closed) return
            closed = true
            runCatching {
                engine.request(engine.newRequest(PacketType.CLOSE).putBytes(handle))
                    .retrieve(IO_TIMEOUT_SEC, TimeUnit.SECONDS)
                    .ensureStatusPacketIsOK()
            }
        }

        fun tryFsync() {
            runCatching {
                val req = engine.newExtendedRequest("fsync@openssh.com").putBytes(handle)
                engine.request(req).retrieve(IO_TIMEOUT_SEC, TimeUnit.SECONDS).ensureStatusPacketIsOK()
            }
        }

        object : WriteTransaction {
            override val token: ResumeToken = token
            override val offset: Long get() = pos

            override suspend fun write(buffer: ByteArray, length: Int) = withContext(Dispatchers.IO) {
                var written = 0
                while (written < length) {
                    val chunk = minOf(SFTP_CHUNK_SIZE, length - written)
                    engine.request(
                        engine.newRequest(PacketType.WRITE)
                            .putBytes(handle)
                            .putUInt64(pos)
                            .putBytes(buffer, written, chunk)
                    ).retrieve(IO_TIMEOUT_SEC, TimeUnit.SECONDS).ensureStatusPacketIsOK()
                    pos += chunk
                    written += chunk
                }
            }

            override suspend fun checkpoint(): Long = withContext(Dispatchers.IO) {
                tryFsync()
                pos
            }

            override suspend fun commit(mode: CommitMode): CommitResult = withContext(Dispatchers.IO) {
                try {
                    spec.modifiedAt?.let { instant ->
                        val sec = instant.epochSecond
                        runCatching {
                            sftp.setattr(
                                partPath,
                                FileAttributes.Builder().withAtimeMtime(sec, sec).build()
                            )
                        }
                    }
                    tryFsync()
                    closeHandle()

                    val partNode = stat(NodeRef(id, partPath))
                        ?: return@withContext CommitResult.Failed(
                            AppError.File(FileErrorCode.NOT_FOUND, partPath, "Temporary file missing")
                        )
                    val expected = spec.expectedSize
                    if (expected != null && partNode.size != expected) {
                        return@withContext CommitResult.Failed(
                            AppError.File(FileErrorCode.TEMPORARY_IO, partPath, "Size mismatch: expected $expected, got ${partNode.size}")
                        )
                    }

                    val existingTarget = stat(NodeRef(id, targetPath))
                    if (mode == CommitMode.FAIL_IF_EXISTS && existingTarget != null) {
                        return@withContext CommitResult.AlreadyExists
                    }

                    if (mode == CommitMode.REPLACE && existingTarget != null) {
                        replaceAtomically(engine, partPath, targetPath, spec.transferId)
                    } else {
                        sftp.rename(partPath, targetPath)
                    }

                    val finalNode = stat(NodeRef(id, targetPath))
                        ?: FileNode(NodeRef(id, targetPath), spec.name, NodeKind.FILE, partNode.size, spec.modifiedAt)
                    CommitResult.Committed(finalNode)
                } catch (e: SFTPException) {
                    CommitResult.Failed(mapSftpError(e, targetPath))
                } catch (t: Throwable) {
                    CommitResult.Failed(AppError.File(FileErrorCode.TEMPORARY_IO, targetPath, t.message))
                }
            }

            override suspend fun abort() = withContext(Dispatchers.IO) {
                closeHandle()
                runCatching { sftp.rm(partPath) }
                Unit
            }

            override fun close() {
                closeHandle()
            }
        }
    }

    private fun replaceAtomically(
        engine: net.schmizz.sshj.sftp.SFTPEngine,
        partPath: String,
        targetPath: String,
        transferId: String,
    ) {
        val posixResult = runCatching {
            val req = engine.newExtendedRequest("posix-rename@openssh.com")
                .putString(partPath)
                .putString(targetPath)
            engine.request(req).retrieve(IO_TIMEOUT_SEC, TimeUnit.SECONDS).ensureStatusPacketIsOK()
        }
        if (posixResult.isSuccess) return

        val backupPath = "$targetPath.$transferId.bak"
        sftp.rename(targetPath, backupPath)
        try {
            sftp.rename(partPath, targetPath)
        } catch (t: Throwable) {
            runCatching { sftp.rename(backupPath, targetPath) }
            throw t
        }
        runCatching { sftp.rm(backupPath) }
    }

    override suspend fun recoverWrite(token: ResumeToken): Recovery = withContext(Dispatchers.IO) {
        val parts = token.value.split('|')
        if (parts.size != 2) return@withContext Recovery.Lost
        val partPath = parts[0]
        val targetPath = parts[1]
        val targetNode = stat(NodeRef(id, targetPath))
        if (targetNode != null) return@withContext Recovery.Committed(targetNode)
        val partSize = stat(NodeRef(id, partPath))?.size
        if (partSize != null) return@withContext Recovery.Resumable(partSize)
        Recovery.Lost
    }

    private fun RemoteResourceInfo.toNode() = FileNode(
        ref = NodeRef(id, path),
        name = name,
        kind = attributes.type.toNodeKind(),
        size = if (attributes.type == FileMode.Type.REGULAR) attributes.size else null,
        modifiedAt = Instant.ofEpochSecond(attributes.mtime),
    )

    private fun FileMode.Type.toNodeKind(): NodeKind = when (this) {
        FileMode.Type.DIRECTORY -> NodeKind.DIRECTORY
        FileMode.Type.REGULAR -> NodeKind.FILE
        FileMode.Type.SYMLINK -> NodeKind.SYMLINK
        else -> NodeKind.OTHER
    }

    private fun joinPath(dir: String, name: String): String =
        if (dir == "/") "/$name" else "${dir.trimEnd('/')}/$name"

    private fun mapSftpError(e: SFTPException, path: String): AppError.File = when (e.statusCode) {
        Response.StatusCode.NO_SUCH_FILE -> AppError.File(FileErrorCode.NOT_FOUND, path, e.message)
        Response.StatusCode.PERMISSION_DENIED -> AppError.File(FileErrorCode.PERMISSION_DENIED, path, e.message)
        else -> AppError.File(FileErrorCode.TEMPORARY_IO, path, e.message)
    }

    private companion object {
        const val SFTP_CHUNK_SIZE = 32 * 1024
        const val IO_TIMEOUT_SEC = 30L
    }
}

class SftpFileException(val error: AppError.File) : RuntimeException(error.detail ?: error.code.name)
