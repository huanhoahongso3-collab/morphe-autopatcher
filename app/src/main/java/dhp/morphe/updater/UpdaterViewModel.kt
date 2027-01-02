package dhp.morphe.updater

import android.app.Activity
import android.app.Application
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.resume

data class UiState(
    val loading: Boolean = true,
    val items: List<Item> = emptyList(),
    val error: String? = null,
    val conflict: Item? = null,                  // original app with another signature installed -> ask to uninstall it first
    val uninstallRequest: Item? = null,          // UI should open the system uninstall dialog for this item's package
    val uninstallConfirm: Item? = null,          // confirmation dialog before uninstalling any installed app/mod
    val microgPrompt: Item? = null,              // prompt user when installing an app that needs MicroG-RE
    val oldMicrogPrompt: Item? = null,           // warn user to uninstall legacy app.revanced.android.gms first
    val installRequest: Pair<Item, File>? = null,// UI should launch traditional PackageInstaller for this verified APK
    val installingNotice: String? = null,        // persistent banner warning user not to exit screen during install
    val mode: InstallMode = InstallMode.NORMAL,
    val autoUpdate: Boolean = false,
    val autoUpdateOnStart: Boolean = false,
    val priv: PrivStatus = PrivStatus(),
    val note: String? = null,
)

class UpdaterViewModel(app: Application) : AndroidViewModel(app) {
    private val _state = MutableStateFlow(
        UiState(
            mode = Settings.mode(app),
            autoUpdate = Settings.autoUpdate(app),
            autoUpdateOnStart = Settings.autoUpdateOnStart(app),
        ),
    )
    val state = _state.asStateFlow()
    private val ctx get() = getApplication<Application>()
    private var startupDone = false
    private val lastErrors = ConcurrentHashMap<String, String>()
    private val activeProgress = ConcurrentHashMap<String, Float>()
    private val activeSpeed = ConcurrentHashMap<String, Long>()
    private val activeStage = ConcurrentHashMap<String, ProgressStage>()
    private val preInstallUpdateTime = ConcurrentHashMap<String, Long>()
    private val queueLock = Any()
    private val pendingInstallQueue = ArrayDeque<Pair<Item, File>>()
    private val installMutex = Mutex()
    private var activeInstallDeferred: CompletableDeferred<Boolean>? = null
    @Volatile private var activeInstallTarget: Pair<Item, File>? = null
    @Volatile private var pendingReplace: Item? = null
    @Volatile private var pendingAfterLegacyMicrog: Item? = null
    @Volatile private var drainingQueue = false
    @Volatile private var batchRunning = false

    init {
        runCatching {
            rikka.shizuku.Shizuku.addRequestPermissionResultListener { _, _ -> refreshStatus() }
            rikka.shizuku.Shizuku.addBinderReceivedListener { refreshStatus() }
        }
        AutoUpdate.schedule(ctx)
        refreshStatus()
        refresh()
    }

    fun refreshStatus(checkRoot: Boolean = false) {
        viewModelScope.launch {
            val known = _state.value.priv.rootAvailable
            val s = withContext(Dispatchers.IO) {
                runCatching { Privileged.status(checkRoot || _state.value.mode == InstallMode.ROOT && !known, known) }
                    .getOrDefault(PrivStatus())
            }
            if (s != _state.value.priv) _state.update { it.copy(priv = s) }
        }
    }

    fun refresh() {
        _state.update { it.copy(loading = true, error = null) }
        viewModelScope.launch {
            runCatching { Repository.check(ctx) }
                .onSuccess { items ->
                    val shown = mergeUiState(items)
                    _state.update { it.copy(loading = false, items = shown) }
                    if (!startupDone) {
                        startupDone = true
                        if (Settings.autoUpdateOnStart(ctx)) runAutoUpdate()
                    }
                }
                .onFailure { e -> _state.update { it.copy(loading = false, error = e.message ?: "check failed") } }
        }
    }

    private fun mergeUiState(items: List<Item>): List<Item> = items.map { i ->
        i.copy(
            progress = activeProgress[i.id],
            error = lastErrors[i.id],
            speedBytesPerSec = activeSpeed[i.id] ?: 0L,
            stage = activeStage[i.id] ?: ProgressStage.DOWNLOADING,
        )
    }

    /** Called by MainActivity on ON_RESUME. */
    fun onAppResumed() {
        AppState.foreground = true
        refresh()
        drainPendingInstalls()
    }

