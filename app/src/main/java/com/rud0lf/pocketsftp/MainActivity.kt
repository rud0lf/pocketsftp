package com.rud0lf.pocketsftp

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.lifecycleScope
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.rememberNavController
import com.rud0lf.pocketsftp.core.api.BrowserGateway
import com.rud0lf.pocketsftp.core.api.Capability
import com.rud0lf.pocketsftp.core.api.ConnectGateway
import com.rud0lf.pocketsftp.core.api.NodeRef
import com.rud0lf.pocketsftp.core.api.PermissionAction
import com.rud0lf.pocketsftp.core.api.PermissionGateway
import com.rud0lf.pocketsftp.core.api.PermissionStatus
import com.rud0lf.pocketsftp.core.api.ProfileRepository
import com.rud0lf.pocketsftp.core.ui.theme.PocketTheme
import com.rud0lf.pocketsftp.feature.browser.BrowserRoutes
import com.rud0lf.pocketsftp.feature.browser.browserGraph
import com.rud0lf.pocketsftp.feature.connect.ConnectRoutes
import com.rud0lf.pocketsftp.feature.connect.connectGraph
import com.rud0lf.pocketsftp.feature.settings.SettingsRoutes
import com.rud0lf.pocketsftp.feature.settings.settingsGraph
import com.rud0lf.pocketsftp.feature.transfers.TransfersRoutes
import com.rud0lf.pocketsftp.feature.transfers.transfersGraph
import com.rud0lf.pocketsftp.storage.media.SafUriFileSystem
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.launch
import javax.inject.Inject

@AndroidEntryPoint
class MainActivity : ComponentActivity() {
    @Inject lateinit var profileRepository: ProfileRepository
    @Inject lateinit var connectGateway: ConnectGateway
    @Inject lateinit var browserGateway: BrowserGateway
    @Inject lateinit var permissionGateway: PermissionGateway

    private var pendingPermissionCallback: ((Boolean) -> Unit)? = null

    private val localNetworkPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
            pendingPermissionCallback?.invoke(granted)
            pendingPermissionCallback = null
        }

    private val notificationPermissionLauncher =
        registerForActivityResult(ActivityResultContracts.RequestPermission()) {
            // Non-blocking per F010-R4 / F014.
        }

    private val pickFilesLauncher =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            if (uris.isEmpty()) return@registerForActivityResult
            lifecycleScope.launch {
                val dest = browserGateway.loadUploadDestination().getOrNull() ?: return@launch
                val refs = uris.map { NodeRef(SafUriFileSystem.FS_ID, it.toString()) }
                browserGateway.enqueueUpload(refs, dest)
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.isNavigationBarContrastEnforced = false

        setContent {
            PocketTheme {
                var hasSavedComputer by remember { mutableStateOf<Boolean?>(null) }
                LaunchedEffect(Unit) {
                    hasSavedComputer = profileRepository.getPrimary() != null
                }
                val resolved = hasSavedComputer ?: return@PocketTheme
                PocketSftpApp(
                    hasSavedComputer = resolved,
                    onRequestLocalNetworkPermission = { onResult ->
                        val action = connectGateway.localNetworkPermissionAction()
                        if (action is PermissionAction.RequestRuntime) {
                            pendingPermissionCallback = onResult
                            localNetworkPermissionLauncher.launch(action.permission)
                        } else {
                            onResult(true)
                        }
                    },
                    onOpenAppSettings = {
                        startActivity(
                            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                                data = Uri.fromParts("package", packageName, null)
                            }
                        )
                    },
                    onRequestAllFilesAccess = {
                        val action = browserGateway.requestAllFilesAccess()
                        if (action is PermissionAction.OpenSettings) {
                            startActivity(
                                Intent(action.action).apply {
                                    data = Uri.fromParts("package", packageName, null)
                                }
                            )
                        }
                    },
                    onRequestNotificationPermission = {
                        if (permissionGateway.status(Capability.NOTIFICATIONS) == PermissionStatus.DENIED) {
                            val action = permissionGateway.request(Capability.NOTIFICATIONS)
                            if (action is PermissionAction.RequestRuntime) {
                                notificationPermissionLauncher.launch(action.permission)
                            }
                        }
                    },
                    onPickFilesWithSystem = {
                        pickFilesLauncher.launch(arrayOf("*/*"))
                    },
                )
            }
        }
    }
}

