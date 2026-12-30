package com.rud0lf.pocketsftp.feature.browser

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.ListItemDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavType
import androidx.navigation.compose.composable
import androidx.navigation.navArgument
import com.rud0lf.pocketsftp.core.api.BrowserSortField
import com.rud0lf.pocketsftp.core.api.FileNode
import com.rud0lf.pocketsftp.core.api.FsId
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PhoneAccessMode
import com.rud0lf.pocketsftp.core.ui.R as CoreUiR
import com.rud0lf.pocketsftp.core.ui.components.CenteredContent
import com.rud0lf.pocketsftp.core.ui.components.EmptyActionState
import com.rud0lf.pocketsftp.core.ui.components.PillSegmentedTabs
import com.rud0lf.pocketsftp.core.ui.components.PocketHeroTile
import com.rud0lf.pocketsftp.core.ui.components.PocketRowTile
import com.rud0lf.pocketsftp.core.ui.components.iconForNode
import com.rud0lf.pocketsftp.core.ui.theme.Dimens
import com.rud0lf.pocketsftp.core.ui.theme.PocketTheme
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

object BrowserRoutes {
    const val MAIN = "browser"
}

/**
 * Single Browser destination holding BOTH Phone and Computer tabs inside one smooth HorizontalPager
 * with one persistent TopAppBar and PillSegmentedTabs — completely eliminates tab-switch flicker!
 */
