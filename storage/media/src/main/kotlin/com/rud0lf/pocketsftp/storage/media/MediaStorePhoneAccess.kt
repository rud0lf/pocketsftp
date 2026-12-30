package com.rud0lf.pocketsftp.storage.media

import android.content.ContentResolver
import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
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
import java.io.OutputStream
import java.time.Instant

/**
 * Scoped-storage [PhoneAccess] backed by MediaStore (`Download/PocketSFTP`).
 * Used by the `picker` flavor and as fallback when All files access is declined (F009-R2, F009-R4).
 */
class MediaStorePhoneAccess(
    context: Context,
) : PhoneAccess {
    override val fileSystem: FileSystem = MediaStoreFileSystem(context.contentResolver)
    override val requirement: Capability? = null

    override val roots: Flow<List<FileNode>> = flow {
        emit(
            listOf(
                FileNode(
                    ref = NodeRef(fileSystem.id, DEFAULT_RELATIVE_PATH),
                    name = "Download/PocketSFTP",
                    kind = NodeKind.DIRECTORY,
                    size = null,
                    modifiedAt = null,
                )
            )
        )
    }.flowOn(Dispatchers.IO)

    companion object {
        val DEFAULT_RELATIVE_PATH: String = "${Environment.DIRECTORY_DOWNLOADS}/PocketSFTP/"
    }
}

class MediaStoreFileSystem(
    private val resolver: ContentResolver,
    override val id: FsId = FsId("phone:mediastore"),
) : FileSystem {

    override val capabilities: Set<FsCapability> = setOf(
        FsCapability.CREATE_DIRECTORY,
    )

    override fun list(dir: NodeRef): Flow<List<FileNode>> = flow {
        val projection = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
        )
        val selection = "${MediaStore.MediaColumns.RELATIVE_PATH} = ?"
        val rel = if (dir.id.endsWith('/')) dir.id else "${dir.id}/"
        val items = mutableListOf<FileNode>()
        resolver.query(
            MediaStore.Downloads.EXTERNAL_CONTENT_URI,
            projection,
            selection,
            arrayOf(rel),
            "${MediaStore.MediaColumns.DISPLAY_NAME} ASC",
        )?.use { cursor ->
            val idIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val nameIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DISPLAY_NAME)
            val sizeIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.SIZE)
            val modIdx = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns.DATE_MODIFIED)
            while (cursor.moveToNext()) {
                val mediaId = cursor.getLong(idIdx)
                val uri = Uri.withAppendedPath(MediaStore.Downloads.EXTERNAL_CONTENT_URI, mediaId.toString())
                items += FileNode(
                    ref = NodeRef(id, uri.toString()),
                    name = cursor.getString(nameIdx) ?: "file",
                    kind = NodeKind.FILE,
                    size = cursor.getLong(sizeIdx),
                    modifiedAt = Instant.ofEpochSecond(cursor.getLong(modIdx)),
                )
            }
        }
        emit(items)
    }.flowOn(Dispatchers.IO)

    override suspend fun stat(ref: NodeRef): FileNode? = null
    override suspend fun child(dir: NodeRef, name: String): FileNode? = null
    override suspend fun createDirectory(dir: NodeRef, name: String): FileNode {
        require(PathNameValidator.isValidName(name)) { "Invalid name" }
        val rel = if (dir.id.endsWith('/')) "${dir.id}$name/" else "${dir.id}/$name/"
        return FileNode(NodeRef(id, rel), name, NodeKind.DIRECTORY, null, null)
    }
    override suspend fun rename(ref: NodeRef, newName: String): FileNode =
        throw UnsupportedOperationException("Phone rename is out of v1.0 scope")
    override suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode =
        throw UnsupportedOperationException("Phone move is out of v1.0 scope")
    override suspend fun delete(ref: NodeRef) =
        throw UnsupportedOperationException("Phone delete is out of v1.0 scope")

    override suspend fun openRead(ref: NodeRef, offset: Long): ByteReader = withContext(Dispatchers.IO) {
        val uri = Uri.parse(ref.id)
        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open $uri")
        if (offset > 0) input.skip(offset)
        object : ByteReader {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                withContext(Dispatchers.IO) { input.read(buffer, offset, length) }
            override fun close() = input.close()
        }
    }

    override suspend fun beginWrite(spec: WriteSpec): WriteTransaction = withContext(Dispatchers.IO) {
        require(PathNameValidator.isValidName(spec.name)) { "Invalid name" }
        val rel = if (spec.dir.id.endsWith('/')) spec.dir.id else "${spec.dir.id}/"
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, spec.name)
            put(MediaStore.MediaColumns.RELATIVE_PATH, rel)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = resolver.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values)
            ?: throw IllegalStateException("Failed to create MediaStore entry")
        val out: OutputStream = resolver.openOutputStream(uri)
            ?: throw IllegalStateException("Failed to open output stream for $uri")
        var written = 0L

        object : WriteTransaction {
            override val token: ResumeToken = ResumeToken(uri.toString())
            override val offset: Long get() = written

            override suspend fun write(buffer: ByteArray, length: Int) = withContext(Dispatchers.IO) {
                out.write(buffer, 0, length)
                written += length
            }

            override suspend fun checkpoint(): Long = written

            override suspend fun commit(mode: CommitMode): CommitResult = withContext(Dispatchers.IO) {
                try {
                    out.flush()
                    out.close()
                    val publish = ContentValues().apply {
                        put(MediaStore.MediaColumns.IS_PENDING, 0)
                    }
                    resolver.update(uri, publish, null, null)
                    CommitResult.Committed(
                        FileNode(
                            ref = NodeRef(id, uri.toString()),
                            name = spec.name,
                            kind = NodeKind.FILE,
                            size = written,
                            modifiedAt = spec.modifiedAt ?: Instant.now(),
                        )
                    )
                } catch (e: Exception) {
                    CommitResult.Failed(AppError.File(FileErrorCode.TEMPORARY_IO, uri.toString(), e.message))
                }
            }

            override suspend fun abort() = withContext(Dispatchers.IO) {
                try { out.close() } catch (_: Exception) {}
                resolver.delete(uri, null, null)
                Unit
            }

            override fun close() {
                try { out.close() } catch (_: Exception) {}
            }
        }
    }

    override suspend fun recoverWrite(token: ResumeToken): Recovery = Recovery.Lost
}