/**
 * Clean, zero-flicker NavHost:
 * - Phone/Computer tabs live inside a single HorizontalPager destination (no NavHost swap flicker).
 * - Opaque background + crisp 220 ms FastOutSlowInEasing shared-axis transitions for real screens.
 */
@Composable
fun PocketSftpApp(
    hasSavedComputer: Boolean = false,
    onRequestLocalNetworkPermission: (onResult: (Boolean) -> Unit) -> Unit = { it(true) },
    onOpenAppSettings: () -> Unit = {},
    onRequestAllFilesAccess: () -> Unit = {},
    onRequestNotificationPermission: () -> Unit = {},
    onPickFilesWithSystem: () -> Unit = {},
) {
    val startDestination = if (hasSavedComputer) BrowserRoutes.MAIN else ConnectRoutes.WELCOME
    val navController = rememberNavController()

    NavHost(
        navController = navController,
        startDestination = startDestination,
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        enterTransition = {
            fadeIn(tween(220, easing = FastOutSlowInEasing)) +
                slideInHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 }
        },
        exitTransition = {
            fadeOut(tween(180, easing = FastOutSlowInEasing))
        },
        popEnterTransition = {
            fadeIn(tween(200, easing = FastOutSlowInEasing))
        },
        popExitTransition = {
            fadeOut(tween(180, easing = FastOutSlowInEasing)) +
                slideOutHorizontally(tween(220, easing = FastOutSlowInEasing)) { it / 8 }
        },
    ) {
        connectGraph(
            onAddComputer = { navController.navigate(ConnectRoutes.EDIT_COMPUTER) },
            onOpenHelp = { navController.navigate(SettingsRoutes.HELP) },
            onBack = { navController.popBackStack() },
            onOpenAppSettings = onOpenAppSettings,
            onRequestLocalNetworkPermission = onRequestLocalNetworkPermission,
            onEnterBrowser = {
                navController.navigate(BrowserRoutes.MAIN) {
                    popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                    launchSingleTop = true
                }
            },
            onRemovedComputer = {
                navController.navigate(ConnectRoutes.WELCOME) {
                    popUpTo(navController.graph.findStartDestination().id) { inclusive = true }
                    launchSingleTop = true
                }
            },
        )
        browserGraph(
            onAddComputer = { navController.navigate(ConnectRoutes.EDIT_COMPUTER) },
            onOpenTransfers = { navController.navigate(TransfersRoutes.QUEUE) },
            onOpenSettings = { navController.navigate(SettingsRoutes.SETTINGS) },
            onRequestAllFilesAccess = onRequestAllFilesAccess,
            onRequestNotificationPermission = onRequestNotificationPermission,
            onPickFilesWithSystem = onPickFilesWithSystem,
        )
        transfersGraph(
            onBack = { navController.popBackStack() },
            onGoToFiles = {
                if (!navController.popBackStack(BrowserRoutes.MAIN, inclusive = false)) {
                    navController.navigate(BrowserRoutes.MAIN) { launchSingleTop = true }
                }
            },
            onOpenSummary = { navController.navigate("transfers/summary/latest") },
        )
        settingsGraph(
            onAddComputer = {
                if (!navController.popBackStack(ConnectRoutes.EDIT_COMPUTER, inclusive = false)) {
                    navController.navigate(ConnectRoutes.EDIT_COMPUTER)
                }
            },
            onOpenHelp = { navController.navigate(SettingsRoutes.HELP) },
            onBack = { navController.popBackStack() },
            onOpenNotificationSettings = onOpenAppSettings,
        )
    }
}
