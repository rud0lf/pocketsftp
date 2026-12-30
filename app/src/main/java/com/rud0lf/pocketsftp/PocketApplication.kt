package com.rud0lf.pocketsftp

import android.app.Application
import com.rud0lf.pocketsftp.core.api.Target
import com.rud0lf.pocketsftp.core.api.TransferQueue
import com.rud0lf.pocketsftp.protocol.sftp.SftpSecurity
import com.rud0lf.pocketsftp.transfer.android.TransferServiceBridge
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class PocketApplication : Application() {
    @Inject lateinit var transferQueue: TransferQueue
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        SftpSecurity.ensureInitialized()
        TransferServiceBridge.onPauseAll = {
            appScope.launch { transferQueue.pause(Target.All) }
        }
        TransferServiceBridge.onCancelAll = {
            appScope.launch { transferQueue.cancel(Target.All) }
        }
    }
}
