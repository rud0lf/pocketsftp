package com.rud0lf.pocketsftp.core.api

public data class AppSettingsState(
    public val downloadLocation: String = "Download/PocketSFTP",
    public val showHiddenFiles: Boolean = false,
    public val defaultConflictChoice: ConflictChoice? = null, // null = ask every time (F016-R1)
    public val keyLoginActive: Boolean = false,
    public val computerLabel: String? = null,
    public val crashReportingEnabled: Boolean = false, // off by default (F019-R4)
)

public interface SettingsGateway {
    public suspend fun load(): AppSettingsState
    public suspend fun setShowHiddenFiles(show: Boolean)
    public suspend fun setDefaultConflictChoice(choice: ConflictChoice?)
    public suspend fun setCrashReportingEnabled(enabled: Boolean)
}
