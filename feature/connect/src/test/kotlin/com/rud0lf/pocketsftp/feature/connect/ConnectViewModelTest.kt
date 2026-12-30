package com.rud0lf.pocketsftp.feature.connect

import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.AuthKind
import com.rud0lf.pocketsftp.core.api.ConnectGateway
import com.rud0lf.pocketsftp.core.api.ConnectionAttemptResult
import com.rud0lf.pocketsftp.core.api.ConnectionDraft
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.KeySetupOutcome
import com.rud0lf.pocketsftp.core.api.PermissionAction
import com.rud0lf.pocketsftp.core.api.PermissionStatus
import com.rud0lf.pocketsftp.core.api.ProfileFieldError
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import com.rud0lf.pocketsftp.core.api.ServerProfile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ConnectViewModelTest {
    private val dispatcher = StandardTestDispatcher()

    @Before
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeConnectGateway(
        override var permissionStatus: PermissionStatus = PermissionStatus.GRANTED,
        var nextConnectResult: ConnectionAttemptResult = ConnectionAttemptResult.Connected(
            profileId = ProfileId(1),
            authKind = AuthKind.PASSWORD,
            canSetupKey = true,
        ),
        var nextKeySetupOutcome: KeySetupOutcome = KeySetupOutcome.Success,
        var primaryProfile: ServerProfile? = null,
        var savedPassword: String? = null,
    ) : ConnectGateway {
        var connectCalls = 0
        var removedId: ProfileId? = null

        override fun localNetworkPermissionAction(): PermissionAction = PermissionAction.None
        override suspend fun loadPrimaryProfile(): ServerProfile? = primaryProfile
        override suspend fun loadSavedPassword(id: com.rud0lf.pocketsftp.core.api.SecretId): String? = savedPassword
        override suspend fun testAndConnect(
            draft: ConnectionDraft,
            trustIdentity: ServerIdentity?,
            replacingChangedKey: Boolean,
        ): ConnectionAttemptResult {
            connectCalls += 1
            return nextConnectResult
        }
        override suspend fun setupKeyLogin(draft: ConnectionDraft): KeySetupOutcome = nextKeySetupOutcome
        override suspend fun removeProfile(id: ProfileId) {
            removedId = id
        }
    }

    @Test
    fun invalidPortAndMissingFieldsShowErrorsWithoutConnecting() = runTest {
        val gateway = FakeConnectGateway()
        val vm = ConnectViewModel(gateway)
        vm.onAction(ConnectAction.PortChanged("99999"))
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertEquals(0, gateway.connectCalls)
        assertTrue(ProfileFieldError.HOST_REQUIRED in vm.state.value.fieldErrors)
        assertTrue(ProfileFieldError.USERNAME_REQUIRED in vm.state.value.fieldErrors)
        assertTrue(ProfileFieldError.PASSWORD_REQUIRED in vm.state.value.fieldErrors)
        assertTrue(ProfileFieldError.PORT_OUT_OF_RANGE in vm.state.value.fieldErrors)
    }

    @Test
    fun localNetworkRationaleShownBeforeFirstConnectWhenDenied() = runTest {
        val gateway = FakeConnectGateway(permissionStatus = PermissionStatus.DENIED)
        val vm = ConnectViewModel(gateway)
        vm.onAction(ConnectAction.HostChanged("192.168.1.20"))
        vm.onAction(ConnectAction.UsernameChanged("alex"))
        vm.onAction(ConnectAction.PasswordChanged("pw"))
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertEquals(ConnectOverlay.LocalNetworkRationale, vm.state.value.overlay)
        assertEquals(0, gateway.connectCalls)
    }

    @Test
    fun loginRejectedKeepsEnteredValuesAndNeverRetries() = runTest {
        val gateway = FakeConnectGateway(
            nextConnectResult = ConnectionAttemptResult.Failed(AppError.Connection(ConnectionError.LOGIN_REJECTED)),
        )
        val vm = ConnectViewModel(gateway)
        vm.onAction(ConnectAction.HostChanged("192.168.1.20"))
        vm.onAction(ConnectAction.UsernameChanged("alex"))
        vm.onAction(ConnectAction.PasswordChanged("wrong"))
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertEquals(1, gateway.connectCalls)
        assertEquals("alex", vm.state.value.username)
        assertEquals("wrong", vm.state.value.password)
        assertEquals(
            ConnectionError.LOGIN_REJECTED,
            (vm.state.value.connectionError as AppError.Connection).reason,
        )
    }

    @Test
    fun changedIdentityRequiresSecondConfirmationBeforeVerifySheet() = runTest {
        val received = ServerIdentity("192.168.1.20", 22, "ssh-ed25519", byteArrayOf(2), "SHA256:new")
        val gateway = FakeConnectGateway(
            nextConnectResult = ConnectionAttemptResult.IdentityChanged("SHA256:old", received),
        )
        val vm = ConnectViewModel(gateway)
        vm.onAction(ConnectAction.HostChanged("192.168.1.20"))
        vm.onAction(ConnectAction.UsernameChanged("alex"))
        vm.onAction(ConnectAction.PasswordChanged("pw"))
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertNotNull(vm.state.value.changedIdentity)
        vm.onAction(ConnectAction.ReplaceKeyRequested)
        assertEquals(ConnectOverlay.ConfirmReplaceChangedKey, vm.state.value.overlay)
        vm.onAction(ConnectAction.ReplaceKeyConfirmed)
        assertEquals(
            ConnectOverlay.VerifyIdentity(received, replacingChangedKey = true),
            vm.state.value.overlay,
        )
    }

    @Test
    fun keySetupFailureKeepsPassword() = runTest {
        val gateway = FakeConnectGateway(
            nextKeySetupOutcome = KeySetupOutcome.Failure(
                error = AppError.Connection(ConnectionError.LOGIN_REJECTED),
                message = "Server refused key",
            ),
        )
        val vm = ConnectViewModel(gateway)
        vm.onAction(ConnectAction.HostChanged("192.168.1.20"))
        vm.onAction(ConnectAction.UsernameChanged("alex"))
        vm.onAction(ConnectAction.PasswordChanged("pw"))
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertTrue(vm.state.value.connectedCanSetupKey)
        vm.onAction(ConnectAction.SetupKeyClicked)
        advanceUntilIdle()

        assertEquals("pw", vm.state.value.password)
        assertFalse(vm.state.value.finishedSetup)
        assertEquals("Server refused key", vm.state.value.keySetupError)
    }

    @Test
    fun savedPasswordIsPrefilledWhenRemembered() = runTest {
        val profile = ServerProfile(
            id = ProfileId(7),
            label = "Home laptop",
            host = "192.168.1.20",
            port = 22,
            username = "alex",
            authKind = AuthKind.PASSWORD,
            passwordSecretId = com.rud0lf.pocketsftp.core.api.SecretId("pw-1"),
            rememberPassword = true,
        )
        val gateway = FakeConnectGateway(primaryProfile = profile, savedPassword = "secret-pw")
        val vm = ConnectViewModel(gateway)
        advanceUntilIdle()

        assertEquals("secret-pw", vm.state.value.password)
        assertTrue(vm.state.value.canSubmit)
    }

    @Test
    fun savedKeyLoginAllowsConnectingWithoutPassword() = runTest {
        val profile = ServerProfile(
            id = ProfileId(8),
            label = "Work box",
            host = "192.168.1.21",
            port = 22,
            username = "alex",
            authKind = AuthKind.PUBLIC_KEY,
            privateKeySecretId = com.rud0lf.pocketsftp.core.api.SecretId("key-1"),
            rememberPassword = false,
        )
        val gateway = FakeConnectGateway(primaryProfile = profile)
        val vm = ConnectViewModel(gateway)
        advanceUntilIdle()

        assertTrue(vm.state.value.hasSavedKeyLogin)
        assertEquals("", vm.state.value.password)
        assertTrue(vm.state.value.canSubmit)
        vm.onAction(ConnectAction.TestConnectionClicked)
        advanceUntilIdle()

        assertEquals(1, gateway.connectCalls)
    }
}
