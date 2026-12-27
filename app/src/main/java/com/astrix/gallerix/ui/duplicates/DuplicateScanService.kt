package com.astrix.gallerix.ui.duplicates

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager
import android.os.SystemClock
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.astrix.gallerix.data.GalleryItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** The duplicate scan, kept apart from any screen so that it carries on when you go elsewhere. */
object DuplicateScanner {
    data class State(
        val progress: Pair<Int, Int>? = null,   // null when not scanning
        val files: List<Scanned>? = null,       // the last finished scan
        val failed: Boolean = false,
        val justFinished: Boolean = false       // true until the results have been shown once
    )

    internal val flow = MutableStateFlow(State())
    val state = flow.asStateFlow()
    internal var queue: List<GalleryItem> = emptyList()

    fun start(context: Context, items: List<GalleryItem>) {
        if (flow.value.progress != null || items.isEmpty()) return
        queue = items
        flow.update { it.copy(progress = 0 to items.size, failed = false, justFinished = false) }
        runCatching {
            ContextCompat.startForegroundService(context, Intent(context, DuplicateScanService::class.java))
        }.onFailure { flow.update { it.copy(progress = null, failed = true) } }
    }

    fun cancel(context: Context) {
        context.stopService(Intent(context, DuplicateScanService::class.java))
        flow.update { it.copy(progress = null) }
    }

    fun seen() = flow.update { it.copy(justFinished = false) }

    /** Takes files that have gone (to the Trash, or elsewhere) out of the results. */
    fun removed(ids: Set<Long>) = flow.update { s -> s.copy(files = s.files?.filter { it.item.id !in ids }) }
}

private const val Channel = "duplicate_scan"
private const val RunningId = 7301
private const val DoneId = 7302
private const val ActionCancel = "com.astrix.gallerix.CANCEL_DUPLICATE_SCAN"

/** Runs the scan with a notification showing how far it is, so Android lets it continue in the background. */
class DuplicateScanService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var job: Job? = null
    private var wake: PowerManager.WakeLock? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(Channel, "Duplicate scan", NotificationManager.IMPORTANCE_LOW)
        )
        val items = DuplicateScanner.queue
        startForeground(RunningId, running(0, items.size), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        if (intent?.action == ActionCancel || items.isEmpty()) {
            DuplicateScanner.flow.update { it.copy(progress = null) }
            stopSelf()
            return START_NOT_STICKY
        }
        if (job?.isActive == true) return START_NOT_STICKY
        manager.cancel(DoneId)
        DuplicateScanner.flow.update { it.copy(progress = 0 to items.size) }
        // keep working with the screen off, for an hour at most
        wake = getSystemService(PowerManager::class.java)
            .newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "Gallerix:duplicates")
            .apply { acquire(60 * 60 * 1000L) }

        job = scope.launch {
            try {
                var shown = 0L
                val found = scanFiles(applicationContext, items) { done, total ->
                    if (job?.isActive != true) return@scanFiles
                    DuplicateScanner.flow.update { it.copy(progress = done to total) }
                    val now = SystemClock.elapsedRealtime()
                    if (now - shown > 1000) {
                        shown = now
                        manager.notify(RunningId, running(done, total))
                    }
                }
                DuplicateScanner.flow.value = DuplicateScanner.State(files = found, justFinished = true)
                manager.notify(
                    DoneId,
                    base().setContentTitle("Duplicate scan finished")
                        .setContentText("Open Settings in Gallerix to see the results.")
                        .setAutoCancel(true).build()
                )
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {   // also out of memory
                DuplicateScanner.flow.update { it.copy(progress = null, failed = true) }
            }
            stopSelf()
        }
        return START_NOT_STICKY
    }

    private fun base() = NotificationCompat.Builder(this, Channel)
        .setSmallIcon(android.R.drawable.ic_menu_search)
        .setContentIntent(
            packageManager.getLaunchIntentForPackage(packageName)?.let {
                PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE)
            }
        )

    private fun running(done: Int, total: Int): Notification {
        val cancel = PendingIntent.getService(
            this, 1, Intent(this, DuplicateScanService::class.java).setAction(ActionCancel),
            PendingIntent.FLAG_IMMUTABLE
        )
        return base().setContentTitle("Looking for duplicates")
            .setContentText("$done of $total")
            .setProgress(total, done, total == 0)
            .setOngoing(true).setOnlyAlertOnce(true)
            .addAction(0, "Cancel", cancel)
            .build()
    }

    // newer Android versions limit how long this kind of work may run
    override fun onTimeout(startId: Int, fgsType: Int) {
        DuplicateScanner.flow.update { it.copy(progress = null, failed = true) }
        stopSelf()
    }

    override fun onDestroy() {
        scope.cancel()
        wake?.takeIf { it.isHeld }?.release()
        super.onDestroy()
    }
}