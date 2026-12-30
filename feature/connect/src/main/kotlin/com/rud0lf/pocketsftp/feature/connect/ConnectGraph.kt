package com.rud0lf.pocketsftp.feature.connect

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Laptop
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.rud0lf.pocketsftp.core.api.AppError
import com.rud0lf.pocketsftp.core.api.ConnectionError
import com.rud0lf.pocketsftp.core.api.ProfileFieldError
import com.rud0lf.pocketsftp.core.api.ServerIdentity
import com.rud0lf.pocketsftp.core.ui.R as CoreUiR
import com.rud0lf.pocketsftp.core.ui.components.CenteredContent
import com.rud0lf.pocketsftp.core.ui.components.PocketCodeBlock
import com.rud0lf.pocketsftp.core.ui.components.PocketHeroTile
import com.rud0lf.pocketsftp.core.ui.components.PocketRowTile
import com.rud0lf.pocketsftp.core.ui.theme.Dimens
import com.rud0lf.pocketsftp.core.ui.theme.PocketTheme

object ConnectRoutes {
    const val WELCOME = "welcome"
    const val EDIT_COMPUTER = "computer/edit"
    const val KEY_SETUP = "computer/key"
    const val CHANGED_IDENTITY = "computer/changed"
}

fun NavGraphBuilder.connectGraph(
    onAddComputer: () -> Unit,
    onOpenHelp: () -> Unit,
    onBack: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRequestLocalNetworkPermission: (onResult: (Boolean) -> Unit) -> Unit,
    onEnterBrowser: () -> Unit,
    onRemovedComputer: () -> Unit,
) {
    composable(ConnectRoutes.WELCOME) {
        WelcomeScreen(
            onAddComputer = onAddComputer,
            onOpenHelp = onOpenHelp,
        )
    }

    composable(ConnectRoutes.EDIT_COMPUTER) {
        val vm: ConnectViewModel = hiltViewModel()
        val uiState by vm.state.collectAsStateWithLifecycle()

        LaunchedEffect(uiState.needsRuntimeLocalNetworkPermission) {
            if (uiState.needsRuntimeLocalNetworkPermission) {
                vm.onAction(ConnectAction.ConsumedLocalNetworkRequest)
                onRequestLocalNetworkPermission { granted ->
                    vm.onAction(ConnectAction.LocalNetworkPermissionResult(granted))
                }
            }
        }
        LaunchedEffect(uiState.finishedSetup) {
            if (uiState.finishedSetup) {
                vm.onAction(ConnectAction.ConsumedFinishedSetup)
                onEnterBrowser()
            }
        }
        LaunchedEffect(uiState.removedComputer) {
            if (uiState.removedComputer) {
                vm.onAction(ConnectAction.ConsumedRemovedComputer)
                onRemovedComputer()
            }
        }

        when {
            uiState.changedIdentity != null -> {
                ChangedIdentityScreen(
                    state = uiState.changedIdentity!!,
                    onKeepBlocked = { vm.onAction(ConnectAction.KeepBlockedClicked) },
                    onReplaceKey = { vm.onAction(ConnectAction.ReplaceKeyRequested) },
                )
            }
            uiState.connectedCanSetupKey && !uiState.finishedSetup -> {
                KeySetupScreen(
                    isSettingUp = uiState.isSettingUpKey,
                    errorMessage = uiState.keySetupError,
                    onSetupKey = { vm.onAction(ConnectAction.SetupKeyClicked) },
                    onSkip = { vm.onAction(ConnectAction.SkipKeyClicked) },
                )
            }
            else -> {
                EditComputerScreen(
                    state = uiState,
                    onAction = vm::onAction,
                    onBack = onBack,
                    onOpenHelp = onOpenHelp,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }

        ConnectOverlays(
            overlay = uiState.overlay,
            onAction = vm::onAction,
        )
    }
}

/** S01 Welcome — matches PDF page 2 / page 4. */
@Composable
internal fun WelcomeScreen(
    onAddComputer: () -> Unit,
    onOpenHelp: () -> Unit,
) {
    Surface(color = MaterialTheme.colorScheme.background, modifier = Modifier.fillMaxSize()) {
        CenteredContent {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .safeDrawingPadding()
                    .padding(horizontal = Dimens.space6, vertical = Dimens.space6),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Spacer(modifier = Modifier.weight(1.1f))
                Box(
                    modifier = Modifier
                        .size(84.dp)
                        .clip(RoundedCornerShape(24.dp))
                        .background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        painter = painterResource(CoreUiR.drawable.ic_pocketsftp_mark),
                        contentDescription = stringResource(CoreUiR.string.app_name),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(46.dp),
                    )
                }
                Spacer(modifier = Modifier.height(Dimens.space6))
                Text(
                    text = stringResource(CoreUiR.string.welcome_title),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Medium,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Spacer(modifier = Modifier.height(Dimens.space2))
                Text(
                    text = stringResource(CoreUiR.string.welcome_body),
                    style = MaterialTheme.typography.bodyLarge,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.weight(1.4f))

                Text(
                    text = "On your Ubuntu computer you need:",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.fillMaxWidth(),
                )
                Spacer(modifier = Modifier.height(Dimens.space3))
                ChecklistRow(
                    icon = Icons.Rounded.Laptop,
                    title = stringResource(CoreUiR.string.welcome_req_ssh),
                    subtitle = stringResource(CoreUiR.string.welcome_req_ssh_sub),
                )
                Spacer(modifier = Modifier.height(Dimens.space3))
                ChecklistRow(
                    icon = Icons.Rounded.Wifi,
                    title = stringResource(CoreUiR.string.welcome_req_wifi),
                    subtitle = stringResource(CoreUiR.string.welcome_req_wifi_sub),
                )
                Spacer(modifier = Modifier.height(Dimens.space6))
                Button(
                    onClick = onAddComputer,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(stringResource(CoreUiR.string.add_computer))
                }
                Spacer(modifier = Modifier.height(Dimens.space2))
                TextButton(
                    onClick = onOpenHelp,
                    modifier = Modifier.height(Dimens.minTouch),
                ) {
                    Text(stringResource(CoreUiR.string.setup_help))
                }
            }
        }
    }
}

@Composable
private fun ChecklistRow(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    subtitle: String,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PocketRowTile(icon = icon, size = 44.dp, iconSize = 22.dp)
        Spacer(modifier = Modifier.width(Dimens.space4))
        Column {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** S02 Add computer (with S21 login error banner) — matches PDF pages 4 & 8. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun EditComputerScreen(
    state: ConnectUiState,
    onAction: (ConnectAction) -> Unit,
    onBack: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    var passwordVisible by remember { mutableStateOf(false) }
    val loginRejected = (state.connectionError as? AppError.Connection)?.reason == ConnectionError.LOGIN_REJECTED
    val hostError = state.showValidationErrors && ProfileFieldError.HOST_REQUIRED in state.fieldErrors
    val portError = state.showValidationErrors && ProfileFieldError.PORT_OUT_OF_RANGE in state.fieldErrors
    val userError = (state.showValidationErrors && ProfileFieldError.USERNAME_REQUIRED in state.fieldErrors) || loginRejected
    val passError = (state.showValidationErrors && ProfileFieldError.PASSWORD_REQUIRED in state.fieldErrors) || loginRejected
    val fieldShape = RoundedCornerShape(8.dp)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreUiR.string.add_computer)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(CoreUiR.string.back))
                    }
                },
            )
        },
        bottomBar = {
            Surface(color = MaterialTheme.colorScheme.background) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .windowInsetsPadding(WindowInsets.navigationBars.union(WindowInsets.ime))
                        .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space1),
                ) {
                    Button(
                        onClick = { onAction(ConnectAction.TestConnectionClicked) },
                        enabled = state.canSubmit,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        if (state.isTesting) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(18.dp),
                                strokeWidth = 2.dp,
                                color = MaterialTheme.colorScheme.onPrimary,
                            )
                            Spacer(modifier = Modifier.size(Dimens.space2))
                            Text(stringResource(CoreUiR.string.testing_connection))
                        } else {
                            Text(stringResource(CoreUiR.string.test_connection))
                        }
                    }
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.space4, vertical = Dimens.space2),
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            ) {
                state.connectionError?.let { error ->
                    ConnectionErrorBanner(
                        error = error,
                        onOpenHelp = onOpenHelp,
                        onOpenAppSettings = onOpenAppSettings,
                    )
                }

                OutlinedTextField(
                    value = state.label,
                    onValueChange = { onAction(ConnectAction.LabelChanged(it)) },
                    label = { Text(stringResource(CoreUiR.string.field_name)) },
                    enabled = !state.isTesting,
                    singleLine = true,
                    shape = fieldShape,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.host,
                    onValueChange = { onAction(ConnectAction.HostChanged(it)) },
                    label = { Text(stringResource(CoreUiR.string.field_host)) },
                    enabled = !state.isTesting,
                    singleLine = true,
                    shape = fieldShape,
                    isError = hostError,
                    supportingText = if (hostError) {
                        { Text(stringResource(CoreUiR.string.error_required, stringResource(CoreUiR.string.field_host))) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.port,
                    onValueChange = { onAction(ConnectAction.PortChanged(it)) },
                    label = { Text(stringResource(CoreUiR.string.field_port)) },
                    enabled = !state.isTesting,
                    singleLine = true,
                    shape = fieldShape,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    isError = portError,
                    supportingText = if (portError) {
                        { Text(stringResource(CoreUiR.string.error_port)) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.username,
                    onValueChange = { onAction(ConnectAction.UsernameChanged(it)) },
                    label = { Text(stringResource(CoreUiR.string.field_username)) },
                    enabled = !state.isTesting,
                    singleLine = true,
                    shape = fieldShape,
                    isError = userError,
                    supportingText = if (state.showValidationErrors && ProfileFieldError.USERNAME_REQUIRED in state.fieldErrors) {
                        { Text(stringResource(CoreUiR.string.error_required, stringResource(CoreUiR.string.field_username))) }
                    } else null,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = state.password,
                    onValueChange = { onAction(ConnectAction.PasswordChanged(it)) },
                    label = { Text(stringResource(CoreUiR.string.field_password)) },
                    enabled = !state.isTesting,
                    singleLine = true,
                    shape = fieldShape,
                    isError = passError,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                imageVector = if (passwordVisible) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                contentDescription = stringResource(
                                    if (passwordVisible) CoreUiR.string.hide_password else CoreUiR.string.show_password
                                ),
                            )
                        }
                    },
                    supportingText = when {
                        state.showValidationErrors && ProfileFieldError.PASSWORD_REQUIRED in state.fieldErrors -> {
                            { Text(stringResource(CoreUiR.string.error_required, stringResource(CoreUiR.string.field_password))) }
                        }
                        state.hasSavedKeyLogin && state.password.isEmpty() -> {
                            { Text("Key login is on \u2014 leave blank to use your key") }
                        }
                        else -> null
                    },
                    modifier = Modifier.fillMaxWidth(),
                )

                // Tinted Remember password row matching S02 design.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(16.dp))
                        .background(
                            if (state.rememberPassword) {
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainer
                            }
                        )
                        .clickable(enabled = !state.isTesting) {
                            onAction(ConnectAction.RememberPasswordChanged(!state.rememberPassword))
                        }
                        .padding(horizontal = Dimens.space2, vertical = Dimens.space2),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(
                        checked = state.rememberPassword,
                        onCheckedChange = { onAction(ConnectAction.RememberPasswordChanged(it)) },
                        enabled = !state.isTesting,
                    )
                    Column {
                        Text(
                            stringResource(CoreUiR.string.remember_password),
                            style = MaterialTheme.typography.bodyLarge,
                        )
                        Text(
                            stringResource(CoreUiR.string.remember_password_hint),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (state.existingProfileId != null) {
                    TextButton(
                        onClick = { onAction(ConnectAction.RemoveComputerClicked) },
                        colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(stringResource(CoreUiR.string.remove_computer))
                    }
                }
                Spacer(modifier = Modifier.height(Dimens.space4))
            }
        }
    }
}

