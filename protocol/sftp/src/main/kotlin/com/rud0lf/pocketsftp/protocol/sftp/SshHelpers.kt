package com.rud0lf.pocketsftp.protocol.sftp

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConnectionError
import net.schmizz.sshj.common.Buffer
import net.schmizz.sshj.common.KeyType
import net.schmizz.sshj.connection.ConnectionException
import net.schmizz.sshj.transport.TransportException
import net.schmizz.sshj.userauth.UserAuthException
import java.io.EOFException
import java.io.IOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.nio.channels.ClosedChannelException
import java.security.MessageDigest
import java.security.PublicKey
import java.util.Base64

/**
 * Computes OpenSSH SHA256 fingerprints matching `ssh-keygen -lf` output.
 * NOTE: Do NOT use SSHJ's SecurityUtils.getFingerprint(), which returns legacy MD5 colon-hex.
 */
object SshFingerprint {
    fun sha256(publicKey: PublicKey): String {
        val blob = Buffer.PlainBuffer().putPublicKey(publicKey).compactData
        return sha256FromWireBlob(blob)
    }

    fun sha256FromWireBlob(publicKeyWireBlob: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(publicKeyWireBlob)
        return "SHA256:" + Base64.getEncoder().withoutPadding().encodeToString(digest)
    }

    fun encodePublicKeyWireBlob(publicKey: PublicKey): ByteArray =
        Buffer.PlainBuffer().putPublicKey(publicKey).compactData

    fun toAuthorizedKeysLine(publicKey: PublicKey, comment: String): String {
        val type = KeyType.fromKey(publicKey).toString()
        val blob = Base64.getEncoder().encodeToString(encodePublicKeyWireBlob(publicKey))
        val safeComment = comment.replace('\n', ' ').replace('\r', ' ').trim()
        return if (safeComment.isEmpty()) "$type $blob" else "$type $blob $safeComment"
    }
}

/**
 * Appends an OpenSSH public key line to an existing `authorized_keys` byte stream
 * without altering any existing bytes, handling missing trailing newlines, and preventing duplicates.
 */
object AuthorizedKeysMerger {
    fun merge(existing: ByteArray, newLine: String): ByteArray {
        val trimmedNew = newLine.trim()
        require(trimmedNew.isNotEmpty() && !trimmedNew.contains('\n') && !trimmedNew.contains('\r')) {
            "Invalid authorized_keys line"
        }

        val newKeyMaterial = keyMaterialOf(trimmedNew)
        val existingText = existing.toString(Charsets.UTF_8)
        val alreadyPresent = existingText
            .lineSequence()
            .any { line ->
                val t = line.trim()
                t.isNotEmpty() && !t.startsWith("#") && keyMaterialOf(t) == newKeyMaterial
            }

        if (alreadyPresent) return existing

        val needsLeadingNewline = existing.isNotEmpty() && existing.last() != '\n'.code.toByte()
        val addition = buildString {
            if (needsLeadingNewline) append('\n')
            append(trimmedNew)
            append('\n')
        }.toByteArray(Charsets.UTF_8)

        return existing + addition
    }

    private fun keyMaterialOf(line: String): String {
        val parts = line.split(Regex("\\s+")).filter { it.isNotEmpty() }
        return if (parts.size >= 2) "${parts[0]} ${parts[1]}" else line
    }
}

/**
 * Maps SSHJ / java.net exceptions into pocket-sized [AppError.Connection] values.
 */
object SshErrorMapper {
    fun map(error: Throwable): AppError.Connection {
        val msg = error.message.orEmpty()
        return when {
            error is UserAuthException -> AppError.Connection(ConnectionError.LOGIN_REJECTED, msg)
            error is HostKeyRejectedException -> error.toConnectionError()
            error is SftpDisabledException -> AppError.Connection(ConnectionError.SFTP_DISABLED, msg)
            error is SocketTimeoutException -> AppError.Connection(ConnectionError.TIMEOUT, msg)
            error is ConnectException -> {
                if (msg.contains("EPERM", ignoreCase = true) || msg.contains("EACCES", ignoreCase = true)) {
                    AppError.Connection(ConnectionError.LOCAL_NETWORK_DENIED, msg)
                } else if (msg.contains("refused", ignoreCase = true)) {
                    AppError.Connection(ConnectionError.REFUSED, msg)
                } else {
                    AppError.Connection(ConnectionError.UNREACHABLE, msg)
                }
            }
            error is NoRouteToHostException || error is UnknownHostException ->
                AppError.Connection(ConnectionError.UNREACHABLE, msg)
            error is TransportException && msg.contains("HOST_KEY_NOT_VERIFIABLE", ignoreCase = true) ->
                AppError.Connection(ConnectionError.HOST_KEY_CHANGED, msg)
            error.cause != null && error.cause !== error -> map(error.cause!!)
            else -> AppError.Connection(ConnectionError.UNREACHABLE, msg.ifBlank { error::class.java.simpleName })
        }
    }

    /**
     * True when [error] represents a dropped/broken SSH or TCP transport that warrants
     * reconnecting. False for file-level errors (e.g. PERMISSION_DENIED) and auth rejections.
     */
    fun isTransportDrop(error: Throwable): Boolean {
        val seen = HashSet<Throwable>()
        var cur: Throwable? = error
        while (cur != null && seen.add(cur)) {
            when (cur) {
                is SftpFileException,
                is UserAuthException -> return false
                is TransportException,
                is ConnectionException,
                is SocketException,
                is SocketTimeoutException,
                is EOFException,
                is ClosedChannelException,
                is IOException -> return true
                is IllegalStateException -> {
                    val m = cur.message.orEmpty()
                    if (m.contains("Not connected", ignoreCase = true) ||
                        m.contains("Disconnected", ignoreCase = true) ||
                        m.contains("closed", ignoreCase = true)
                    ) return true
                }
            }
            cur = cur.cause
        }
        return false
    }
}

internal class HostKeyRejectedException(
    val expectedFingerprint: String?,
    val receivedFingerprint: String,
    val isChanged: Boolean,
) : RuntimeException("Host key rejected") {
    fun toConnectionError() = AppError.Connection(
        reason = ConnectionError.HOST_KEY_CHANGED,
        detail = receivedFingerprint,
    )
}

internal class SftpDisabledException(message: String, cause: Throwable? = null) :
    RuntimeException(message, cause)