    /** Silent install of everything pending (apps, then the manager). Needs Shizuku/Root. */
    private fun runAutoUpdate() {
        viewModelScope.launch {
            _state.update { it.copy(loading = true) }
            val n = withContext(Dispatchers.IO) { runCatching { AutoUpdate.runNow(ctx) }.getOrDefault(-1) }
            _state.update {
                it.copy(note = when {
                    n < 0 -> tr("Auto update needs Shizuku or Root (see settings).", "Tự động cập nhật cần Shizuku hoặc Root (xem trong Cài đặt).")
                    n == 0 -> null
                    else -> tr("Auto-installed $n update(s).", "Đã tự động cập nhật $n ứng dụng.")
                })
            }
            runCatching { Repository.check(ctx) }.onSuccess { items ->
                _state.update { it.copy(items = mergeUiState(items)) }
            }
            _state.update { it.copy(loading = false) }
        }
    }

    // ---- settings ----
    fun setMode(m: InstallMode) {
        Settings.setMode(ctx, m)
        _state.update { it.copy(mode = m) }
        if (m == InstallMode.SHIZUKU) Privileged.requestShizuku()
        refreshStatus(checkRoot = m == InstallMode.ROOT)
    }

    fun setAutoUpdate(v: Boolean) {
        Settings.setAutoUpdate(ctx, v)
        AutoUpdate.schedule(ctx)
        _state.update { it.copy(autoUpdate = v) }
    }

    fun setAutoUpdateOnStart(v: Boolean) {
        Settings.setAutoUpdateOnStart(ctx, v)
        _state.update { it.copy(autoUpdateOnStart = v) }
    }

    // ---- progress & state helpers ----
    private fun setProgress(
        id: String,
        p: Float?,
        speedBps: Long = 0L,
        stage: ProgressStage = ProgressStage.DOWNLOADING,
    ) {
        if (p == null) {
            activeProgress.remove(id)
            activeSpeed.remove(id)
            activeStage.remove(id)
        } else {
            activeProgress[id] = p
            activeStage[id] = stage
            if (p >= 0f && stage == ProgressStage.DOWNLOADING && speedBps > 0L) {
                activeSpeed[id] = speedBps
            } else {
                activeSpeed.remove(id)
            }
        }
        patch(id) {
            it.copy(
                progress = p,
                stage = stage,
                speedBytesPerSec = if (p != null && p >= 0f && stage == ProgressStage.DOWNLOADING) speedBps else 0L,
            )
        }
    }

    private fun patch(id: String, f: (Item) -> Item) =
        _state.update { s -> s.copy(items = s.items.map { if (it.id == id) f(it) else it }) }

    private fun enqueuePendingInstall(item: Item, file: File) {
        synchronized(queueLock) {
            if (pendingInstallQueue.none { it.first.id == item.id }) {
                pendingInstallQueue.addLast(item to file)
            }
        }
    }

    private fun dequeuePendingInstall(): Pair<Item, File>? =
        synchronized(queueLock) { pendingInstallQueue.removeFirstOrNull() }

    private fun hasPendingInstalls(): Boolean =
        synchronized(queueLock) { pendingInstallQueue.isNotEmpty() }

    private fun snapshotPendingNames(): List<String> =
        synchronized(queueLock) { pendingInstallQueue.map { it.first.name } }

    private fun needsMicrog(item: Item): Boolean =
        item.id == "youtube" || item.id == "google-photos" ||
            item.pkg == "com.google.android.youtube" || item.pkg == "com.google.android.apps.photos"

    private val legacyMicrogPkg = "app.revanced.android.gms"

    private fun isLegacyMicrogInstalled(): Boolean = try {
        ctx.packageManager.getPackageInfo(legacyMicrogPkg, 0)
        true
    } catch (_: PackageManager.NameNotFoundException) {
        false
    }

    private fun isMicrogInstalled(): Boolean =
        listOf(Repository.MICROG_PKG, legacyMicrogPkg).any { pkg ->
            try {
                ctx.packageManager.getPackageInfo(pkg, 0)
                true
            } catch (_: PackageManager.NameNotFoundException) {
                false
            }
        }

    fun dismissOldMicrogPrompt() = _state.update { it.copy(oldMicrogPrompt = null) }

    fun continueInstallNewMicrog(item: Item) {
        dismissOldMicrogPrompt()
        update(item, skipMicrogCheck = true)
    }

