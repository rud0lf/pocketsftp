package com.rud0lf.pocketsftp.feature.transfers

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import com.rud0lf.pocketsftp.core.api.ConflictChoice
import com.rud0lf.pocketsftp.core.api.NodeKind
import com.rud0lf.pocketsftp.core.api.TransferItem
import com.rud0lf.pocketsftp.core.api.TransferProgressEvent
import com.rud0lf.pocketsftp.core.api.TransferState
import com.rud0lf.pocketsftp.core.ui.R as CoreUiR
import com.rud0lf.pocketsftp.core.ui.components.CenteredContent
import com.rud0lf.pocketsftp.core.ui.components.EmptyActionState
import com.rud0lf.pocketsftp.core.ui.components.PocketHeroTile
import com.rud0lf.pocketsftp.core.ui.components.PocketRowTile
import com.rud0lf.pocketsftp.core.ui.components.iconForNode
import com.rud0lf.pocketsftp.core.ui.theme.Dimens
import java.util.Locale

object TransfersRoutes {
    const val QUEUE = "transfers"
    const val SUMMARY = "transfers/summary/{batchId}"
}

fun NavGraphBuilder.transfersGraph(
    onBack: () -> Unit,
    onGoToFiles: () -> Unit,
    onOpenSummary: () -> Unit,
) {
    composable(TransfersRoutes.QUEUE) {
        val vm: TransfersViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        TransfersScreen(
            state = state,
            onAction = vm::onAction,
            onBack = onBack,
            onGoToFiles = onGoToFiles,
            onOpenSummary = onOpenSummary,
        )
    }
    composable(TransfersRoutes.SUMMARY) {
        val vm: TransfersViewModel = hiltViewModel()
        val state by vm.state.collectAsStateWithLifecycle()
        TransferSummaryScreen(
            state = state,
            onRetryFailed = { vm.onAction(TransfersAction.RetryFailed) },
            onClearFinished = { vm.onAction(TransfersAction.ClearFinished) },
            onDone = onGoToFiles,
        )
    }
}

