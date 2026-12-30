package com.rud0lf.pocketsftp.platform

/**
 * Opt-in crash reporting seam (F019). Off by default; scrubs hosts, usernames, paths, and file names.
 * v1.0 ships with a local/no-op implementation and no third-party tracking SDK.
 */
interface CrashReporter {
    val isEnabled: Boolean
    fun setEnabled(enabled: Boolean)
    fun recordNonFatal(throwable: Throwable, context: String = "")
}

class NoOpCrashReporter : CrashReporter {
    @Volatile
    override var isEnabled: Boolean = false
        private set

    override fun setEnabled(enabled: Boolean) {
        isEnabled = enabled
    }

    override fun recordNonFatal(throwable: Throwable, context: String) {
        // Deliberately no-op in v1.0; replaceable behind CrashReporter without touching features.
    }
}
