package com.rud0lf.pocketsftp.core.api

import com.rud0lf.pocketsftp.core.api.testing.FakeFileSystem
import com.rud0lf.pocketsftp.core.api.testing.FileSystemContractTest
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FakeFileSystemContractTest : FileSystemContractTest() {
    override fun createFileSystem(): FileSystem = FakeFileSystem()
    override fun rootOf(fs: FileSystem): NodeRef = (fs as FakeFileSystem).rootRef
}

class CoreApiContractRulesTest {
    @Test
    fun pathNameValidatorRejectsUnsafeNames() {
        assertFalse(PathNameValidator.isValidName(""))
        assertFalse(PathNameValidator.isValidName("   "))
        assertFalse(PathNameValidator.isValidName("."))
        assertFalse(PathNameValidator.isValidName(".."))
        assertFalse(PathNameValidator.isValidName("a/b"))
        assertFalse(PathNameValidator.isValidName("a\u0000b"))
        assertTrue(PathNameValidator.isValidName("holiday photos 2026.mp4"))
        assertTrue(PathNameValidator.isValidName(".hidden"))
    }

    @Test
    fun loginRejectedIsNotRetryable() {
        assertFalse(AppError.Connection(ConnectionError.LOGIN_REJECTED).retryable)
        assertFalse(AppError.Connection(ConnectionError.HOST_KEY_CHANGED).retryable)
        assertFalse(AppError.Connection(ConnectionError.LOCAL_NETWORK_DENIED).retryable)
        assertTrue(AppError.Connection(ConnectionError.UNREACHABLE).retryable)
        assertTrue(AppError.Connection(ConnectionError.TIMEOUT).retryable)
    }

    @Test
    fun enumsIncludeRequiredF001Additions() {
        assertTrue(TransferState.CANCELLED in TransferState.entries)
        assertTrue(ConnectionError.TIMEOUT in ConnectionError.entries)
    }

    @Test
    fun secretToStringRedactsValue() {
        val secret = Secret("super-secret".toByteArray())
        assertFalse(secret.toString().contains("super-secret"))
        secret.clear()
    }
}
