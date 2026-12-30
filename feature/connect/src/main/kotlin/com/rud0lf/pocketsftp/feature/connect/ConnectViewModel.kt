package com.rud0lf.pocketsftp.feature.connect

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConnectGateway
import com.rud0lf.pocketsftp.core.api.ConnectionAttemptResult
import com.rud0lf.pocketsftp.core.api.ConnectionDraft
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.KeySetupOutcome
import com.rud0lf.pocketsftp.core.api.PermissionStatus
import com.rud0lf.pocketsftp.core.api.ProfileFieldError
import com.rud0lf.pocketsftp.core.api.ProfileId
import com.rud0lf.pocketsftp.core.api.ProfileValidator
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

sealed interface ConnectOverlay {
    data object None : ConnectOverlay
    data object LocalNetworkRationale : ConnectOverlay
    data class VerifyIdentity(
        val identity: ServerIdentity,
        val replacingChangedKey: Boolean,
    ) : ConnectOverlay
    data object ConfirmReplaceChangedKey : ConnectOverlay
    data object ConfirmRemoveComputer : ConnectOverlay
}

data class ChangedIdentityState(
    val expectedFingerprint: String,
    val received: ServerIdentity,
)

data class ConnectUiState(
    val existingProfileId: ProfileId? = null,
    val label: String = "",
    val host: String = "",
    val port: String = "22",
    val username: String = "",
    val password: String = "",
    val rememberPassword: Boolean = true,
    val hasSavedKeyLogin: Boolean = false,
    val fieldErrors: Set<ProfileFieldError> = emptySet(),
    val showValidationErrors: Boolean = false,
    val isTesting: Boolean = false,
    val isSettingUpKey: Boolean = false,
    val connectionError: AppError? = null,
    val keySetupError: String? = null,
    val overlay: ConnectOverlay = ConnectOverlay.None,
    val changedIdentity: ChangedIdentityState? = null,
    val connectedCanSetupKey: Boolean = false,
    val finishedSetup: Boolean = false,
    val needsRuntimeLocalNetworkPermission: Boolean = false,
    val localNetworkDenied: Boolean = false,
    val removedComputer: Boolean = false,
) {
    val canSubmit: Boolean
        get() = !isTesting && host.isNotBlank() && username.isNotBlank() && (password.isNotEmpty() || hasSavedKeyLogin)
}

sealed interface ConnectAction {
    data class LabelChanged(val value: String) : ConnectAction
    data class HostChanged(val value: String) : ConnectAction
    data class PortChanged(val value: String) : ConnectAction
    data class UsernameChanged(val value: String) : ConnectAction
    data class PasswordChanged(val value: String) : ConnectAction
    data class RememberPasswordChanged(val value: Boolean) : ConnectAction
    data object TestConnectionClicked : ConnectAction
    data object LocalNetworkContinue : ConnectAction
    data object LocalNetworkDismiss : ConnectAction
    data class LocalNetworkPermissionResult(val granted: Boolean) : ConnectAction
    data object ConsumedLocalNetworkRequest : ConnectAction
    data object TrustConfirmed : ConnectAction
    data object TrustCancelled : ConnectAction
    data object KeepBlockedClicked : ConnectAction
    data object ReplaceKeyRequested : ConnectAction
    data object ReplaceKeyConfirmed : ConnectAction
    data object ReplaceKeyDialogDismissed : ConnectAction
    data object SetupKeyClicked : ConnectAction
    data object SkipKeyClicked : ConnectAction
    data object RemoveComputerClicked : ConnectAction
    data object RemoveComputerConfirmed : ConnectAction
    data object RemoveComputerDismissed : ConnectAction
    data object ConsumedFinishedSetup : ConnectAction
    data object ConsumedRemovedComputer : ConnectAction
}

