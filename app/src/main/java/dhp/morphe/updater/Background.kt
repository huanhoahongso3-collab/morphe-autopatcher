package dhp.morphe.updater

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import java.util.concurrent.atomic.AtomicInteger

/** Notifications for update progress/results. All calls are safe without the notification permission. */
object Notifier {
    private const val CHANNEL_PROGRESS = "updates_progress"
    private const val CHANNEL_RESULT = "updates_result"
    const val PROGRESS_ID = 42
    private const val SUMMARY_ID = 45
    private const val ITEM_RESULT_BASE = 1000

    private fun nm(ctx: Context) = ctx.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

    private fun ensureChannels(ctx: Context) {
        if (Build.VERSION.SDK_INT >= 26) {
            val manager = nm(ctx)
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_PROGRESS,
                    tr("Update progress", "Tiến trình cập nhật"),
                    NotificationManager.IMPORTANCE_LOW,
                ),
            )
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_RESULT,
                    tr("Update results", "Kết quả cập nhật"),
                    NotificationManager.IMPORTANCE_DEFAULT,
                ),
            )
        }
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    private fun itemNotifId(key: String): Int = ITEM_RESULT_BASE + (key.hashCode() and 0x7FFF)

    /** [pct] null = indeterminate (installing/preparing). */
    fun build(ctx: Context, title: String, text: String, pct: Int?): Notification {
        ensureChannels(ctx)
        return NotificationCompat.Builder(ctx, CHANNEL_PROGRESS)
            .setSmallIcon(R.drawable.ic_stat_update)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(100, (pct ?: 0).coerceIn(0, 100), pct == null)
            .setContentIntent(openApp(ctx))
            .build()
    }

    private fun notifyOk(ctx: Context, id: Int, n: Notification) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        runCatching { nm(ctx).notify(id, n) }
    }

    fun progress(ctx: Context, name: String, pct: Int?) {
        val text = if (pct == null) tr("Installing…", "Đang cài đặt…") else tr("Downloading $pct%", "Đang tải $pct%")
        notifyOk(ctx, PROGRESS_ID, build(ctx, name, text, pct))
    }

    fun progress(ctx: Context, title: String, text: String, pct: Int?) {
        notifyOk(ctx, PROGRESS_ID, build(ctx, title, text, pct))
    }

    fun cancelProgress(ctx: Context) {
        runCatching { nm(ctx).cancel(PROGRESS_ID) }
    }

    fun finish(ctx: Context, title: String, text: String, itemKey: String = title) {
        ensureChannels(ctx)
        notifyOk(
            ctx, itemNotifId(itemKey),
            NotificationCompat.Builder(ctx, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle(title)
                .setContentText(text)
                .setStyle(NotificationCompat.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(openApp(ctx))
                .build(),
        )
    }

    fun readyToInstall(ctx: Context, count: Int, names: List<String>) {
        ensureChannels(ctx)
        val title = if (count == 1) {
            tr("${names.firstOrNull() ?: "Update"} ready to install", "${names.firstOrNull() ?: "Bản cập nhật"} đã sẵn sàng cài đặt")
        } else {
            tr("$count updates ready to install", "$count bản cập nhật đã sẵn sàng cài đặt")
        }
        val body = if (names.isNotEmpty()) {
            tr(
                "Downloaded: ${names.joinToString(", ")}. Open the app to install.",
                "Đã tải: ${names.joinToString(", ")}. Mở ứng dụng để cài đặt.",
            )
        } else {
            tr("Open the app to install.", "Mở ứng dụng để cài đặt.")
        }
        notifyOk(
            ctx, SUMMARY_ID,
            NotificationCompat.Builder(ctx, CHANNEL_RESULT)
                .setSmallIcon(R.drawable.ic_stat_update)
                .setContentTitle(title)
                .setContentText(body)
                .setStyle(NotificationCompat.BigTextStyle().bigText(body))
                .setAutoCancel(true)
                .setContentIntent(openApp(ctx))
                .build(),
        )
    }
}

/** True while the UI is visible (traditional package installer dialog needs it unless Shizuku/Root is used). */
object AppState {
    @Volatile var foreground = false
}

/** Process-wide scope so downloads keep running after the screen is closed. */
object UpdateEngine {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
}

/** Foreground service that keeps the process alive (and shows the progress notification) while updates run. */
class UpdateService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val n = Notifier.build(this, tr("App Updater", "Trình cập nhật"), tr("Starting…", "Đang khởi chạy…"), null)
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(Notifier.PROGRESS_ID, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else startForeground(Notifier.PROGRESS_ID, n)
        return START_NOT_STICKY
    }

    companion object {
        private val active = AtomicInteger(0)

        fun begin(ctx: Context) {
            if (active.getAndIncrement() == 0) {
                runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, UpdateService::class.java)) }
            }
        }

        fun end(ctx: Context) {
            if (active.decrementAndGet() <= 0) {
                active.set(0)
                ctx.stopService(Intent(ctx, UpdateService::class.java))
                Notifier.cancelProgress(ctx)
            }
        }
    }
}
