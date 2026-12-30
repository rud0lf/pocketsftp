package com.rud0lf.pocketsftp.transfer.android

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.app.job.JobInfo
import android.app.job.JobParameters
import android.app.job.JobScheduler
import android.app.job.JobService
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.rud0lf.pocketsftp.core.api.ExecutionHost
import com.rud0lf.pocketsftp.core.api.StartResult

/**
 * Shared notification builder for ongoing and finished transfer notifications (F014, S19).
 * Uses standard Android templates (no custom RemoteViews).
 */
object TransferNotifications {
    const val CHANNEL_ID = "pocketsftp_transfers"
    const val ONGOING_ID = 1001
    const val RESULT_ID = 1002
    const val ACTION_PAUSE = "com.rud0lf.pocketsftp.ACTION_PAUSE_TRANSFERS"
    const val ACTION_CANCEL = "com.rud0lf.pocketsftp.ACTION_CANCEL_TRANSFERS"

    fun ensureChannel(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Transfers",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Transfer progress and completion results"
        }
        nm.createNotificationChannel(channel)
    }

    fun buildOngoing(
        context: Context,
        title: String,
        text: String,
        progressPercent: Int?,
    ): Notification {
        ensureChannel(context)
        val pauseIntent = PendingIntent.getService(
            context,
            1,
            Intent(context, TransferForegroundService::class.java).setAction(ACTION_PAUSE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val cancelIntent = PendingIntent.getService(
            context,
            2,
            Intent(context, TransferForegroundService::class.java).setAction(ACTION_CANCEL),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .apply {
                if (progressPercent != null) {
                    setProgress(100, progressPercent.coerceIn(0, 100), false)
                } else {
                    setProgress(0, 0, true)
                }
            }
            .addAction(0, "Pause", pauseIntent)
            .addAction(0, "Cancel", cancelIntent)
            .build()
    }

    fun showResult(context: Context, title: String, text: String) {
        ensureChannel(context)
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val notif = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(title)
            .setContentText(text)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify(RESULT_ID, notif) }
    }
}

/**
 * Callback hook registered by `:app` so background services can ask the engine to pause/cancel
 * without creating a dependency from `:transfer:android` to `:app`.
 */
object TransferServiceBridge {
    @Volatile
    var onPauseAll: (() -> Unit)? = null

    @Volatile
    var onCancelAll: (() -> Unit)? = null

    @Volatile
    var hasPendingWork: (() -> Boolean)? = null
}

/**
 * Android 14+ (API 34+) User-Initiated Data Transfer (UIDT) JobService (F014-R1).
 * Uses TRANSPORT_WIFI without NET_CAPABILITY_INTERNET (spike-verified on API 37).
 */
class TransferJobService : JobService() {
    override fun onStartJob(params: JobParameters): Boolean {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            val notif = TransferNotifications.buildOngoing(
                context = this,
                title = "PocketSFTP transfer running",
                text = "Tap to view queue",
                progressPercent = null,
            )
            setNotification(
                params,
                TransferNotifications.ONGOING_ID,
                notif,
                JOB_END_NOTIFICATION_POLICY_DETACH,
            )
        }
        val active = TransferServiceBridge.hasPendingWork?.invoke() ?: false
        if (!active) {
            jobFinished(params, false)
            return false
        }
        return true
    }

    override fun onStopJob(params: JobParameters): Boolean {
        // Reschedule only if work is still queued (do not reschedule after user cancel, F014).
        return TransferServiceBridge.hasPendingWork?.invoke() ?: false
    }
}

/**
 * Android 12–13 (API 31–33) dataSync foreground service host (F014-R2).
 * Also handles Pause / Cancel notification action intents across versions.
 */
class TransferForegroundService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            TransferNotifications.ACTION_PAUSE -> {
                TransferServiceBridge.onPauseAll?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
            TransferNotifications.ACTION_CANCEL -> {
                TransferServiceBridge.onCancelAll?.invoke()
                stopSelf()
                return START_NOT_STICKY
            }
        }
        val notif = TransferNotifications.buildOngoing(
            context = this,
            title = "PocketSFTP transfer running",
            text = "Tap to view queue",
            progressPercent = null,
        )
        startForeground(
            TransferNotifications.ONGOING_ID,
            notif,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )
        return START_NOT_STICKY
    }
}

/**
 * Schedules UIDT job on API 34+ and dataSync foreground service on API 31–33 (F014-R1, R2).
 * Refusal to schedule returns [StartResult.NeedsForeground] without dropping queued items.
 */
class AndroidExecutionHost(
    private val context: Context,
) : ExecutionHost {
    override fun ensureRunning(estimatedBytes: Long?): StartResult {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val scheduler = context.getSystemService(JobScheduler::class.java)
                    ?: return StartResult.NeedsForeground("JobScheduler unavailable")
                val networkRequest = NetworkRequest.Builder()
                    .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                    .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    .build()
                val builder = JobInfo.Builder(
                    UIDT_JOB_ID,
                    ComponentName(context, TransferJobService::class.java),
                )
                    .setUserInitiated(true)
                    .setRequiredNetwork(networkRequest)
                if (estimatedBytes != null && estimatedBytes > 0L) {
                    builder.setEstimatedNetworkBytes(estimatedBytes, estimatedBytes)
                }
                val result = scheduler.schedule(builder.build())
                if (result == JobScheduler.RESULT_SUCCESS) StartResult.Started
                else StartResult.NeedsForeground("Open PocketSFTP to continue transfers")
            } else {
                val intent = Intent(context, TransferForegroundService::class.java)
                context.startForegroundService(intent)
                StartResult.Started
            }
        } catch (t: Throwable) {
            StartResult.NeedsForeground(t.message ?: "Open PocketSFTP to continue transfers")
        }
    }

    companion object {
        const val UIDT_JOB_ID = 4201
    }
}