    fun uninstallOldMicrogAndInstall(item: Item) {
        dismissOldMicrogPrompt()
        val mode = Settings.mode(ctx)
        if (mode != InstallMode.NORMAL) {
            viewModelScope.launch {
                val usable = withContext(Dispatchers.IO) { Privileged.usable(mode) }
                if (usable) {
                    val ok = withContext(Dispatchers.IO) { Privileged.uninstall(mode, legacyMicrogPkg) }
                    if (ok) {
                        update(item, skipMicrogCheck = true)
                    } else {
                        val msg = tr("Could not uninstall the old MicroG.", "Không gỡ được MicroG bản cũ.")
                        lastErrors[item.id] = msg
                        patch(item.id) { it.copy(error = msg) }
                    }
                } else {
                    pendingAfterLegacyMicrog = item
                    pendingReplace = null
                    _state.update { it.copy(uninstallRequest = item.copy(pkg = legacyMicrogPkg, name = "MicroG (old)")) }
                }
            }
        } else {
            pendingAfterLegacyMicrog = item
            pendingReplace = null
            _state.update { it.copy(uninstallRequest = item.copy(pkg = legacyMicrogPkg, name = "MicroG (old)")) }
        }
    }

    fun dismissMicrogPrompt() = _state.update { it.copy(microgPrompt = null) }

    fun installMicrogFromPrompt() {
        dismissMicrogPrompt()
        val mg = _state.value.items.firstOrNull { it.kind == Kind.MICROG }
        if (mg != null) {
            update(mg, skipMicrogCheck = true)
        } else {
            _state.update {
                it.copy(note = tr("Please install MicroG-RE first.", "Vui lòng cài đặt MicroG-RE trước."))
            }
        }
    }

    fun continueWithoutMicrog(item: Item) {
        dismissMicrogPrompt()
        update(item, skipMicrogCheck = true)
    }

    // ---- single update / install ----
    fun update(item: Item, skipMicrogCheck: Boolean = false) {
        if (item.status == Status.CONFLICT) {
            _state.update { it.copy(conflict = item) }
            return
        }
        if (!skipMicrogCheck && item.kind == Kind.MICROG && isLegacyMicrogInstalled()) {
            _state.update { it.copy(oldMicrogPrompt = item) }
            return
        }
        if (!skipMicrogCheck && needsMicrog(item) && !isMicrogInstalled()) {
            _state.update { it.copy(microgPrompt = item) }
            return
        }
        if (activeProgress.containsKey(item.id)) return
        if (batchRunning) {
            _state.update {
                it.copy(note = tr("An update batch is already running.", "Đang cập nhật hàng loạt, vui lòng chờ hoàn tất."))
            }
            return
        }

        UpdateService.begin(ctx)
        UpdateEngine.scope.launch {
            try {
                processOne(item, stepLabel = "")
            } finally {
                UpdateService.end(ctx)
            }
        }
    }

    /** Downloads all updates and installs them sequentially one by one. */
    fun updateAll() {
        if (batchRunning) return
        val targets = _state.value.items
            .filter { it.status == Status.UPDATE && it.kind != Kind.MANAGER && !activeProgress.containsKey(it.id) }
        if (targets.isEmpty()) return

        batchRunning = true
        _state.update { it.copy(note = null) }
        UpdateService.begin(ctx)
        UpdateEngine.scope.launch {
            try {
                var queuedInBg = 0
                val queuedNames = mutableListOf<String>()
                for ((idx, item) in targets.withIndex()) {
                    val step = "(${idx + 1}/${targets.size}) "
                    val queued = processOne(item, stepLabel = step)
                    if (queued) {
                        queuedInBg++
                        queuedNames += item.name
                    }
                }
                if (queuedInBg > 0 && !AppState.foreground) {
                    Notifier.readyToInstall(ctx, queuedInBg, queuedNames)
                }
            } finally {
                batchRunning = false
                UpdateService.end(ctx)
            }
        }
    }

    private fun isCorruptInstallError(status: Int, msg: String?): Boolean {
        if (status == PackageInstaller.STATUS_FAILURE_INVALID) return true
        val m = (msg ?: "").lowercase()
        return "parse_failed" in m || "invalid_apk" in m || "parse" in m || "corrupt" in m
    }