fun NavGraphBuilder.browserGraph(
    onAddComputer: () -> Unit,
    onOpenTransfers: () -> Unit,
    onOpenSettings: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onRequestNotificationPermission: () -> Unit,
    onPickFilesWithSystem: () -> Unit,
) {
    composable(
        route = BrowserRoutes.MAIN,
        arguments = listOf(
            navArgument(BrowserViewModel.ARG_INITIAL_TAB) {
                type = NavType.StringType
                defaultValue = BrowserViewModel.TAB_PHONE
            }
        ),
    ) { backStackEntry ->
        val phoneVm: BrowserViewModel = hiltViewModel(
            viewModelStoreOwner = backStackEntry,
            key = "browser_phone",
        )
        val computerVm: BrowserViewModel = hiltViewModel(
            viewModelStoreOwner = backStackEntry,
            key = "browser_computer",
        )
        // Ensure each VM strictly owns its tab regardless of nav arg defaults.
        LaunchedEffect(Unit) {
            computerVm.onAction(BrowserAction.SwitchTab(BrowserTab.COMPUTER))
        }

        val phoneState by phoneVm.state.collectAsStateWithLifecycle()
        val computerState by computerVm.state.collectAsStateWithLifecycle()
        val reconnectStatus by phoneVm.reconnectStatus.collectAsStateWithLifecycle()
        val pagerState = rememberPagerState(initialPage = 0, pageCount = { 2 })
        val scope = rememberCoroutineScope()
        val activeState = if (pagerState.currentPage == 0) phoneState else computerState
        val activeVm = if (pagerState.currentPage == 0) phoneVm else computerVm

        LaunchedEffect(phoneState.requestNotificationsEvent, computerState.requestNotificationsEvent) {
            if (phoneState.requestNotificationsEvent) {
                phoneVm.onAction(BrowserAction.ConsumedNotificationRequest)
                onRequestNotificationPermission()
            }
            if (computerState.requestNotificationsEvent) {
                computerVm.onAction(BrowserAction.ConsumedNotificationRequest)
                onRequestNotificationPermission()
            }
        }
        LaunchedEffect(phoneState.openTransfersEvent, computerState.openTransfersEvent) {
            if (phoneState.openTransfersEvent) {
                phoneVm.onAction(BrowserAction.ConsumedOpenTransfers)
                onOpenTransfers()
            }
            if (computerState.openTransfersEvent) {
                computerVm.onAction(BrowserAction.ConsumedOpenTransfers)
                onOpenTransfers()
            }
        }

        BackHandler(
            enabled = activeState.isSelecting ||
                activeState.overlay != BrowserOverlay.None ||
                activeState.breadcrumbs.size > 1
        ) {
            activeVm.handleBack()
        }

        val snackbarHostState = remember { SnackbarHostState() }
        LaunchedEffect(activeState.snackbarMessage) {
            val msg = activeState.snackbarMessage ?: return@LaunchedEffect
            snackbarHostState.showSnackbar(msg)
            activeVm.onAction(BrowserAction.ClearSnackbar)
        }

        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            snackbarHost = { SnackbarHost(snackbarHostState) },
            topBar = {
                BrowserTopBar(
                    state = activeState,
                    isPhoneTab = pagerState.currentPage == 0,
                    onOpenTransfers = onOpenTransfers,
                    onOpenComputerProfile = onAddComputer,
                    onOpenViewOptions = { activeVm.onAction(BrowserAction.OpenViewOptions) },
                    onOpenSettings = onOpenSettings,
                    onClearSelection = { activeVm.onAction(BrowserAction.ClearSelection) },
                    onRenameSelected = {
                        activeState.selectedNodes.singleOrNull()?.let {
                            activeVm.onAction(BrowserAction.OpenRename(it))
                        }
                    },
                    onDeleteSelected = {
                        activeVm.onAction(BrowserAction.OpenDelete(activeState.selectedNodes))
                    },
                )
            },
            floatingActionButton = {
                if (pagerState.currentPage == 1 &&
                    !activeState.isSelecting &&
                    activeState.errorMessage == null &&
                    activeState.currentDir != null
                ) {
                    ExtendedFloatingActionButton(
                        onClick = { computerVm.onAction(BrowserAction.OpenAddMenu) },
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        shape = RoundedCornerShape(16.dp),
                        icon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                        text = { Text(stringResource(CoreUiR.string.new_button)) },
                        modifier = Modifier.height(Dimens.fabHeight),
                    )
                }
            },
            bottomBar = {
                if (activeState.isSelecting) {
                    SelectionBottomFooter(
                        state = activeState,
                        onChangeDestination = { activeVm.onAction(BrowserAction.OpenDestinationPicker) },
                        onTransfer = { activeVm.onAction(BrowserAction.StartTransferAction) },
                    )
                }
            },
        ) { padding ->
            CenteredContent(modifier = Modifier.padding(padding)) {
                Column(modifier = Modifier.fillMaxSize()) {
                    // Persistent pill-shaped segmented tab bar (matches S07, S08, S28, S29)
                    PillSegmentedTabs(
                        tabs = listOf(
                            stringResource(CoreUiR.string.tab_phone),
                            stringResource(CoreUiR.string.tab_computer),
                        ),
                        selectedIndex = pagerState.currentPage,
                        onTabSelected = { idx ->
                            scope.launch {
                                pagerState.animateScrollToPage(
                                    page = idx,
                                    animationSpec = tween(220, easing = FastOutSlowInEasing),
                                )
                            }
                        },
                        modifier = Modifier.padding(horizontal = Dimens.space4, vertical = Dimens.space2),
                    )

                    HorizontalPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                        beyondViewportPageCount = 1,
                    ) { page ->
                        if (page == 0) {
                            BrowserTabPage(
                                state = phoneState,
                                onAction = phoneVm::onAction,
                                onAddComputer = onAddComputer,
                                onRequestAllFilesAccess = onRequestAllFilesAccess,
                                onPickFilesWithSystem = onPickFilesWithSystem,
                            )
                        } else {
                            val effectiveComputerState = if (computerState.tab == BrowserTab.COMPUTER) {
                                computerState
                            } else {
                                BrowserUiState(
                                    tab = BrowserTab.COMPUTER,
                                    computerLabel = computerState.computerLabel,
                                    isLoading = true,
                                )
                            }
                            BrowserTabPage(
                                state = effectiveComputerState,
                                onAction = computerVm::onAction,
                                onAddComputer = onAddComputer,
                                onRequestAllFilesAccess = onRequestAllFilesAccess,
                                onPickFilesWithSystem = onPickFilesWithSystem,
                            )
                        }
                    }
                }
            }
        }

        BrowserOverlays(
            state = activeState,
            onAction = activeVm::onAction,
            onReconnect = onAddComputer,
            onUploadFromPhone = {
                scope.launch {
                    pagerState.animateScrollToPage(0, animationSpec = tween(220, easing = FastOutSlowInEasing))
                }
            },
        )

        val rs = reconnectStatus
        if (rs is com.rud0lf.pocketsftp.core.api.ReconnectStatus.Reconnecting &&
            activeState.overlay !is BrowserOverlay.ReconnectPrompt
        ) {
            AlertDialog(
                onDismissRequest = { /* Keep visible until retry finishes or user taps Cancel */ },
                title = { Text("Reconnecting\u2026") },
                text = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(Dimens.space4),
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                        )
                        Text(
                            text = "Trying to reach ${rs.label} (attempt ${rs.attempt} of ${rs.maxAttempts})",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { activeVm.onAction(BrowserAction.CancelReconnect) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserTopBar(
    state: BrowserUiState,
    isPhoneTab: Boolean,
    onOpenTransfers: () -> Unit,
    onOpenComputerProfile: () -> Unit,
    onOpenViewOptions: () -> Unit,
    onOpenSettings: () -> Unit,
    onClearSelection: () -> Unit,
    onRenameSelected: () -> Unit,
    onDeleteSelected: () -> Unit,
) {
    if (state.isSelecting) {
        val sizeText = formatSize(state.selectedFileBytes)
        val subtitle = if (isPhoneTab) {
            "On this phone"
        } else if (state.selectionHasFolders) {
            stringResource(CoreUiR.string.selected_size_plus_folders, sizeText)
        } else {
            stringResource(CoreUiR.string.selected_size_suffix, sizeText)
        }
        TopAppBar(
            navigationIcon = {
                IconButton(onClick = onClearSelection) {
                    Icon(Icons.Rounded.Close, contentDescription = stringResource(CoreUiR.string.close))
                }
            },
            title = {
                Column {
                    Text(
                        text = pluralStringResource(
                            CoreUiR.plurals.selected_count,
                            state.selectedRefs.size,
                            state.selectedRefs.size,
                        ),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            actions = {
                if (!isPhoneTab) {
                    if (state.selectedRefs.size == 1) {
                        IconButton(onClick = onRenameSelected) {
                            Icon(Icons.Rounded.Edit, contentDescription = stringResource(CoreUiR.string.rename_move))
                        }
                    }
                    IconButton(onClick = onDeleteSelected) {
                        Icon(
                            Icons.Rounded.DeleteOutline,
                            contentDescription = stringResource(CoreUiR.string.delete_action),
                            tint = MaterialTheme.colorScheme.error,
                        )
                    }
                }
                IconButton(onClick = onOpenViewOptions) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(CoreUiR.string.view_options))
                }
            },
        )
    } else {
        TopAppBar(
            title = {},
            actions = {
                IconButton(onClick = onOpenTransfers) {
                    Icon(Icons.Rounded.SwapVert, contentDescription = stringResource(CoreUiR.string.transfers))
                }
                IconButton(onClick = onOpenComputerProfile) {
                    Icon(Icons.Rounded.Computer, contentDescription = stringResource(CoreUiR.string.computers_title))
                }
                IconButton(onClick = onOpenViewOptions) {
                    Icon(Icons.Rounded.Tune, contentDescription = stringResource(CoreUiR.string.view_options))
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(Icons.Rounded.MoreVert, contentDescription = stringResource(CoreUiR.string.settings_title))
                }
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun BrowserTabPage(
    state: BrowserUiState,
    onAction: (BrowserAction) -> Unit,
    onAddComputer: () -> Unit,
    onRequestAllFilesAccess: () -> Unit,
    onPickFilesWithSystem: () -> Unit,
) {
    if (state.tab == BrowserTab.PHONE && state.phoneAccessMode != PhoneAccessMode.ALL_FILES) {
        PhoneAccessOrPickerPane(
            mode = state.phoneAccessMode,
            onAllowAccess = onRequestAllFilesAccess,
            onUsePicker = {
                onAction(BrowserAction.UsePickerInstead)
                onPickFilesWithSystem()
            },
            onPickFiles = onPickFilesWithSystem,
        )
        return
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Subtle breadcrumb row matching S07, S08, S28, S29
        if (state.breadcrumbs.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = Dimens.space4, vertical = Dimens.space1),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                state.breadcrumbs.forEachIndexed { idx, crumb ->
                    if (idx > 0) {
                        Text(
                            text = " \u203A ",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Text(
                        text = crumb.label,
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (idx == state.breadcrumbs.lastIndex) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (idx == state.breadcrumbs.lastIndex) {
                            MaterialTheme.colorScheme.onSurface
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .clickable { onAction(BrowserAction.JumpToBreadcrumb(idx)) }
                            .padding(vertical = 6.dp, horizontal = 2.dp),
                    )
                }
            }
        }

        when {
            state.errorMessage != null -> {
                EmptyActionState(
                    icon = Icons.Rounded.Computer,
                    iconContainerColor = MaterialTheme.colorScheme.errorContainer,
                    iconContentColor = MaterialTheme.colorScheme.error,
                    title = stringResource(CoreUiR.string.not_connected_title),
                    body = state.errorMessage,
                    actionLabel = if (state.tab == BrowserTab.COMPUTER) {
                        stringResource(CoreUiR.string.add_computer)
                    } else {
                        stringResource(CoreUiR.string.try_again)
                    },
                    onAction = {
                        if (state.tab == BrowserTab.COMPUTER) onAddComputer()
                        else onAction(BrowserAction.Refresh)
                    },
                )
            }
            state.showSkeleton -> SkeletonList()
            state.items.isEmpty() && !state.isLoading -> {
                EmptyActionState(
                    icon = Icons.Rounded.FolderOpen,
                    title = stringResource(CoreUiR.string.empty_folder),
                    body = if (state.tab == BrowserTab.COMPUTER) {
                        stringResource(CoreUiR.string.computer_files_empty_body)
                    } else {
                        stringResource(CoreUiR.string.phone_files_empty_body)
                    },
                    actionLabel = if (state.tab == BrowserTab.COMPUTER) {
                        stringResource(CoreUiR.string.new_folder)
                    } else {
                        stringResource(CoreUiR.string.try_again)
                    },
                    onAction = {
                        if (state.tab == BrowserTab.COMPUTER) onAction(BrowserAction.OpenNewFolder)
                        else onAction(BrowserAction.Refresh)
                    },
                )
            }
            else -> {
                PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = { onAction(BrowserAction.Refresh) },
                    modifier = Modifier.fillMaxSize(),
                ) {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(horizontal = Dimens.space2),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        items(
                            items = state.items,
                            key = { it.ref.id },
                            contentType = { it.kind },
                        ) { node ->
                            FileRow(
                                node = node,
                                selected = node.ref in state.selectedRefs,
                                onIconClick = { onAction(BrowserAction.ToggleSelect(node)) },
                                onClick = {
                                    if (state.isSelecting || node.kind == NodeKind.FILE) {
                                        onAction(BrowserAction.ToggleSelect(node))
                                    } else if (node.kind == NodeKind.DIRECTORY) {
                                        onAction(BrowserAction.OpenFolder(node))
                                    }
                                },
                                onLongClick = { onAction(BrowserAction.ToggleSelect(node)) },
                            )
                        }
                        item { Spacer(modifier = Modifier.height(88.dp)) }
                    }
                }
            }
        }
    }
}

/** S27 Phone file access & picker fallback — matches PDF page 5. */
@Composable
private fun PhoneAccessOrPickerPane(
    mode: PhoneAccessMode,
    onAllowAccess: () -> Unit,
    onUsePicker: () -> Unit,
    onPickFiles: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(Dimens.space6),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(modifier = Modifier.weight(1f))
        PocketHeroTile(icon = Icons.Rounded.Folder)
        Spacer(modifier = Modifier.height(Dimens.space6))
        Text(
            text = stringResource(CoreUiR.string.access_title),
            style = MaterialTheme.typography.headlineSmall,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.height(Dimens.space2))
        Text(
            text = if (mode == PhoneAccessMode.NEEDS_PROMPT) {
                stringResource(CoreUiR.string.access_body)
            } else {
                stringResource(CoreUiR.string.picker_fallback_body)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Spacer(modifier = Modifier.weight(1f))
        if (mode == PhoneAccessMode.NEEDS_PROMPT) {
            Button(
                onClick = onAllowAccess,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(stringResource(CoreUiR.string.access_allow))
            }
            Spacer(modifier = Modifier.height(Dimens.space2))
            TextButton(onClick = onUsePicker) {
                Text(stringResource(CoreUiR.string.access_picker))
            }
        } else {
            Button(
                onClick = onPickFiles,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(stringResource(CoreUiR.string.pick_files_to_upload))
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun FileRow(
    node: FileNode,
    selected: Boolean,
    onIconClick: () -> Unit,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val kindLabel = when (node.kind) {
        NodeKind.DIRECTORY -> stringResource(CoreUiR.string.folder_label)
        NodeKind.SYMLINK -> stringResource(CoreUiR.string.link_label)
        else -> stringResource(CoreUiR.string.file_label)
    }
    val sizeText = remember(node.size) { node.size?.let(::formatSize) }
    val dateText = remember(node.modifiedAt) { node.modifiedAt?.let(::formatDate) }
    val supporting = listOfNotNull(
        if (node.kind == NodeKind.DIRECTORY) kindLabel else null,
        sizeText,
        dateText,
    ).joinToString(" \u00B7 ").ifEmpty { kindLabel }
    val talkBackDesc = "${node.name}, $supporting" + if (selected) ", selected" else ""
    val toggleLabel = if (selected) "Deselect" else "Select"

    val rowBg by animateColorAsState(
        targetValue = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f) else Color.Transparent,
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "rowBg",
    )
    val tileBg by animateColorAsState(
        targetValue = when {
            selected -> MaterialTheme.colorScheme.primary
            node.kind == NodeKind.DIRECTORY -> MaterialTheme.colorScheme.primaryContainer
            else -> MaterialTheme.colorScheme.surfaceContainer
        },
        animationSpec = tween(150, easing = FastOutSlowInEasing),
        label = "tileBg",
    )
    val tileTint = when {
        selected -> MaterialTheme.colorScheme.onPrimary
        node.kind == NodeKind.DIRECTORY -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(rowBg)
            .semantics {
                contentDescription = talkBackDesc
                customActions = listOf(
                    CustomAccessibilityAction(toggleLabel) {
                        onLongClick()
                        true
                    }
                )
            }
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(horizontal = Dimens.space2, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PocketRowTile(
            icon = iconForNode(node.name, node.kind, selected),
            containerColor = tileBg,
            contentColor = tileTint,
            size = 42.dp,
            iconSize = 22.dp,
            modifier = Modifier.clickable(onClick = onIconClick),
        )
        Spacer(modifier = Modifier.width(Dimens.space3))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = node.name,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
            )
            Text(
                text = supporting,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
    }
}

/** Bottom selection action bar matching S08 & S29 in PDF pages 5–6. */
@Composable
private fun SelectionBottomFooter(
    state: BrowserUiState,
    onChangeDestination: () -> Unit,
    onTransfer: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.background,
        tonalElevation = 2.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .navigationBarsPadding()
                .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
            verticalArrangement = Arrangement.spacedBy(Dimens.space2),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = if (state.tab == BrowserTab.PHONE) {
                    stringResource(CoreUiR.string.to_computer_dest, state.computerLabel, state.destinationLabel)
                } else {
                    stringResource(CoreUiR.string.to_phone_dest)
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
                    .padding(horizontal = Dimens.space4, vertical = 10.dp),
            )
            if (state.tab == BrowserTab.PHONE) {
                TextButton(onClick = onChangeDestination) {
                    Text(stringResource(CoreUiR.string.change_destination))
                }
            }
            Button(
                onClick = onTransfer,
                shape = CircleShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
            ) {
                Text(
                    if (state.tab == BrowserTab.PHONE) {
                        stringResource(CoreUiR.string.upload_selected, state.selectedRefs.size)
                    } else {
                        stringResource(CoreUiR.string.download_selected, state.selectedRefs.size)
                    }
                )
            }
        }
    }
}

@Composable
private fun SkeletonList() {
    Column(
        modifier = Modifier.padding(horizontal = Dimens.space4, vertical = Dimens.space3),
        verticalArrangement = Arrangement.spacedBy(Dimens.space3),
    ) {
        repeat(6) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BrowserOverlays(
    state: BrowserUiState,
    onAction: (BrowserAction) -> Unit,
    onReconnect: () -> Unit,
    onUploadFromPhone: () -> Unit,
) {
    when (val overlay = state.overlay) {
        BrowserOverlay.None -> Unit
        BrowserOverlay.AddMenu -> {
            ModalBottomSheet(onDismissRequest = { onAction(BrowserAction.DismissOverlay) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.space4, vertical = Dimens.space2),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space1),
                ) {
                    Text(
                        text = stringResource(CoreUiR.string.add_to_folder, state.currentDir?.label ?: "/"),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = Dimens.space2, vertical = Dimens.space2),
                    )
                    ListItem(
                        leadingContent = { PocketRowTile(Icons.Rounded.ArrowUpward) },
                        headlineContent = { Text(stringResource(CoreUiR.string.upload_from_phone)) },
                        supportingContent = { Text("Opens the Phone tab") },
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable {
                                onAction(BrowserAction.DismissOverlay)
                                onUploadFromPhone()
                            },
                    )
                    ListItem(
                        leadingContent = { PocketRowTile(Icons.Rounded.Add) },
                        headlineContent = { Text(stringResource(CoreUiR.string.new_folder)) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onAction(BrowserAction.OpenNewFolder) },
                    )
                    TextButton(
                        onClick = { onAction(BrowserAction.DismissOverlay) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.space2),
                    ) { Text(stringResource(CoreUiR.string.cancel)) }
                }
            }
        }
        BrowserOverlay.ViewOptions -> {
            ModalBottomSheet(onDismissRequest = { onAction(BrowserAction.DismissOverlay) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.space4, vertical = Dimens.space2),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space1),
                ) {
                    Text(
                        stringResource(CoreUiR.string.view_options),
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.padding(horizontal = Dimens.space2, vertical = Dimens.space2),
                    )
                    SortOptionRow(
                        label = stringResource(CoreUiR.string.sort_by_name),
                        selected = state.viewOptions.sortField == BrowserSortField.NAME,
                        onClick = { onAction(BrowserAction.ChangeSort(BrowserSortField.NAME)) },
                    )
                    SortOptionRow(
                        label = stringResource(CoreUiR.string.sort_by_size),
                        selected = state.viewOptions.sortField == BrowserSortField.SIZE,
                        onClick = { onAction(BrowserAction.ChangeSort(BrowserSortField.SIZE)) },
                    )
                    SortOptionRow(
                        label = stringResource(CoreUiR.string.sort_by_date),
                        selected = state.viewOptions.sortField == BrowserSortField.DATE,
                        onClick = { onAction(BrowserAction.ChangeSort(BrowserSortField.DATE)) },
                    )
                    ListItem(
                        leadingContent = { PocketRowTile(Icons.Rounded.Visibility) },
                        headlineContent = { Text(stringResource(CoreUiR.string.show_hidden_files)) },
                        supportingContent = { Text(if (state.viewOptions.showHidden) "On" else "Off") },
                        trailingContent = {
                            Switch(
                                checked = state.viewOptions.showHidden,
                                onCheckedChange = { onAction(BrowserAction.ToggleHidden(it)) },
                            )
                        },
                    )
                    ListItem(
                        leadingContent = { PocketRowTile(Icons.Rounded.Check) },
                        headlineContent = { Text(stringResource(CoreUiR.string.select_all)) },
                        modifier = Modifier
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onAction(BrowserAction.SelectAll) },
                    )
                    TextButton(
                        onClick = { onAction(BrowserAction.DismissOverlay) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = Dimens.space2),
                    ) { Text(stringResource(CoreUiR.string.close)) }
                }
            }
        }
        is BrowserOverlay.NewFolder -> {
            AlertDialog(
                onDismissRequest = { onAction(BrowserAction.DismissOverlay) },
                title = { Text(stringResource(CoreUiR.string.new_folder)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                        OutlinedTextField(
                            value = overlay.name,
                            onValueChange = { onAction(BrowserAction.NewFolderNameChanged(it)) },
                            label = { Text(stringResource(CoreUiR.string.folder_name_label)) },
                            isError = overlay.error != null,
                            supportingText = overlay.error?.let { err -> { Text(err) } },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                        )
                        Button(
                            onClick = { onAction(BrowserAction.SubmitNewFolder) },
                            enabled = overlay.name.isNotBlank() && !overlay.name.contains('/'),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) { Text(stringResource(CoreUiR.string.create)) }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { onAction(BrowserAction.DismissOverlay) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
        is BrowserOverlay.Rename -> {
            AlertDialog(
                onDismissRequest = { onAction(BrowserAction.DismissOverlay) },
                title = { Text(stringResource(CoreUiR.string.rename_dialog_title)) },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                        OutlinedTextField(
                            value = overlay.newName,
                            onValueChange = { onAction(BrowserAction.RenameChanged(it)) },
                            label = { Text(stringResource(CoreUiR.string.name_label)) },
                            isError = overlay.error != null,
                            supportingText = overlay.error?.let { err -> { Text(err) } },
                            singleLine = true,
                            shape = RoundedCornerShape(8.dp),
                        )
                        Button(
                            onClick = { onAction(BrowserAction.SubmitRename) },
                            enabled = overlay.newName.isNotBlank() && !overlay.newName.contains('/'),
                            shape = CircleShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) { Text(stringResource(CoreUiR.string.save)) }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { onAction(BrowserAction.DismissOverlay) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
        is BrowserOverlay.ConfirmDelete -> {
            AlertDialog(
                onDismissRequest = { onAction(BrowserAction.DismissOverlay) },
                title = {
                    Text(pluralStringResource(CoreUiR.plurals.delete_title, overlay.nodes.size, overlay.nodes.size))
                },
                text = {
                    Column(verticalArrangement = Arrangement.spacedBy(Dimens.space4)) {
                        Text(
                            overlay.nodes.joinToString(", ") { it.name } + "\n\n" +
                                stringResource(CoreUiR.string.delete_warning_permanent)
                        )
                        Button(
                            onClick = { onAction(BrowserAction.ConfirmDelete) },
                            shape = CircleShape,
                            colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) { Text(stringResource(CoreUiR.string.delete_permanently)) }
                    }
                },
                confirmButton = {},
                dismissButton = {
                    TextButton(onClick = { onAction(BrowserAction.DismissOverlay) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
        is BrowserOverlay.ConfirmUpload -> {
            ModalBottomSheet(onDismissRequest = { onAction(BrowserAction.DismissOverlay) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.space6, vertical = Dimens.space3),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                ) {
                    Text(
                        text = stringResource(CoreUiR.string.confirm_upload_title, overlay.sources.size),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(CoreUiR.string.from_this_phone),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    overlay.sources.take(3).forEach { src ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            PocketRowTile(
                                icon = iconForNode(src.name, src.kind),
                                size = 36.dp,
                                iconSize = 20.dp,
                            )
                            Spacer(modifier = Modifier.width(Dimens.space3))
                            Column {
                                Text(src.name, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = src.size?.let(::formatSize) ?: stringResource(CoreUiR.string.folder_label),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                    Text(
                        text = stringResource(CoreUiR.string.to_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PocketRowTile(
                            icon = Icons.Rounded.Folder,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.width(Dimens.space3))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(overlay.destination.id, style = MaterialTheme.typography.bodyLarge)
                            Text(
                                state.computerLabel,
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        TextButton(onClick = { onAction(BrowserAction.OpenDestinationPicker) }) {
                            Text(stringResource(CoreUiR.string.change_action))
                        }
                    }
                    Button(
                        onClick = { onAction(BrowserAction.ConfirmEnqueueUpload) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) { Text(stringResource(CoreUiR.string.upload)) }
                    TextButton(
                        onClick = { onAction(BrowserAction.DismissOverlay) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(CoreUiR.string.cancel)) }
                }
            }
        }
        is BrowserOverlay.ConfirmDownload -> {
            ModalBottomSheet(onDismissRequest = { onAction(BrowserAction.DismissOverlay) }) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = Dimens.space6, vertical = Dimens.space3),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space3),
                ) {
                    Text(
                        text = stringResource(CoreUiR.string.confirm_download_title, overlay.sources.size),
                        style = MaterialTheme.typography.titleLarge,
                    )
                    Text(
                        text = stringResource(CoreUiR.string.save_to_label),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        PocketRowTile(
                            icon = Icons.Rounded.Folder,
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                        Spacer(modifier = Modifier.width(Dimens.space3))
                        Column {
                            Text("Download/PocketSFTP", style = MaterialTheme.typography.bodyLarge)
                            Text(
                                stringResource(CoreUiR.string.default_label),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                    Text(
                        stringResource(CoreUiR.string.download_default_note),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(
                        onClick = { onAction(BrowserAction.ConfirmEnqueueDownload) },
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) { Text(stringResource(CoreUiR.string.download)) }
                    TextButton(
                        onClick = { onAction(BrowserAction.DismissOverlay) },
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text(stringResource(CoreUiR.string.cancel)) }
                }
            }
        }
        is BrowserOverlay.FolderPicker -> {
            Dialog(
                onDismissRequest = { onAction(BrowserAction.DismissOverlay) },
                properties = DialogProperties(
                    usePlatformDefaultWidth = false,
                    decorFitsSystemWindows = false,
                ),
            ) {
                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            navigationIcon = {
                                IconButton(onClick = { onAction(BrowserAction.DismissOverlay) }) {
                                    Icon(
                                        Icons.AutoMirrored.Rounded.ArrowBack,
                                        contentDescription = stringResource(CoreUiR.string.back),
                                    )
                                }
                            },
                            title = {
                                Column {
                                    Text(
                                        text = stringResource(CoreUiR.string.choose_folder_title),
                                        style = MaterialTheme.typography.titleLarge,
                                    )
                                    Text(
                                        text = stringResource(CoreUiR.string.on_computer, state.computerLabel),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            },
                        )
                    },
                    bottomBar = {
                        Surface(
                            color = MaterialTheme.colorScheme.background,
                            tonalElevation = 1.dp,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .navigationBarsPadding()
                                    .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                                verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                            ) {
                                OutlinedButton(
                                    onClick = { onAction(BrowserAction.PickerOpenNewFolder) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) {
                                    Text(stringResource(CoreUiR.string.new_folder))
                                }
                                Button(
                                    onClick = { onAction(BrowserAction.PickerChooseCurrent) },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) {
                                    Text(stringResource(CoreUiR.string.upload_here))
                                }
                            }
                        }
                    },
                ) { padding ->
                    CenteredContent(modifier = Modifier.padding(padding)) {
                        Column(modifier = Modifier.fillMaxSize()) {
                            // Full scrollable breadcrumb trail starting from /
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = Dimens.space4, vertical = Dimens.space2),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                overlay.stack.forEachIndexed { index, ref ->
                                    val label = if (ref.id == "/") "/" else ref.id.substringAfterLast('/')
                                    val isCurrent = index == overlay.stack.lastIndex
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isCurrent) FontWeight.SemiBold else FontWeight.Normal,
                                        color = if (isCurrent) MaterialTheme.colorScheme.primary
                                        else MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(8.dp))
                                            .clickable { onAction(BrowserAction.PickerJumpTo(index)) }
                                            .padding(horizontal = 6.dp, vertical = 4.dp),
                                    )
                                    if (!isCurrent) {
                                        Text(
                                            text = "\u203A",
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                            }

                            when {
                                overlay.isLoading -> {
                                    SkeletonList()
                                }
                                overlay.error != null -> {
                                    Text(
                                        text = overlay.error,
                                        color = MaterialTheme.colorScheme.error,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(Dimens.space4),
                                    )
                                }
                                overlay.folders.isEmpty() -> {
                                    Box(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(Dimens.space6),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = "No subfolders here",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                }
                                else -> {
                                    LazyColumn(
                                        modifier = Modifier
                                            .fillMaxSize()
                                            .padding(horizontal = Dimens.space2),
                                    ) {
                                        items(items = overlay.folders, key = { it.ref.id }) { folder ->
                                            ListItem(
                                                leadingContent = {
                                                    PocketRowTile(
                                                        icon = Icons.Rounded.Folder,
                                                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                                                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                                    )
                                                },
                                                headlineContent = {
                                                    Text(
                                                        text = folder.name,
                                                        style = MaterialTheme.typography.bodyLarge,
                                                    )
                                                },
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .clip(RoundedCornerShape(14.dp))
                                                    .clickable { onAction(BrowserAction.PickerOpenFolder(folder)) },
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (overlay.newFolderDialogOpen) {
                    AlertDialog(
                        onDismissRequest = { onAction(BrowserAction.PickerDismissNewFolder) },
                        title = { Text(stringResource(CoreUiR.string.new_folder)) },
                        text = {
                            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space2)) {
                                OutlinedTextField(
                                    value = overlay.newFolderName,
                                    onValueChange = { onAction(BrowserAction.PickerNewFolderNameChanged(it)) },
                                    label = { Text(stringResource(CoreUiR.string.folder_name_label)) },
                                    singleLine = true,
                                    isError = overlay.newFolderError != null,
                                    supportingText = overlay.newFolderError?.let { msg -> { Text(msg) } },
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Text(
                                    text = stringResource(CoreUiR.string.in_folder, overlay.currentDir.id),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        },
                        confirmButton = {
                            Button(
                                onClick = { onAction(BrowserAction.PickerSubmitNewFolder) },
                                shape = CircleShape,
                            ) { Text(stringResource(CoreUiR.string.create)) }
                        },
                        dismissButton = {
                            TextButton(onClick = { onAction(BrowserAction.PickerDismissNewFolder) }) {
                                Text(stringResource(CoreUiR.string.cancel))
                            }
                        },
                    )
                }
            }
        }
        is BrowserOverlay.ReconnectPrompt -> {
            AlertDialog(
                onDismissRequest = { onAction(BrowserAction.DismissOverlay) },
                title = {
                    Text(
                        if (overlay.reason == com.rud0lf.pocketsftp.core.api.ReconnectReason.HOST_KEY_CHANGED) {
                            "Computer identity changed"
                        } else {
                            "Connection ended"
                        }
                    )
                },
                text = { Text(overlay.message) },
                confirmButton = {
                    Button(
                        onClick = {
                            onAction(BrowserAction.DismissOverlay)
                            onReconnect()
                        },
                        shape = CircleShape,
                    ) {
                        Text("Reconnect")
                    }
                },
                dismissButton = {
                    TextButton(onClick = { onAction(BrowserAction.DismissOverlay) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                },
            )
        }
    }
}

@Composable
private fun SortOptionRow(label: String, selected: Boolean, onClick: () -> Unit) {
    ListItem(
        leadingContent = {
            PocketRowTile(
                icon = if (selected) Icons.Rounded.Check else Icons.Rounded.SwapVert,
                containerColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceContainer,
                contentColor = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        },
        headlineContent = { Text(label) },
        colors = ListItemDefaults.colors(
            containerColor = if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick),
    )
}

private fun formatSize(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}

private val dateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("d MMM").withZone(ZoneId.systemDefault())

private fun formatDate(instant: Instant): String = dateFormatter.format(instant)
