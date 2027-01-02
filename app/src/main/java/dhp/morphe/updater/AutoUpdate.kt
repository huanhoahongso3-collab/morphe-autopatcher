package dhp.morphe.updater

import android.content.Context
import androidx.work.*
import java.util.concurrent.TimeUnit

/** Installs every pending update silently (apps first, the manager itself last). Needs Shizuku or Root. */
object AutoUpdate {
    /** @return number of installs that succeeded, or -1 when no privileged mode is usable. */
    suspend fun runNow(ctx: Context): Int {
        val mode = Settings.mode(ctx)
        if (!Privileged.usable(mode)) return -1
        val items = Repository.check(ctx).filter { it.status == Status.UPDATE }   // CONFLICT items are never touched
        val sorted = items.sortedBy { i -> if (i.kind == Kind.MANAGER) 1 else 0 }
        var ok = 0
        for ((idx, it) in sorted.withIndex()) {
            val step = "(${idx + 1}/${sorted.size}) "
            var lastPct = -1
            var lastStage = ProgressStage.DOWNLOADING
            var lastNotifMs = 0L
            val file = runCatching {
                Repository.download(ctx, it) { p, bps, stage ->
                    val pct = (p * 100).toInt()
                    val now = android.os.SystemClock.elapsedRealtime()
                    if (stage != lastStage || pct != lastPct || now - lastNotifMs >= 500L) {
                        lastStage = stage
                        lastPct = pct
                        lastNotifMs = now
                        val text = if (stage == ProgressStage.DECRYPTING) {
                            tr("Decrypting $pct%", "Đang giải mã $pct%")
                        } else {
                            val spd = Repository.formatSpeed(bps)
                            val base = tr("Downloading $pct%", "Đang tải $pct%")
                            if (spd.isNotEmpty()) "$base • $spd" else base
                        }
                        Notifier.progress(ctx, "$step${it.name}", text, pct)
                    }
                }
            }.getOrNull()
            if (file == null) {
                Notifier.finish(ctx, it.name, tr("Download failed", "Tải thất bại"), itemKey = it.id)
                continue
            }
            Notifier.progress(ctx, "$step${it.name}", tr("Installing…", "Đang cài đặt…"), null)
            var activeFile = file
            var err = Privileged.install(mode, activeFile)
            if (err != null) {
                val low = err.lowercase()
                if ("parse_failed" in low || "invalid_apk" in low || "parse" in low || "corrupt" in low) {
                    Repository.deleteCachedApk(ctx, it)
                    lastPct = -1
                    lastStage = ProgressStage.DOWNLOADING
                    lastNotifMs = 0L
                    val fresh = runCatching {
                        Repository.download(ctx, it, forceRedownload = true) { p, bps, stage ->
                            val pct = (p * 100).toInt()
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (stage != lastStage || pct != lastPct || now - lastNotifMs >= 500L) {
                                lastStage = stage
                                lastPct = pct
                                lastNotifMs = now
                                val text = if (stage == ProgressStage.DECRYPTING) {
                                    tr("Decrypting $pct%", "Đang giải mã $pct%")
                                } else {
                                    val spd = Repository.formatSpeed(bps)
                                    val base = tr("Downloading $pct%", "Đang tải $pct%")
                                    if (spd.isNotEmpty()) "$base • $spd" else base
                                }
                                Notifier.progress(ctx, "$step${it.name}", text, pct)
                            }
                        }
                    }.getOrNull()
                    if (fresh != null) {
                        activeFile = fresh
                        Notifier.progress(ctx, "$step${it.name}", tr("Installing…", "Đang cài đặt…"), null)
                        err = Privileged.install(mode, activeFile)
                    }
                }
            }
            if (err == null) Repository.deleteCachedApk(ctx, it)   // keep a failed download cached for a manual retry
            Notifier.finish(ctx, it.name, if (err == null) tr("Updated", "Đã cập nhật") else tr("Install failed: $err", "Cài đặt thất bại: $err"), itemKey = it.id)
            if (err == null) {
                ok++
                (it.availablePatches ?: it.availableApp).let { v -> Repository.savePatches(ctx, it.id, v) }
            }
        }
        Notifier.cancelProgress(ctx)
        return ok
    }

    /** (Re)schedules or cancels the twice-a-week background job to match the setting. */
    fun schedule(ctx: Context) {
        val wm = WorkManager.getInstance(ctx)
        if (Settings.autoUpdate(ctx)) {
            val req = PeriodicWorkRequestBuilder<UpdateWorker>(84, TimeUnit.HOURS)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                .build()
            wm.enqueueUniquePeriodicWork("auto-update", ExistingPeriodicWorkPolicy.UPDATE, req)
        } else wm.cancelUniqueWork("auto-update")
    }
}

class UpdateWorker(ctx: Context, p: WorkerParameters) : CoroutineWorker(ctx, p) {
    override suspend fun doWork(): Result {
        if (!Settings.autoUpdate(applicationContext)) return Result.success()
        return runCatching { AutoUpdate.runNow(applicationContext) }.fold({ Result.success() }, { Result.retry() })
    }
}
