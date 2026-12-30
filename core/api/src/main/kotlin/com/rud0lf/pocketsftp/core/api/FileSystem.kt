package com.rud0lf.pocketsftp.core.api

import kotlinx.coroutines.flow.Flow
import java.time.Instant

@JvmInline
public value class FsId(public val value: String)

public data class NodeRef(
    public val fs: FsId,
    public val id: String,
)

public enum class NodeKind {
    FILE,
    DIRECTORY,
    SYMLINK,
    OTHER,
}

public data class FileNode(
    public val ref: NodeRef,
    public val name: String,
    public val kind: NodeKind,
    public val size: Long?,
    public val modifiedAt: Instant?,
)

public enum class FsCapability {
    RESUME,
    ATOMIC_REPLACE,
    RENAME,
    MOVE,
    DELETE,
    CREATE_DIRECTORY,
    SET_MODIFIED_TIME,
    FSYNC,
    HASHING,
}

@JvmInline
public value class ResumeToken(public val value: String)

public data class WriteSpec(
    public val dir: NodeRef,
    public val name: String,
    public val expectedSize: Long?,
    public val modifiedAt: Instant?,
    public val transferId: String,
    public val resumeToken: ResumeToken? = null,
    public val resumeOffset: Long = 0L,
)

public enum class CommitMode {
    FAIL_IF_EXISTS,
    REPLACE,
}

public sealed interface CommitResult {
    public data class Committed(public val node: FileNode) : CommitResult
    public data object AlreadyExists : CommitResult
    public data class Failed(public val error: AppError) : CommitResult
}

public sealed interface Recovery {
    public data class Resumable(public val bytesWritten: Long) : Recovery
    public data class Committed(public val node: FileNode) : Recovery
    public data object Lost : Recovery
}

public interface ByteReader : AutoCloseable {
    public suspend fun read(buffer: ByteArray, offset: Int = 0, length: Int = buffer.size): Int
}

public interface WriteTransaction : AutoCloseable {
    public val token: ResumeToken
    public val offset: Long
    public suspend fun write(buffer: ByteArray, length: Int)
    public suspend fun checkpoint(): Long
    public suspend fun commit(mode: CommitMode): CommitResult
    public suspend fun abort()
}

public interface FileSystem {
    public val id: FsId
    public val capabilities: Set<FsCapability>
    public fun list(dir: NodeRef): Flow<List<FileNode>>
    public suspend fun stat(ref: NodeRef): FileNode?
    public suspend fun child(dir: NodeRef, name: String): FileNode?
    public suspend fun createDirectory(dir: NodeRef, name: String): FileNode
    public suspend fun rename(ref: NodeRef, newName: String): FileNode
    public suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode
    public suspend fun delete(ref: NodeRef)
    public suspend fun openRead(ref: NodeRef, offset: Long = 0L): ByteReader
    public suspend fun beginWrite(spec: WriteSpec): WriteTransaction
    public suspend fun recoverWrite(token: ResumeToken): Recovery
}
