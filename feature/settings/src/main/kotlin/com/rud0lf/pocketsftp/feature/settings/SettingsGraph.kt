package com.rud0lf.pocketsftp.feature.settings

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.HelpOutline
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.BugReport
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.NotificationsNone
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.rud0lf.pocketsftp.core.api.AppSettingsState
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.ui.R as CoreUiR
import com.rud0lf.pocketsftp.core.ui.components.CenteredContent
import com.rud0lf.pocketsftp.core.ui.components.PocketCodeBlock
import com.rud0lf.pocketsftp.core.ui.components.PocketRowTile
import com.rud0lf.pocketsftp.core.ui.theme.Dimens
import com.rud0lf.pocketsftp.core.ui.theme.PocketTheme
import kotlinx.coroutines.launch

object SettingsRoutes {
    const val SETTINGS = "settings"
    const val HELP = "help"
    const val COMPUTERS = "computers"
}

fun NavGraphBuilder.settingsGraph(
    onAddComputer: () -> Unit,
    onOpenHelp: () -> Unit,
    onBack: () -> Unit,
    onOpenNotificationSettings: () -> Unit,
) {
    composable(SettingsRoutes.SETTINGS) {
        val vm: SettingsViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        SettingsScreen(
            state = state,
            onBack = onBack,
            onToggleHidden = vm::setShowHidden,
            onCycleConflictChoice = vm::cycleConflictChoice,
            onToggleCrashReporting = vm::setCrashReporting,
            onOpenHelp = onOpenHelp,
            onOpenNotifications = onOpenNotificationSettings,
        )
    }
    composable(SettingsRoutes.HELP) {
        SetupHelpScreen(
            onBack = onBack,
            onAddComputer = onAddComputer,
        )
    }
}