/** S14 Transfers — matches PDF pages 7 & 8. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransfersScreen(
    state: TransfersUiState,
    onAction: (TransfersAction) -> Unit,
    onBack: () -> Unit,
    onGoToFiles: () -> Unit,
    onOpenSummary: () -> Unit,
) {
    val activeSpeed = state.progress.values.sumOf { it.bytesPerSecond }
    val subtitle = if (state.items.isNotEmpty()) {
        buildString {
            append(stringResource(CoreUiR.string.transfer_progress_counts, state.doneCount, state.items.size))
            if (activeSpeed > 0L) append(" \u00B7 ${formatBytes(activeSpeed)}/s")
        }
    } else null

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = stringResource(CoreUiR.string.back))
                    }
                },
                title = {
                    Column {
                        Text(stringResource(CoreUiR.string.transfers))
                        if (subtitle != null) {
                            Text(
                                text = subtitle,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                },
                actions = {
                    if (state.hasActiveOrQueued) {
                        IconButton(onClick = { onAction(TransfersAction.PauseAll) }) {
                            Icon(Icons.Rounded.Pause, contentDescription = stringResource(CoreUiR.string.pause_all))
                        }
                    } else if (state.hasPaused) {
                        IconButton(onClick = { onAction(TransfersAction.ResumeAll) }) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = stringResource(CoreUiR.string.resume_all))
                        }
                    }
                    if (state.hasClearable) {
                        IconButton(onClick = { onAction(TransfersAction.ClearFinished) }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(CoreUiR.string.clear_list))
                        }
                    }
                },
            )
        },
        bottomBar = {
            if (state.items.isNotEmpty()) {
                Column(
                    modifier = Modifier
                        .navigationBarsPadding()
                        .padding(horizontal = Dimens.space4, vertical = Dimens.space3),
                ) {
                    FilledTonalButton(
                        onClick = onOpenSummary,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) { Text(stringResource(CoreUiR.string.see_summary)) }
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            if (state.items.isEmpty()) {
                EmptyActionState(
                    icon = Icons.Rounded.SwapVert,
                    title = stringResource(CoreUiR.string.no_transfers),
                    body = stringResource(CoreUiR.string.no_transfers_body),
                    actionLabel = stringResource(CoreUiR.string.go_to_files),
                    onAction = onGoToFiles,
                )
            } else {
                val active = state.items.filter {
                    it.state == TransferState.ACTIVE ||
                        it.state == TransferState.QUEUED ||
                        it.state == TransferState.WAITING_NETWORK ||
                        it.state == TransferState.PAUSED
                }
                val conflicts = state.items.filter { it.state == TransferState.CONFLICT }
                val finished = state.items.filter {
                    it.state == TransferState.DONE ||
                        it.state == TransferState.SKIPPED ||
                        it.state == TransferState.FAILED ||
                        it.state == TransferState.CANCELLED
                }

                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = Dimens.space4),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                ) {
                    if (conflicts.isNotEmpty()) {
                        item { SectionHeader(stringResource(CoreUiR.string.section_needs_choice)) }
                        items(conflicts, key = { it.id.value }) { item ->
                            TransferRow(item, state.progress[item.id], onAction)
                        }
                    }
                    if (active.isNotEmpty()) {
                        item { SectionHeader(stringResource(CoreUiR.string.section_in_progress)) }
                        items(active, key = { it.id.value }) { item ->
                            TransferRow(item, state.progress[item.id], onAction)
                        }
                    }
                    if (finished.isNotEmpty()) {
                        item { SectionHeader(stringResource(CoreUiR.string.section_done)) }
                        items(finished, key = { it.id.value }) { item ->
                            TransferRow(item, state.progress[item.id], onAction)
                        }
                    }
                    item { Spacer(modifier = Modifier.height(Dimens.space6)) }
                }
            }
        }
    }

    state.activeConflict?.let { conflict ->
        ConflictDialog(
            item = conflict,
            applyToAll = state.applyToAll,
            onToggleApplyAll = { onAction(TransfersAction.ToggleApplyToAll(it)) },
            onChoose = { onAction(TransfersAction.ResolveConflict(it)) },
            onDismiss = { onAction(TransfersAction.DismissConflict) },
        )
    }
}

@Composable
private fun SectionHeader(title: String) {
    Text(
        text = title,
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(top = Dimens.space3, bottom = Dimens.space1),
    )
}

@Composable
private fun TransferRow(
    item: TransferItem,
    progress: TransferProgressEvent?,
    onAction: (TransfersAction) -> Unit,
) {
    val bytesDone = progress?.bytesDone ?: item.bytesDone
    val total = progress?.totalBytes ?: item.size
    val fraction = if (total != null && total > 0L) (bytesDone.toFloat() / total.toFloat()).coerceIn(0f, 1f) else null
    val stateText = when (item.state) {
        TransferState.QUEUED -> stringResource(CoreUiR.string.state_queued)
        TransferState.ACTIVE -> buildString {
            if (total != null) append("${formatBytes(bytesDone)} of ${formatBytes(total)}")
            else append(formatBytes(bytesDone))
            val bps = progress?.bytesPerSecond ?: 0L
            if (bps > 0L && total != null && total > bytesDone) {
                val eta = ((total - bytesDone) / bps).coerceAtLeast(1L)
                append(" \u00B7 ${eta}s left")
            }
        }
        TransferState.PAUSED -> stringResource(CoreUiR.string.state_paused)
        TransferState.WAITING_NETWORK -> stringResource(CoreUiR.string.state_waiting_network)
        TransferState.CONFLICT -> stringResource(CoreUiR.string.state_conflict)
        TransferState.DONE -> "Saved to ${item.destinationDir.id}"
        TransferState.SKIPPED -> stringResource(CoreUiR.string.state_skipped)
        TransferState.FAILED -> stringResource(CoreUiR.string.state_failed)
        TransferState.CANCELLED -> stringResource(CoreUiR.string.state_cancelled)
    }

    val icon = when (item.state) {
        TransferState.DONE -> Icons.Rounded.Check
        TransferState.FAILED, TransferState.CONFLICT -> Icons.Rounded.Warning
        else -> iconForNode(item.destinationName, NodeKind.FILE)
    }
    val tileBg = when (item.state) {
        TransferState.FAILED -> MaterialTheme.colorScheme.errorContainer
        TransferState.DONE -> MaterialTheme.colorScheme.surfaceContainer
        TransferState.CONFLICT -> MaterialTheme.colorScheme.primaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainer
    }
    val tileTint = when (item.state) {
        TransferState.FAILED -> MaterialTheme.colorScheme.error
        TransferState.CONFLICT -> MaterialTheme.colorScheme.onPrimaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(Dimens.space2),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            PocketRowTile(icon = icon, containerColor = tileBg, contentColor = tileTint)
            Spacer(modifier = Modifier.width(Dimens.space3))
            Column(modifier = Modifier.weight(1f)) {
                Text(text = item.destinationName, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
                Text(
                    text = stateText,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (item.state == TransferState.FAILED) MaterialTheme.colorScheme.error
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
            when (item.state) {
                TransferState.ACTIVE, TransferState.QUEUED, TransferState.WAITING_NETWORK, TransferState.PAUSED -> {
                    TextButton(onClick = { onAction(TransfersAction.CancelItem(item.id)) }) {
                        Text(stringResource(CoreUiR.string.cancel))
                    }
                }
                TransferState.CONFLICT -> {
                    TextButton(onClick = { onAction(TransfersAction.OpenConflict(item)) }) {
                        Text(stringResource(CoreUiR.string.resolve))
                    }
                }
                TransferState.FAILED, TransferState.CANCELLED -> {
                    TextButton(onClick = { onAction(TransfersAction.RetryItem(item.id)) }) {
                        Text(stringResource(CoreUiR.string.retry))
                    }
                }
                else -> Unit
            }
        }
        if (item.state == TransferState.ACTIVE && fraction != null) {
            LinearProgressIndicator(
                progress = { fraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape),
            )
        }
    }
}

/** S15 Name conflict — matches PDF page 7. */
@Composable
private fun ConflictDialog(
    item: TransferItem,
    applyToAll: Boolean,
    onToggleApplyAll: (Boolean) -> Unit,
    onChoose: (ConflictChoice) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(CoreUiR.string.exists_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(Dimens.space3)) {
                Text(
                    text = stringResource(CoreUiR.string.conflict_body, item.destinationName, item.destinationDir.id),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f))
                        .clickable { onToggleApplyAll(!applyToAll) }
                        .padding(horizontal = Dimens.space2, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = applyToAll, onCheckedChange = onToggleApplyAll)
                    Text(stringResource(CoreUiR.string.apply_all), style = MaterialTheme.typography.bodyMedium)
                }
                Button(
                    onClick = { onChoose(ConflictChoice.KEEP_BOTH) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text(stringResource(CoreUiR.string.keep_both)) }
                OutlinedButton(
                    onClick = { onChoose(ConflictChoice.REPLACE) },
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp),
                ) { Text(stringResource(CoreUiR.string.replace)) }
                TextButton(
                    onClick = { onChoose(ConflictChoice.SKIP) },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(CoreUiR.string.skip)) }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(CoreUiR.string.cancel)) }
        },
    )
}