@HiltViewModel
class ConnectViewModel @Inject constructor(
    private val gateway: ConnectGateway,
) : ViewModel() {

    private val _state = MutableStateFlow(ConnectUiState())
    val state: StateFlow<ConnectUiState> = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val existing = gateway.loadPrimaryProfile() ?: return@launch
            val savedPw = if (existing.rememberPassword) {
                existing.passwordSecretId?.let { gateway.loadSavedPassword(it) }.orEmpty()
            } else {
                ""
            }
            val hasKey = existing.authKind == com.rud0lf.pocketsftp.core.api.AuthKind.PUBLIC_KEY &&
                existing.privateKeySecretId != null
            _state.update {
                it.copy(
                    existingProfileId = existing.id,
                    label = existing.label,
                    host = existing.host,
                    port = existing.port.toString(),
                    username = existing.username,
                    password = savedPw,
                    rememberPassword = existing.rememberPassword,
                    hasSavedKeyLogin = hasKey,
                )
            }
        }
    }

    fun onAction(action: ConnectAction) {
        when (action) {
            is ConnectAction.LabelChanged -> _state.update { it.copy(label = action.value) }
            is ConnectAction.HostChanged -> _state.update {
                it.copy(host = action.value, connectionError = null, fieldErrors = it.fieldErrors - ProfileFieldError.HOST_REQUIRED)
            }
            is ConnectAction.PortChanged -> _state.update {
                it.copy(port = action.value, connectionError = null, fieldErrors = it.fieldErrors - ProfileFieldError.PORT_OUT_OF_RANGE)
            }
            is ConnectAction.UsernameChanged -> _state.update {
                it.copy(username = action.value, connectionError = null, fieldErrors = it.fieldErrors - ProfileFieldError.USERNAME_REQUIRED)
            }
            is ConnectAction.PasswordChanged -> _state.update {
                it.copy(password = action.value, connectionError = null, fieldErrors = it.fieldErrors - ProfileFieldError.PASSWORD_REQUIRED)
            }
            is ConnectAction.RememberPasswordChanged -> _state.update { it.copy(rememberPassword = action.value) }
            ConnectAction.TestConnectionClicked -> handleTestConnection()
            ConnectAction.LocalNetworkContinue -> _state.update {
                it.copy(
                    overlay = ConnectOverlay.None,
                    needsRuntimeLocalNetworkPermission = true,
                )
            }
            ConnectAction.LocalNetworkDismiss -> _state.update {
                it.copy(
                    overlay = ConnectOverlay.None,
                    localNetworkDenied = true,
                    connectionError = AppError.Connection(ConnectionError.LOCAL_NETWORK_DENIED),
                )
            }
            is ConnectAction.LocalNetworkPermissionResult -> {
                if (action.granted) {
                    _state.update { it.copy(localNetworkDenied = false, connectionError = null) }
                    runConnectionTest(trustIdentity = null, replacingChangedKey = false)
                } else {
                    _state.update {
                        it.copy(
                            localNetworkDenied = true,
                            connectionError = AppError.Connection(ConnectionError.LOCAL_NETWORK_DENIED),
                        )
                    }
                }
            }
            ConnectAction.ConsumedLocalNetworkRequest -> _state.update {
                it.copy(needsRuntimeLocalNetworkPermission = false)
            }
            ConnectAction.TrustConfirmed -> {
                val verify = _state.value.overlay as? ConnectOverlay.VerifyIdentity ?: return
                _state.update { it.copy(overlay = ConnectOverlay.None) }
                runConnectionTest(
                    trustIdentity = verify.identity,
                    replacingChangedKey = verify.replacingChangedKey,
                )
            }
            ConnectAction.TrustCancelled -> _state.update { it.copy(overlay = ConnectOverlay.None) }
            ConnectAction.KeepBlockedClicked -> _state.update {
                it.copy(changedIdentity = null, overlay = ConnectOverlay.None)
            }
            ConnectAction.ReplaceKeyRequested -> _state.update {
                it.copy(overlay = ConnectOverlay.ConfirmReplaceChangedKey)
            }
            ConnectAction.ReplaceKeyDialogDismissed -> _state.update {
                it.copy(overlay = ConnectOverlay.None)
            }
            ConnectAction.ReplaceKeyConfirmed -> {
                val changed = _state.value.changedIdentity ?: return
                _state.update {
                    it.copy(
                        changedIdentity = null,
                        overlay = ConnectOverlay.VerifyIdentity(
                            identity = changed.received,
                            replacingChangedKey = true,
                        ),
                    )
                }
            }
            ConnectAction.SetupKeyClicked -> runKeySetup()
            ConnectAction.SkipKeyClicked -> _state.update { it.copy(finishedSetup = true) }
            ConnectAction.RemoveComputerClicked -> _state.update {
                it.copy(overlay = ConnectOverlay.ConfirmRemoveComputer)
            }
            ConnectAction.RemoveComputerDismissed -> _state.update {
                it.copy(overlay = ConnectOverlay.None)
            }
            ConnectAction.RemoveComputerConfirmed -> {
                val id = _state.value.existingProfileId ?: return
                viewModelScope.launch {
                    gateway.removeProfile(id)
                    _state.value = ConnectUiState(removedComputer = true)
                }
            }
            ConnectAction.ConsumedFinishedSetup -> _state.update { it.copy(finishedSetup = false) }
            ConnectAction.ConsumedRemovedComputer -> _state.update { it.copy(removedComputer = false) }
        }
    }

    private fun handleTestConnection() {
        val current = _state.value
        val errors = ProfileValidator.validate(
            host = current.host,
            portText = current.port,
            username = current.username,
            password = current.password,
            requirePassword = !current.hasSavedKeyLogin,
        )
        if (errors.isNotEmpty()) {
            _state.update { it.copy(fieldErrors = errors, showValidationErrors = true) }
            return
        }
        if (gateway.permissionStatus == PermissionStatus.DENIED) {
            _state.update { it.copy(overlay = ConnectOverlay.LocalNetworkRationale) }
            return
        }
        runConnectionTest(trustIdentity = null, replacingChangedKey = false)
    }

    private fun toDraft(current: ConnectUiState): ConnectionDraft = ConnectionDraft(
        existingId = current.existingProfileId,
        label = current.label.trim().ifBlank { current.host.trim() },
        host = current.host.trim(),
        port = current.port.trim().toInt(),
        username = current.username.trim(),
        password = current.password,
        rememberPassword = current.rememberPassword,
    )

    private fun runConnectionTest(trustIdentity: ServerIdentity?, replacingChangedKey: Boolean) {
        val draft = toDraft(_state.value)
        _state.update { it.copy(isTesting = true, connectionError = null, showValidationErrors = false, fieldErrors = emptySet()) }
        viewModelScope.launch {
            when (val result = gateway.testAndConnect(draft, trustIdentity, replacingChangedKey)) {
                is ConnectionAttemptResult.Connected -> {
                    _state.update {
                        it.copy(
                            isTesting = false,
                            existingProfileId = result.profileId,
                            connectedCanSetupKey = result.canSetupKey,
                            finishedSetup = !result.canSetupKey,
                        )
                    }
                }
                is ConnectionAttemptResult.NeedsTrust -> {
                    _state.update {
                        it.copy(
                            isTesting = false,
                            overlay = ConnectOverlay.VerifyIdentity(
                                identity = result.identity,
                                replacingChangedKey = false,
                            ),
                        )
                    }
                }
                is ConnectionAttemptResult.IdentityChanged -> {
                    _state.update {
                        it.copy(
                            isTesting = false,
                            changedIdentity = ChangedIdentityState(
                                expectedFingerprint = result.expectedFingerprint,
                                received = result.received,
                            ),
                        )
                    }
                }
                is ConnectionAttemptResult.Failed -> {
                    _state.update {
                        it.copy(
                            isTesting = false,
                            connectionError = result.error,
                        )
                    }
                }
            }
        }
    }

    private fun runKeySetup() {
        val current = _state.value
        val draft = toDraft(current)
        _state.update { it.copy(isSettingUpKey = true, keySetupError = null) }
        viewModelScope.launch {
            when (val outcome = gateway.setupKeyLogin(draft)) {
                KeySetupOutcome.Success -> {
                    _state.update {
                        it.copy(
                            isSettingUpKey = false,
                            password = "",
                            finishedSetup = true,
                        )
                    }
                }
                is KeySetupOutcome.Failure -> {
                    // Keep password intact on any failure (F005-R4).
                    _state.update {
                        it.copy(
                            isSettingUpKey = false,
                            keySetupError = outcome.message,
                        )
                    }
                }
            }
        }
    }
}
