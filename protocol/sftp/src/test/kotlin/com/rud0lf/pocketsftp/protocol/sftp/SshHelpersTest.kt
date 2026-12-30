package com.rud0lf.pocketsftp.protocol.sftp

import com.rud0lf.pocketsftp.core.api.ConnectionError
import net.schmizz.sshj.userauth.UserAuthException
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException

class SshHelpersTest {
    @Test
    fun authorizedKeysMergePreservesExistingBytesAndHandlesMissingNewline() {
        val existing = "ssh-ed25519 AAAAExisting1 alice@laptop".toByteArray(Charsets.UTF_8)
        val added = "ssh-ed25519 AAAANewKey2 pocketsftp@phone"
        val merged = AuthorizedKeysMerger.merge(existing, added)
        assertEquals(
            "ssh-ed25519 AAAAExisting1 alice@laptop\nssh-ed25519 AAAANewKey2 pocketsftp@phone\n",
            merged.toString(Charsets.UTF_8),
        )
    }

    @Test
    fun authorizedKeysMergeIsIdempotent() {
        val existing = "ssh-ed25519 AAAAKey1 pocketsftp@phone\n".toByteArray(Charsets.UTF_8)
        val merged = AuthorizedKeysMerger.merge(existing, "ssh-ed25519 AAAAKey1 different-comment")
        assertArrayEquals(existing, merged)
    }

    @Test
    fun authorizedKeysMergeHandlesEmptyFile() {
        val merged = AuthorizedKeysMerger.merge(ByteArray(0), "ssh-ed25519 AAAAKey1 phone")
        assertEquals("ssh-ed25519 AAAAKey1 phone\n", merged.toString(Charsets.UTF_8))
    }

    @Test
    fun errorMapperDistinguishesAllConnectionFailures() {
        assertEquals(
            ConnectionError.LOGIN_REJECTED,
            SshErrorMapper.map(UserAuthException("Exhausted available authentication methods")).reason,
        )
        assertFalse(SshErrorMapper.map(UserAuthException("bad")).retryable)
        assertEquals(
            ConnectionError.TIMEOUT,
            SshErrorMapper.map(SocketTimeoutException("Read timed out")).reason,
        )
        assertEquals(
            ConnectionError.REFUSED,
            SshErrorMapper.map(ConnectException("Connection refused")).reason,
        )
        assertEquals(
            ConnectionError.LOCAL_NETWORK_DENIED,
            SshErrorMapper.map(ConnectException("failed to connect: EPERM (Operation not permitted)")).reason,
        )
        assertEquals(
            ConnectionError.UNREACHABLE,
            SshErrorMapper.map(NoRouteToHostException("No route to host")).reason,
        )
        assertEquals(
            ConnectionError.SFTP_DISABLED,
            SshErrorMapper.map(SftpDisabledException("subsystem request failed")).reason,
        )
        assertTrue(SshErrorMapper.map(SocketTimeoutException("timeout")).retryable)
    }

    @Test
    fun isTransportDropDistinguishesDropsFromAuthAndFileErrors() {
        assertTrue(SshErrorMapper.isTransportDrop(java.net.SocketException("Broken pipe")))
        assertTrue(SshErrorMapper.isTransportDrop(java.io.EOFException("EOF")))
        assertTrue(SshErrorMapper.isTransportDrop(SocketTimeoutException("Read timed out")))
        assertFalse(SshErrorMapper.isTransportDrop(UserAuthException("Permission denied")))
        assertFalse(
            SshErrorMapper.isTransportDrop(
                SftpFileException(
                    com.rud0lf.pocketsftp.core.api.AppError.File(
                        com.rud0lf.pocketsftp.core.api.FileErrorCode.PERMISSION_DENIED,
                        "/root",
                    )
                )
            )
        )
    }
}