    /**
     * Downloads (or reuses cached verified APK) and installs [item].
     * Returns true if the APK was queued for foreground install because the app was in the background.
     */
    private suspend fun processOne(item: Item, stepLabel: String): Boolean {
        lastErrors.remove(item.id)
        patch(item.id) { it.copy(error = null) }
        setProgress(item.id, 0f)
        var lastPct = -1
        var lastStage = ProgressStage.DOWNLOADING
        var lastNotifMs = 0L

        val file = runCatching {
            Repository.download(ctx, item, forceRedownload = false) { p, bps, stage ->
                setProgress(item.id, p, bps, stage)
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
                    Notifier.progress(ctx, "$stepLabel${item.name}", text, pct)
                }
            }
        }.getOrElse { e ->
            val msg = e.message ?: tr("Download failed", "Tải thất bại")
            lastErrors[item.id] = msg
            Notifier.finish(ctx, item.name, msg, itemKey = item.id)
            setProgress(item.id, null)
            patch(item.id) { it.copy(error = msg, downloaded = false) }
            return false
        }

        // Verified APK is safely cached on disk now.
        patch(item.id) { it.copy(downloaded = true) }

        val mode0 = Settings.mode(ctx)
        val silent = mode0 != InstallMode.NORMAL && withContext(Dispatchers.IO) { Privileged.usable(mode0) }

