package com.rud0lf.pocketsftp.core.api

import kotlinx.coroutines.flow.Flow

public enum class Capability {
    LOCAL_NETWORK,
    NOTIFICATIONS,
    ALL_FILES_ACCESS,
}

public enum class PermissionStatus {
    GRANTED,
    DENIED,
    NOT_REQUIRED,
}

public sealed interface PermissionAction {
    public data object None : PermissionAction
    public data class RequestRuntime(public val permission: String) : PermissionAction
    public data class OpenSettings(public val action: String) : PermissionAction
}

public interface PermissionGateway {
    public fun status(capability: Capability): PermissionStatus
    public fun request(capability: Capability): PermissionAction
}

public interface PhoneAccess {
    public val fileSystem: FileSystem
    public val roots: Flow<List<FileNode>>
    public val requirement: Capability?
}

public data class FeatureFlags(
    public val allFilesFlavor: Boolean,
    public val enableDiscovery: Boolean = false,
    public val enableMultipleComputers: Boolean = false,
    public val enableBackup: Boolean = false,
    public val enableAppLock: Boolean = false,
)

public object PathNameValidator {
    public fun isValidName(name: String): Boolean {
        if (name.isBlank()) return false
        if (name == "." || name == "..") return false
        if (name.contains('/') || name.contains('\u0000')) return false
        return true
    }

    /**
     * Adjusts filenames containing characters disallowed on Android FAT/exFAT/SAF storage (F011-R4)
     * and guarantees no path traversal (`/` or `..`).
     */
    public fun sanitizeForPhone(rawName: String): String {
        val leaf = rawName.substringAfterLast('/').substringAfterLast('\\')
        if (leaf.isBlank() || leaf == "." || leaf == "..") return "file"
        return leaf.replace(Regex("[:*?\"<>|\\\\\\u0000]"), "_").trim()
            .ifBlank { "file" }
    }
}