/** S16 Completion summary — matches PDF page 8. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun TransferSummaryScreen(
    state: TransfersUiState,
    onRetryFailed: () -> Unit,
    onClearFinished: () -> Unit,
    onDone: () -> Unit,
) {
    val done = state.items.count { it.state == TransferState.DONE }
    val skipped = state.items.filter { it.state == TransferState.SKIPPED }
    val failed = state.items.filter { it.state == TransferState.FAILED }

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                title = { Text(stringResource(CoreUiR.string.summary_title)) },
                navigationIcon = {
                    IconButton(onClick = onDone) {
                        Icon(Icons.Rounded.Close, contentDescription = stringResource(CoreUiR.string.close))
                    }
                },
                actions = {
                    if (state.hasClearable) {
                        IconButton(onClick = onClearFinished) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(CoreUiR.string.clear_list))
                        }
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
                if (failed.isNotEmpty()) {
                    Button(
                        onClick = onRetryFailed,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) { Text(stringResource(CoreUiR.string.retry_failed)) }
                    TextButton(onClick = onDone) { Text(stringResource(CoreUiR.string.done_button)) }
                } else {
                    Button(
                        onClick = onDone,
                        shape = CircleShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp),
                    ) { Text(stringResource(CoreUiR.string.done_button)) }
                }
            }
        },
    ) { padding ->
        CenteredContent(modifier = Modifier.padding(padding)) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = Dimens.space4),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(Dimens.space3),
            ) {
                Spacer(modifier = Modifier.height(Dimens.space4))
                PocketHeroTile(
                    icon = if (failed.isNotEmpty() || skipped.isNotEmpty()) Icons.Rounded.Warning else Icons.Rounded.Check,
                    containerColor = if (failed.isNotEmpty()) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.primaryContainer,
                    contentColor = if (failed.isNotEmpty()) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onPrimaryContainer,
                )
                Text(
                    text = stringResource(CoreUiR.string.summary_counts, done, skipped.size, failed.size),
                    style = MaterialTheme.typography.headlineSmall,
                )
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    verticalArrangement = Arrangement.spacedBy(Dimens.space2),
                ) {
                    items(items = failed + skipped, key = { it.id.value }) { item ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            PocketRowTile(
                                icon = if (item.state == TransferState.FAILED) Icons.Rounded.Warning else iconForNode(item.destinationName, NodeKind.FILE),
                                containerColor = if (item.state == TransferState.FAILED) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceContainer,
                                contentColor = if (item.state == TransferState.FAILED) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Spacer(modifier = Modifier.width(Dimens.space3))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(text = item.destinationName, style = MaterialTheme.typography.bodyLarge)
                                Text(
                                    text = when (item.state) {
                                        TransferState.SKIPPED -> stringResource(CoreUiR.string.state_skipped)
                                        else -> item.error?.let { it::class.java.simpleName } ?: stringResource(CoreUiR.string.state_failed)
                                    },
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = if (item.state == TransferState.FAILED) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.US, "%.1f GB", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.US, "%.1f MB", bytes / 1_048_576.0)
    bytes >= 1024L -> String.format(Locale.US, "%.0f KB", bytes / 1024.0)
    else -> "$bytes B"
}