@Composable
private fun ConnectionErrorBanner(
    error: AppError,
    onOpenHelp: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val reason = (error as? AppError.Connection)?.reason
    val message = when (reason) {
        ConnectionError.LOGIN_REJECTED -> stringResource(CoreUiR.string.error_login)
        ConnectionError.REFUSED -> stringResource(CoreUiR.string.error_refused)
        ConnectionError.SFTP_DISABLED -> stringResource(CoreUiR.string.error_sftp_off)
        ConnectionError.TIMEOUT -> stringResource(CoreUiR.string.error_timeout)
        ConnectionError.LOCAL_NETWORK_DENIED -> stringResource(CoreUiR.string.error_network_denied)
        else -> stringResource(CoreUiR.string.unreachable_body)
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.errorContainer)
            .padding(Dimens.space4),
        verticalArrangement = Arrangement.spacedBy(Dimens.space1),
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer,
        )
        if (reason == ConnectionError.LOCAL_NETWORK_DENIED) {
            TextButton(onClick = onOpenAppSettings) {
                Text(stringResource(CoreUiR.string.open_settings))
            }
        } else if (reason != ConnectionError.LOGIN_REJECTED) {
            TextButton(onClick = onOpenHelp) {
                Text(stringResource(CoreUiR.string.setup_help))
            }
        }
    }
}

