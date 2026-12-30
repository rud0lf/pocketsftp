package com.rud0lf.pocketsftp.storage.media

import android.content.ContentResolver
import android.net.Uri
import android.provider.OpenableColumns
import com.rud0lf.pocketsftp.core.api.ByteReader
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FileSystem
import com.rud0lf.pocketsftp.core.api.FsCapability
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.Recovery
import com.rud0lf.pocketsftp.core.api.ResumeToken
import com.rud0lf.pocketsftp.core.api.WriteSpec
import com.rud0lf.pocketsftp.core.api.WriteTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.withContext

/**
 * Read-only [FileSystem] backed by `content://` URIs from the Android system picker (F009, F010)
 * or Android Share sheet (F017). Streams files with flat memory (no size cap).
 */
class SafUriFileSystem(
    private val resolver: ContentResolver,
    override val id: FsId = FS_ID,
) : FileSystem {
    override val capabilities: Set<FsCapability> = emptySet()

    override fun list(dir: NodeRef): Flow<List<FileNode>> = emptyFlow()

    override suspend fun stat(ref: NodeRef): FileNode? = withContext(Dispatchers.IO) {
        val uri = Uri.parse(ref.id)
        var name = uri.lastPathSegment?.substringAfterLast('/') ?: "file"
        var size: Long? = null
        runCatching {
            resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (nameIdx >= 0 && !cursor.isNull(nameIdx)) name = cursor.getString(nameIdx)
                        val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                        if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) size = cursor.getLong(sizeIdx)
                    }
                }
        }
        FileNode(ref = ref, name = name, kind = NodeKind.FILE, size = size, modifiedAt = null)
    }

    override suspend fun child(dir: NodeRef, name: String): FileNode? = null
    override suspend fun createDirectory(dir: NodeRef, name: String): FileNode =
        throw UnsupportedOperationException("SAF URI source is read-only")
    override suspend fun rename(ref: NodeRef, newName: String): FileNode =
        throw UnsupportedOperationException("SAF URI source is read-only")
    override suspend fun move(ref: NodeRef, newDir: NodeRef): FileNode =
        throw UnsupportedOperationException("SAF URI source is read-only")
    override suspend fun delete(ref: NodeRef) =
        throw UnsupportedOperationException("SAF URI source is read-only")

    override suspend fun openRead(ref: NodeRef, offset: Long): ByteReader = withContext(Dispatchers.IO) {
        val uri = Uri.parse(ref.id)
        val input = resolver.openInputStream(uri)
            ?: throw IllegalStateException("Cannot open $uri")
        var remaining = offset
        while (remaining > 0L) {
            val skipped = input.skip(remaining)
            if (skipped <= 0L) break
            remaining -= skipped
        }
        object : ByteReader {
            override suspend fun read(buffer: ByteArray, offset: Int, length: Int): Int =
                withContext(Dispatchers.IO) { input.read(buffer, offset, length) }
            override fun close() = input.close()
        }
    }

    override suspend fun beginWrite(spec: WriteSpec): WriteTransaction =
        throw UnsupportedOperationException("SAF URI source is read-only")
    override suspend fun recoverWrite(token: ResumeToken): Recovery = Recovery.Lost

    companion object {
        val FS_ID = FsId("phone:saf")
    }
}
