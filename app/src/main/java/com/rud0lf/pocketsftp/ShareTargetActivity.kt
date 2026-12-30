package com.rud0lf.pocketsftp

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Computer
import androidx.compose.material.icons.rounded.Folder
import androidx.compose.material.icons.rounded.Image
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ListItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rud0lf.pocketsftp.core.api.BrowserGateway
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.ProfileRepository
import com.rud0lf.pocketsftp.core.ui.R as CoreUiR
import com.rud0lf.pocketsftp.core.ui.components.CenteredContent
import com.rud0lf.pocketsftp.core.ui.components.PocketRowTile
import com.rud0lf.pocketsftp.core.ui.theme.Dimens
import com.rud0lf.pocketsftp.core.ui.theme.PocketTheme
import com.rud0lf.pocketsftp.storage.media.SafUriFileSystem
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

/** S17 Share from other apps — matches PDF page 7. */
@AndroidEntryPoint
class ShareTargetActivity : ComponentActivity() {
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var browserGateway: BrowserGateway

    @OptIn(ExperimentalMaterial3Api::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false
        val sharedUris = extractSharedUris(intent)

        setContent {
            PocketTheme {
                val scope = rememberCoroutineScope()
                var computerLabel by remember { mutableStateOf<String?>(null) }
                var computerHost by remember { mutableStateOf<String?>(null) }
                var destination by remember { mutableStateOf<NodeRef?>(null) }
                var errorText by remember { mutableStateOf<String?>(null) }

                LaunchedEffect(Unit) {
                    val primary = profileRepository.getPrimary()
                    computerLabel = primary?.label
                    computerHost = primary?.host
                    destination = browserGateway.loadUploadDestination().getOrNull()
                }

                Scaffold(
                    containerColor = MaterialTheme.colorScheme.background,
                    topBar = {
                        TopAppBar(
                            title = { Text(stringResource(CoreUiR.string.share_title)) },
                            navigationIcon = {
                                IconButton(onClick = { finish() }) {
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
                        ) {
                            if (computerLabel == null) {
                                Button(
                                    onClick = {
                                        startActivity(Intent(this@ShareTargetActivity, MainActivity::class.java))
                                        finish()
                                    },
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) { Text(stringResource(CoreUiR.string.add_computer)) }
                            } else {
                                Button(
                                    onClick = {
                                        val dest = destination ?: return@Button
                                        val refs = sharedUris.map { NodeRef(SafUriFileSystem.FS_ID, it.toString()) }
                                        scope.launch {
                                            browserGateway.enqueueUpload(refs, dest)
                                                .onSuccess { finish() }
                                                .onFailure { err -> errorText = err.message }
                                        }
                                    },
                                    enabled = sharedUris.isNotEmpty() && destination != null,
                                    shape = CircleShape,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(52.dp),
                                ) { Text(stringResource(CoreUiR.string.upload)) }
                            }
                        }
                    },
                ) { padding ->
                    CenteredContent(modifier = Modifier.padding(padding)) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            verticalArrangement = Arrangement.spacedBy(Dimens.space1),
                        ) {
                            ListItem(
                                leadingContent = { PocketRowTile(Icons.Rounded.Image) },
                                headlineContent = {
                                    Text(stringResource(CoreUiR.string.share_count_label, sharedUris.size))
                                },
                                supportingContent = { Text("Shared from another app") },
                            )
                            if (computerLabel == null) {
                                Text(
                                    text = stringResource(CoreUiR.string.share_no_computer),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(Dimens.space4),
                                )
                            } else {
                                Text(
                                    text = "Computer",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = Dimens.space4, top = Dimens.space3),
                                )
                                ListItem(
                                    leadingContent = { PocketRowTile(Icons.Rounded.Computer) },
                                    headlineContent = { Text(computerLabel.orEmpty()) },
                                    supportingContent = computerHost?.let { { Text(it) } },
                                )
                                Text(
                                    text = "Folder",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(start = Dimens.space4, top = Dimens.space2),
                                )
                                ListItem(
                                    leadingContent = {
                                        PocketRowTile(
                                            icon = Icons.Rounded.Folder,
                                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                        )
                                    },
                                    headlineContent = { Text(destination?.id ?: "/") },
                                    supportingContent = { Text("Last used") },
                                )
                                errorText?.let {
                                    Text(
                                        it,
                                        color = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.padding(Dimens.space4),
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    private fun extractSharedUris(intent: Intent?): List<Uri> {
        if (intent == null) return emptyList()
        return when (intent.action) {
            Intent.ACTION_SEND -> {
                val uri = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(Intent.EXTRA_STREAM)
                }
                listOfNotNull(uri)
            }
            Intent.ACTION_SEND_MULTIPLE -> {
                val list = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM, Uri::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM)
                }
                list.orEmpty()
            }
            else -> emptyList()
        }
    }
}