/** S05 Changed identity — matches PDF page 8. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ChangedIdentityScreen(
    state: ChangedIdentityState,
    onKeepBlocked: () -> Unit,
    onReplaceKey: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreUiR.string.security_warning)) },
                navigationIcon = {
                    IconButton(onClick = onKeepBlocked) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(CoreUiR.string.close))
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = onKeepBlocked,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(stringResource(CoreUiR.string.keep_blocked))
                }
                TextButton(
                    onClick = onReplaceKey,
                    colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.primary),
                ) {
                    Text(stringResource(CoreUiR.string.replace_key))
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.space6, vertical = Dimens.space4),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                BoxCenter {
                    PocketHeroTile(
                        icon = Icons.Rounded.Warning,
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                        contentColor = MaterialTheme.colorScheme.error,
                    )
                }
                Text(
                    text = stringResource(CoreUiR.string.changed_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    text = stringResource(CoreUiR.string.changed_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                PocketCodeBlock(
                    label = stringResource(CoreUiR.string.trusted_before),
                    value = state.expectedFingerprint,
                )
                PocketCodeBlock(
                    label = stringResource(CoreUiR.string.received_now),
                    value = state.received.sha256Fingerprint,
                )
            }
        }
    }
}

/** S06 Key setup — matches PDF page 4. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun KeySetupScreen(
    isSettingUp: Boolean,
    errorMessage: String?,
    onSetupKey: () -> Unit,
    onSkip: () -> Unit,
) {
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = {},
                navigationIcon = {
                    IconButton(onClick = onSkip, enabled = !isSettingUp) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(CoreUiR.string.close))
                    }
                },
            )
        },
        bottomBar = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Button(
                    onClick = onSetupKey,
                    enabled = !isSettingUp,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    if (isSettingUp) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.onPrimary,
                        )
                        Spacer(modifier = Modifier.size(Dimens.space2))
                        Text(stringResource(CoreUiR.string.key_setting_up))
                    } else {
                        Text(stringResource(CoreUiR.string.key_setup))
                    }
                }
                TextButton(
                    onClick = onSkip,
                    enabled = !isSettingUp,
                ) {
                    Text(stringResource(CoreUiR.string.key_skip))
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Dimens.space6),
                verticalArrangement = Arrangement.spacedBy(Dimens.space4, Alignment.CenterVertically),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                PocketHeroTile(icon = Icons.Rounded.Key)
                Text(
                    text = stringResource(CoreUiR.string.key_title),
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = stringResource(CoreUiR.string.key_body),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                errorMessage?.let { msg ->
                    Text(
                        text = "${stringResource(CoreUiR.string.key_setup_failed)}\n$msg",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(12.dp))
                            .background(MaterialTheme.colorScheme.errorContainer)
                            .padding(Dimens.space4),
                    )
                }
            }
        }
    }
}

@Composable
private fun BoxCenter(content: @Composable () -> Unit) {
    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
        content()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ConnectOverlays(
    overlay: ConnectOverlay,
    onAction: (ConnectAction) -> Unit,
) {
    when (overlay) {
        ConnectOverlay.None -> Unit
        ConnectOverlay.LocalNetworkRationale -> {
            ModalBottomSheet(onDismissRequest = { onAction(ConnectAction.LocalNetworkDismiss) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.space6, vertical = Dimens.space4),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PocketHeroTile(icon = Icons.Rounded.Wifi)
                    Text(
                        text = stringResource(CoreUiR.string.network_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(CoreUiR.string.network_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    Spacer(modifier = Modifier.height(Dimens.space1))
                    Button(
                        onClick = { onAction(ConnectAction.LocalNetworkContinue) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(stringResource(CoreUiR.string.continue_action))
                    }
                    TextButton(onClick = { onAction(ConnectAction.LocalNetworkDismiss) }) {
                        Text(stringResource(CoreUiR.string.not_now))
                    }
                }
            }
        }
        is ConnectOverlay.VerifyIdentity -> {
            val clipboard = LocalClipboardManager.current
            val cmd = stringResource(CoreUiR.string.command_fingerprint)
            // F004-R2: Prevent accidental swipe dismissal; only explicit Trust/Cancel or Back.
            val sheetState = rememberModalBottomSheetState(
                skipPartiallyExpanded = true,
                confirmValueChange = { it != SheetValue.Hidden },
            )
            ModalBottomSheet(
                onDismissRequest = { onAction(ConnectAction.TrustCancelled) },
                sheetState = sheetState,
                dragHandle = null,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(Dimens.space6),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    PocketHeroTile(icon = Icons.Rounded.Shield)
                    Text(
                        text = stringResource(CoreUiR.string.trust_title),
                        style = MaterialTheme.typography.headlineSmall,
                        textAlign = TextAlign.Center,
                    )
                    Text(
                        text = stringResource(CoreUiR.string.trust_body),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                    PocketCodeBlock(value = cmd)
                    TextButton(onClick = { clipboard.setText(AnnotatedString(cmd)) }) {
                        Icon(Icons.Rounded.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(Dimens.space1))
                        Text(stringResource(CoreUiR.string.copy_command))
                    }
                    PocketCodeBlock(
                        label = stringResource(CoreUiR.string.fingerprint_label),
                        value = overlay.identity.sha256Fingerprint,
                    )
                    Button(
                        onClick = { onAction(ConnectAction.TrustConfirmed) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) {
                        Text(stringResource(CoreUiR.string.trust_confirm))
                    }
                    TextButton(onClick = { onAction(ConnectAction.TrustCancelled) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                }
            }
        }
        ConnectOverlay.ConfirmReplaceChangedKey -> {
            AlertDialog(
                onDismissRequest = { onAction(ConnectAction.ReplaceKeyDialogDismissed) },
                title = { Text(stringResource(CoreUiR.string.replace_key_confirm_title)) },
                text = { Text(stringResource(CoreUiR.string.replace_key_confirm_body)) },
                confirmButton = {
                    Button(
                        onClick = { onAction(ConnectAction.ReplaceKeyConfirmed) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(CoreUiR.string.replace_key_confirm_button))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(ConnectAction.ReplaceKeyDialogDismissed) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
        ConnectOverlay.ConfirmRemoveComputer -> {
            AlertDialog(
                onDismissRequest = { onAction(ConnectAction.RemoveComputerDismissed) },
                title = { Text(stringResource(CoreUiR.string.remove_computer_title)) },
                text = { Text(stringResource(CoreUiR.string.remove_computer_body)) },
                confirmButton = {
                    Button(
                        onClick = { onAction(ConnectAction.RemoveComputerConfirmed) },
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                    ) {
                        Text(stringResource(CoreUiR.string.delete_permanently))
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(ConnectAction.RemoveComputerDismissed) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
    }
}

@Preview(showBackground = true)
@Composable
private fun WelcomePreview() {
    PocketTheme(darkTheme = false) { WelcomeScreen({}, {}) }
}

@Preview(showBackground = true)
@Composable
private fun EditComputerPreview() {
    PocketTheme(darkTheme = false) {
        EditComputerScreen(
            state = ConnectUiState(label = "Home laptop", host = "192.168.1.20", username = "alex"),
            onAction = {},
            onBack = {},
            onOpenHelp = {},
            onOpenAppSettings = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun ChangedIdentityPreview() {
    PocketTheme(darkTheme = true) {
        ChangedIdentityScreen(
            state = ChangedIdentityState(
                expectedFingerprint = "SHA256:oldFingerprintExample1234567890",
                received = ServerIdentity(
                    host = "192.168.1.20",
                    port = 22,
                    algorithm = "ssh-ed25519",
                    publicKeyBytes = byteArrayOf(1),
                    sha256Fingerprint = "SHA256:newFingerprintExample9876543210",
                ),
            ),
            onKeepBlocked = {},
            onReplaceKey = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun KeySetupPreview() {
    PocketTheme(darkTheme = false) { KeySetupScreen(false, null, {}, {}) }
}