/** S23 Settings and privacy — matches PDF page 9 (v1.1 items hidden per F019-R5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SettingsScreen(
    state: AppSettingsState,
    onBack: () -> Unit,
    onToggleHidden: (Boolean) -> Unit,
    onCycleConflictChoice: () -> Unit,
    onToggleCrashReporting: (Boolean) -> Unit,
    onOpenHelp: () -> Unit,
    onOpenNotifications: () -> Unit,
) {
    val conflictLabel = when (state.defaultConflictChoice) {
        null -> stringResource(CoreUiR.string.settings_ask_every_time)
        ConflictChoice.KEEP_BOTH -> stringResource(CoreUiR.string.keep_both)
        ConflictChoice.REPLACE -> stringResource(CoreUiR.string.replace)
        ConflictChoice.SKIP -> stringResource(CoreUiR.string.skip)
    }
    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreUiR.string.settings_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(CoreUiR.string.back))
                    }
                },
            )
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(bottom = Dimens.space6),
            ) {
                SectionLabel(stringResource(CoreUiR.string.settings_section_files))
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.ArrowDownward) },
                    headlineContent = { Text(stringResource(CoreUiR.string.settings_download_location)) },
                    supportingContent = { Text(state.downloadLocation) },
                )
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.Description) },
                    headlineContent = { Text(stringResource(CoreUiR.string.show_hidden_files)) },
                    supportingContent = { Text(if (state.showHiddenFiles) "On" else "Off") },
                    trailingContent = {
                        Switch(checked = state.showHiddenFiles, onCheckedChange = onToggleHidden)
                    },
                )
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.SwapVert) },
                    headlineContent = { Text(stringResource(CoreUiR.string.settings_if_exists)) },
                    supportingContent = { Text(conflictLabel) },
                    modifier = Modifier.clickable(onClick = onCycleConflictChoice),
                )

                SectionLabel(stringResource(CoreUiR.string.settings_section_security))
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.Key) },
                    headlineContent = { Text(stringResource(CoreUiR.string.settings_key_login)) },
                    supportingContent = {
                        Text(
                            if (state.keyLoginActive && state.computerLabel != null) {
                                stringResource(CoreUiR.string.settings_key_on, state.computerLabel!!)
                            } else {
                                stringResource(CoreUiR.string.settings_key_off)
                            }
                        )
                    },
                )
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.BugReport) },
                    headlineContent = { Text(stringResource(CoreUiR.string.settings_crash_reporting)) },
                    supportingContent = { Text(stringResource(CoreUiR.string.settings_crash_reporting_sub)) },
                    trailingContent = {
                        Switch(checked = state.crashReportingEnabled, onCheckedChange = onToggleCrashReporting)
                    },
                )

                SectionLabel(stringResource(CoreUiR.string.settings_section_more))
                ListItem(
                    leadingContent = { PocketRowTile(Icons.AutoMirrored.Rounded.HelpOutline) },
                    headlineContent = { Text(stringResource(CoreUiR.string.setup_help)) },
                    modifier = Modifier.clickable(onClick = onOpenHelp),
                )
                ListItem(
                    leadingContent = { PocketRowTile(Icons.Rounded.NotificationsNone) },
                    headlineContent = { Text(stringResource(CoreUiR.string.settings_notifications)) },
                    supportingContent = { Text(stringResource(CoreUiR.string.settings_notifications_sub)) },
                    modifier = Modifier.clickable(onClick = onOpenNotifications),
                )
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = Dimens.space4,
            end = Dimens.space4,
            top = Dimens.space4,
            bottom = Dimens.space1,
        ),
    )
}

/** S24 Setup help — matches PDF page 9. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SetupHelpScreen(
    onBack: () -> Unit,
    onAddComputer: () -> Unit,
) {
    val clipboard = LocalClipboardManager.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val allCommands = stringResource(CoreUiR.string.help_all_commands)
    val copiedMessage = stringResource(CoreUiR.string.commands_copied)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreUiR.string.help_title)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(CoreUiR.string.back))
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
            ) {
                FilledTonalButton(
                    onClick = {
                        clipboard.setText(AnnotatedString(allCommands))
                        scope.launch { snackbarHostState.showSnackbar(copiedMessage) }
                    },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(stringResource(CoreUiR.string.copy_all_commands))
                }
                Button(
                    onClick = onAddComputer,
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(52.dp),
                ) {
                    Text(stringResource(CoreUiR.string.add_computer))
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
                verticalArrangement = Arrangement.spacedBy(Dimens.space4),
            ) {
                HelpCommandStep(
                    title = stringResource(CoreUiR.string.help_step_1_title),
                    command = stringResource(CoreUiR.string.help_cmd_install),
                )
                HelpCommandStep(
                    title = stringResource(CoreUiR.string.help_step_2_title),
                    command = stringResource(CoreUiR.string.help_cmd_ufw),
                )
                HelpCommandStep(
                    title = stringResource(CoreUiR.string.help_step_3_title),
                    command = stringResource(CoreUiR.string.help_cmd_ip),
                )
                HelpCommandStep(
                    title = stringResource(CoreUiR.string.help_step_4_title),
                    command = stringResource(CoreUiR.string.command_fingerprint),
                )
                Text(
                    text = stringResource(CoreUiR.string.help_laptop_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(modifier = Modifier.height(Dimens.space4))
            }
        }
    }
}

@Composable
private fun HelpCommandStep(title: String, command: String) {
    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
        Text(text = title, style = MaterialTheme.typography.titleMedium)
        PocketCodeBlock(value = command)
    }
}

@Preview(showBackground = true)
@Composable
private fun SettingsPreview() {
    PocketTheme(darkTheme = false) {
        SettingsScreen(
            state = AppSettingsState(keyLoginActive = true, computerLabel = "Home laptop"),
            onBack = {},
            onToggleHidden = {},
            onCycleConflictChoice = {},
            onToggleCrashReporting = {},
            onOpenHelp = {},
            onOpenNotifications = {},
        )
    }
}

@Preview(showBackground = true)
@Composable
private fun SetupHelpPreview() {
    PocketTheme(darkTheme = false) {
        SetupHelpScreen(onBack = {}, onAddComputer = {})
    }
}