        if (silent) {
            setProgress(item.id, -1f, stage = ProgressStage.INSTALLING)
            Notifier.progress(ctx, "$stepLabel${item.name}", tr("Installing…", "Đang cài đặt…"), null)
            var (ok, msg, status) = installPrivilegedSuspend(mode0, file)
            if (!ok && isCorruptInstallError(status, msg)) {
                Repository.deleteCachedApk(ctx, item)
                lastPct = -1
                lastStage = ProgressStage.DOWNLOADING
                lastNotifMs = 0L
                setProgress(item.id, 0f)
                val fresh = runCatching {
                    Repository.download(ctx, item, forceRedownload = true) { p, bps, stage ->
                        setProgress(item.id, p, bps, stage)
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
                            Notifier.progress(ctx, "$stepLabel${item.name}", text, pct)
                        }
                    }
                }.getOrNull()
                if (fresh != null) {
                    patch(item.id) { it.copy(downloaded = true) }
                    setProgress(item.id, -1f, stage = ProgressStage.INSTALLING)
                    Notifier.progress(ctx, "$stepLabel${item.name}", tr("Installing…", "Đang cài đặt…"), null)
                    val retry = installPrivilegedSuspend(mode0, fresh)
                    ok = retry.first
                    msg = retry.second
                    status = retry.third
                }
            }
            handlePrivilegedResult(item, ok, msg, status)
            return false
        }

        // Normal mode: use traditional PackageInstaller dialog in the foreground.
        if (!AppState.foreground) {
            setProgress(item.id, null)
            enqueuePendingInstall(item, file)
            if (!batchRunning) {
                Notifier.readyToInstall(ctx, 1, listOf(item.name))
            } else {
                Notifier.finish(
                    ctx,
                    item.name,
                    tr("Downloaded — open the app to install", "Đã tải xong — mở ứng dụng để cài đặt"),
                    itemKey = item.id,
                )
            }
            return true
        }

        // Foreground traditional install: serialize so dialogs never overlap.
        installMutex.lock()
        try {
            if (!AppState.foreground) {
                setProgress(item.id, null)
                enqueuePendingInstall(item, file)
                Notifier.readyToInstall(ctx, 1, listOf(item.name))
                return true
            }
            requestForegroundInstall(item, file, stepLabel)
        } finally {
            installMutex.unlock()
        }
        return false
    }

    private suspend fun installPrivilegedSuspend(mode: InstallMode, file: File): Triple<Boolean, String?, Int> =
        suspendCancellableCoroutine { cont ->
            Installer.installPrivileged(mode, file) { ok, msg, status ->
                if (cont.isActive) cont.resume(Triple(ok, msg, status))
            }
        }

    private fun handlePrivilegedResult(item: Item, ok: Boolean, msg: String?, status: Int) {
        if (ok) {
            Repository.deleteCachedApk(ctx, item)
            Notifier.finish(ctx, item.name, tr("Updated", "Đã cập nhật"), itemKey = item.id)
            (item.availablePatches ?: item.availableApp).let { Repository.savePatches(ctx, item.id, it) }
            setProgress(item.id, null)
            patch(item.id) { it.copy(downloaded = false, error = null) }
            refresh()
        } else {
            val m = (msg ?: "").lowercase()
            val conflict = item.installedApp != null && item.kind != Kind.MANAGER &&
                (status == PackageInstaller.STATUS_FAILURE_CONFLICT ||
                    status == PackageInstaller.STATUS_FAILURE_INCOMPATIBLE ||
                    "signature" in m || "certificate" in m || "incompatible" in m)
            val errText = msg ?: tr("Install failed", "Cài đặt thất bại")
            Notifier.finish(ctx, item.name, errText, itemKey = item.id)
            val text = "$errText (code $status)"
            if (!conflict) lastErrors[item.id] = text
            setProgress(item.id, null)
            patch(item.id) { it.copy(error = if (conflict) null else text, downloaded = true) }
            if (conflict) _state.update { it.copy(conflict = item) }
        }
    }

    private suspend fun requestForegroundInstall(item: Item, file: File, stepLabel: String) {
        // Re-verify APK right before launching installer so we never launch a corrupt file.
        val valid = withContext(Dispatchers.IO) { Repository.isValidApk(ctx, file, item) }
        if (!valid) {
            Repository.deleteCachedApk(ctx, item)
            val msg = tr("APK is corrupted — please download again", "Tệp APK bị hỏng — vui lòng tải lại")
            lastErrors[item.id] = msg
            Notifier.finish(ctx, item.name, msg, itemKey = item.id)
            setProgress(item.id, null)
            patch(item.id) { it.copy(error = msg, downloaded = false) }
            return
        }

        preInstallUpdateTime[item.id] = Installer.lastUpdateTime(ctx, item.pkg)
        setProgress(item.id, -1f, stage = ProgressStage.INSTALLING)
        Notifier.progress(
            ctx,
            "$stepLabel${item.name}",
            tr("Installing… Please do not exit screen", "Đang cài đặt… Vui lòng giữ nguyên màn hình"),
            null,
        )
        val deferred = CompletableDeferred<Boolean>()
        activeInstallDeferred = deferred
        activeInstallTarget = item to file
        _state.update {
            it.copy(
                installRequest = item to file,
                installingNotice = tr(
                    "Installing ${item.name}… Please do not exit this screen until installation finishes.",
                    "Đang cài đặt ${item.name}… Vui lòng không thoát màn hình cho đến khi hoàn tất.",
                ),
            )
        }
        deferred.await()
    }

    /** Called by MainActivity immediately after launching the system package installer activity. */
    fun clearInstallRequest() = _state.update { it.copy(installRequest = null) }

    /** Called by MainActivity if "Install unknown apps" permission is not granted yet. */
    fun onInstallPermissionMissing(item: Item) {
        val deferred = activeInstallDeferred
        activeInstallDeferred = null
        activeInstallTarget = null
        val msg = tr(
            "Allow 'Install unknown apps' to install ${item.name}",
            "Hãy bật quyền 'Cài đặt ứng dụng không rõ nguồn gốc' để cài ${item.name}",
        )
        lastErrors[item.id] = msg
        setProgress(item.id, null)
        patch(item.id) { it.copy(error = msg, downloaded = true) }
        _state.update { it.copy(installRequest = null, installingNotice = null, note = msg) }
        deferred?.complete(false)
    }

    /** Called by MainActivity when the traditional system PackageInstaller activity returns. */
    fun onInstallResult(resultCode: Int) {
        val target = activeInstallTarget ?: return
        activeInstallTarget = null
        val (item, file) = target
        val deferred = activeInstallDeferred
        activeInstallDeferred = null
        val preTime = preInstallUpdateTime.remove(item.id) ?: 0L
        _state.update { it.copy(installRequest = null, installingNotice = null) }

        UpdateEngine.scope.launch {
            val installedOk = withContext(Dispatchers.IO) {
                resultCode == Activity.RESULT_OK || Installer.isInstalledVersion(ctx, item, preTime)
            }
            if (installedOk) {
                Repository.deleteCachedApk(ctx, item)
                (item.availablePatches ?: item.availableApp).let { Repository.savePatches(ctx, item.id, it) }
                lastErrors.remove(item.id)
                Notifier.finish(ctx, item.name, tr("Updated", "Đã cập nhật"), itemKey = item.id)
                setProgress(item.id, null)
                patch(item.id) { it.copy(downloaded = false, error = null) }
                refresh()
            } else {
                // Keep verified APK cached so the user does NOT have to redownload!
                val msg = if (resultCode == Activity.RESULT_CANCELED) {
                    tr("Install canceled — tap Install now to retry", "Đã hủy cài đặt — nhấn Cài ngay để thử lại")
                } else {
                    tr("Install failed — tap Install now to retry", "Cài đặt thất bại — nhấn Cài ngay để thử lại")
                }
                lastErrors[item.id] = msg
                Notifier.finish(ctx, item.name, msg, itemKey = item.id)
                setProgress(item.id, null)
                patch(item.id) { it.copy(error = msg, downloaded = file.exists()) }
            }
            deferred?.complete(installedOk)
        }
    }

    /** Drains queued background-downloaded APKs one by one when the app comes to the foreground. */
    private fun drainPendingInstalls() {
        if (drainingQueue || !hasPendingInstalls()) return
        drainingQueue = true
        UpdateService.begin(ctx)
        UpdateEngine.scope.launch {
            try {
                while (AppState.foreground) {
                    val next = dequeuePendingInstall() ?: break
                    val (item, file) = next
                    if (!file.exists()) continue
                    installMutex.lock()
                    try {
                        if (!AppState.foreground) {
                            enqueuePendingInstall(item, file)
                            break
                        }
                        requestForegroundInstall(item, file, stepLabel = "")
                    } finally {
                        installMutex.unlock()
                    }
                }
            } finally {
                drainingQueue = false
                UpdateService.end(ctx)
            }
        }
    }

    fun dismissConflict() = _state.update { it.copy(conflict = null) }

    /** User confirmed: remove the original app (silently in Shizuku/Root mode), then install the mod. */
    fun replaceOriginal(item: Item) {
        dismissConflict()
        val mode = Settings.mode(ctx)
        if (mode != InstallMode.NORMAL && Privileged.usable(mode)) {
            viewModelScope.launch {
                val ok = withContext(Dispatchers.IO) { Privileged.uninstall(mode, item.pkg) }
                if (ok) update(item.copy(status = Status.NOT_INSTALLED, installedApp = null))
                else patch(item.id) { it.copy(error = tr("Could not uninstall the original app.", "Không gỡ được ứng dụng gốc.")) }
            }
        } else {
            pendingReplace = item
            _state.update { it.copy(uninstallRequest = item) }
        }
    }

    fun requestUninstall(item: Item) = _state.update { it.copy(uninstallConfirm = item) }

    fun dismissUninstallConfirm() = _state.update { it.copy(uninstallConfirm = null) }

    /** Uninstalls any installed app/mod (silently in Shizuku/Root mode, else system dialog). */
    fun confirmUninstall(item: Item) {
        dismissUninstallConfirm()
        val mode = Settings.mode(ctx)
        if (mode != InstallMode.NORMAL) {
            viewModelScope.launch {
                val usable = withContext(Dispatchers.IO) { Privileged.usable(mode) }
                if (usable) {
                    val ok = withContext(Dispatchers.IO) { Privileged.uninstall(mode, item.pkg) }
                    if (ok) {
                        lastErrors.remove(item.id)
                        _state.update {
                            it.copy(note = tr("Uninstalled ${item.name}.", "Đã gỡ ${item.name}."))
                        }
                        refresh()
                    } else {
                        val msg = tr("Could not uninstall ${item.name}.", "Không gỡ được ${item.name}.")
                        lastErrors[item.id] = msg
                        patch(item.id) { it.copy(error = msg) }
                    }
                } else {
                    pendingReplace = null
                    _state.update { it.copy(uninstallRequest = item) }
                }
            }
        } else {
            pendingReplace = null
            _state.update { it.copy(uninstallRequest = item) }
        }
    }

    fun clearUninstallRequest() = _state.update { it.copy(uninstallRequest = null) }

    /** The system uninstall dialog closed: handle legacy MicroG migration, original app replace, or plain refresh. */
    fun afterUninstall() {
        val nextMicrog = pendingAfterLegacyMicrog
        if (nextMicrog != null) {
            pendingAfterLegacyMicrog = null
            if (!isLegacyMicrogInstalled()) update(nextMicrog, skipMicrogCheck = true) else refresh()
            return
        }
        val item = pendingReplace
        pendingReplace = null
        if (item == null) {
            refresh()
            return
        }
        val gone = try {
            ctx.packageManager.getPackageInfo(item.pkg, 0)
            false
        } catch (_: PackageManager.NameNotFoundException) {
            true
        }
        if (gone) update(item.copy(status = Status.NOT_INSTALLED, installedApp = null)) else refresh()
    }
}
