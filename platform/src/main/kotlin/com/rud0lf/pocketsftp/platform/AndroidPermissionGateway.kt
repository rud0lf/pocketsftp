package com.rud0lf.pocketsftp.platform

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Environment
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.rud0lf.pocketsftp.core.api.Capability
import com.rud0lf.pocketsftp.core.api.PermissionAction
import com.rud0lf.pocketsftp.core.api.PermissionGateway
import com.rud0lf.pocketsftp.core.api.PermissionStatus

/**
 * Resolves runtime and special permission state for Android 12 (API 31) through Android 17 (API 37).
 */
class AndroidPermissionGateway(
    private val context: Context,
) : PermissionGateway {

    override fun status(capability: Capability): PermissionStatus = when (capability) {
        Capability.LOCAL_NETWORK -> {
            if (Build.VERSION.SDK_INT >= API_37) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    PERMISSION_ACCESS_LOCAL_NETWORK,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
            } else {
                PermissionStatus.NOT_REQUIRED
            }
        }

        Capability.NOTIFICATIONS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                val granted = ContextCompat.checkSelfPermission(
                    context,
                    Manifest.permission.POST_NOTIFICATIONS,
                ) == PackageManager.PERMISSION_GRANTED
                if (granted) PermissionStatus.GRANTED else PermissionStatus.DENIED
            } else {
                PermissionStatus.NOT_REQUIRED
            }
        }

        Capability.ALL_FILES_ACCESS -> {
            if (Environment.isExternalStorageManager()) {
                PermissionStatus.GRANTED
            } else {
                PermissionStatus.DENIED
            }
        }
    }

    override fun request(capability: Capability): PermissionAction = when (capability) {
        Capability.LOCAL_NETWORK -> {
            if (Build.VERSION.SDK_INT >= API_37) {
                PermissionAction.RequestRuntime(PERMISSION_ACCESS_LOCAL_NETWORK)
            } else {
                PermissionAction.None
            }
        }

        Capability.NOTIFICATIONS -> {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                PermissionAction.RequestRuntime(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                PermissionAction.None
            }
        }

        Capability.ALL_FILES_ACCESS -> {
            PermissionAction.OpenSettings(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION)
        }
    }

    companion object {
        private const val API_37 = 37
        const val PERMISSION_ACCESS_LOCAL_NETWORK = "android.permission.ACCESS_LOCAL_NETWORK"
    }
}
