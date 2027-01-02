package dhp.morphe.updater

import android.content.Context
import android.content.pm.PackageManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.CipherInputStream
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object Repository {
    /** MicroG-RE package + source; adjust here if upstream changes. */
    const val MICROG_REPO = "MorpheApp/morphe-microg"
    const val MICROG_PKG = "app.morphe.android.gms"

    fun formatSpeed(bps: Long): String = when {
        bps >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.1f MB/s", bps / (1024.0 * 1024.0))
        bps >= 1024L -> String.format(java.util.Locale.US, "%d KB/s", bps / 1024L)
        else -> ""
    }

    private val json = Json { ignoreUnknownKeys = true }
    private val http = OkHttpClient.Builder()
        .connectTimeout(30, TimeUnit.SECONDS)
        .readTimeout(60, TimeUnit.SECONDS)
        .build()

    private fun get(url: String): String {
        val b = Request.Builder().url(url).header("User-Agent", UA)
        if (url.startsWith("https://api.github.com")) b.header("Accept", "application/vnd.github+json")
        val req = b.build()
        http.newCall(req).execute().use { r ->
            check(r.isSuccessful) { "HTTP ${r.code} for $url" }
            return r.body!!.string()
        }
    }

    /**
     * Latest release WITHOUT the REST API: api.github.com allows only 60 requests/hour per IP for anonymous
     * clients and answers HTTP 403 once that is used up. github.com's own pages have no such limit:
     * /releases/latest redirects to the tag, /releases/expanded_assets/<tag> lists the asset links.
     */
    private fun latestWeb(repo: String): GhRelease {
        val tag = http.newCall(Request.Builder().url("https://github.com/$repo/releases/latest").header("User-Agent", UA).build())
            .execute().use { r ->
                check(r.isSuccessful) { "HTTP ${r.code}" }
                r.request.url.pathSegments.last()
            }
        val html = http.newCall(Request.Builder().url("https://github.com/$repo/releases/expanded_assets/$tag").header("User-Agent", UA).build())
            .execute().use { r -> check(r.isSuccessful) { "HTTP ${r.code}" }; r.body!!.string() }
        val assets = Regex("href=\"(/${Regex.escape(repo)}/releases/download/[^\"]+)\"").findAll(html).map { it.groupValues[1] }.distinct()
            .map { path -> GhAsset(path.substringAfterLast('/'), "https://github.com$path") }.toList()
        check(assets.isNotEmpty()) { "no assets found" }
        return GhRelease(tag, assets)
    }

    private const val UA = "AppUpdater/1.0"

    private fun latest(repo: String): GhRelease =
        runCatching { latestWeb(repo) }.getOrElse {
            // fall back to the REST API (works while the anonymous quota lasts)
            json.decodeFromString<GhRelease>(get("https://api.github.com/repos/$repo/releases/latest"))
        }

    // ---- version helpers ----
    fun newer(candidate: String, installed: String): Boolean {
        val a = Regex("\\d+").findAll(candidate).map { it.value.toBigInteger() }.toList()
        val b = Regex("\\d+").findAll(installed).map { it.value.toBigInteger() }.toList()
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrNull(i) ?: 0.toBigInteger()
            val y = b.getOrNull(i) ?: 0.toBigInteger()
            if (x != y) return x > y
        }
        return false
    }

    private fun installed(ctx: Context, pkg: String): Pair<String, Long>? = try {
        val i = ctx.packageManager.getPackageInfo(pkg, 0)
        @Suppress("DEPRECATION")
        val code = if (android.os.Build.VERSION.SDK_INT >= 28) i.longVersionCode else i.versionCode.toLong()
        (i.versionName ?: "?") to code
    } catch (_: PackageManager.NameNotFoundException) { null }

    /** SHA-256 hashes of the signing certificates of [pkg], or null when it is not installed. */
    @Suppress("DEPRECATION")
    fun certs(ctx: Context, pkg: String): Set<String>? = try {
        val sigs = if (android.os.Build.VERSION.SDK_INT >= 28) {
            val i = ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNING_CERTIFICATES)
            i.signingInfo?.apkContentsSigners
        } else ctx.packageManager.getPackageInfo(pkg, PackageManager.GET_SIGNATURES).signatures
        sigs?.map { s -> MessageDigest.getInstance("SHA-256").digest(s.toByteArray()).joinToString("") { "%02x".format(it) } }?.toSet()
    } catch (_: PackageManager.NameNotFoundException) { null }

    private fun prefs(ctx: Context) = ctx.getSharedPreferences("installed", Context.MODE_PRIVATE)
    fun savedPatches(ctx: Context, id: String): String? = prefs(ctx).getString(id, null)
    fun savePatches(ctx: Context, id: String, v: String) = prefs(ctx).edit().putString(id, v).apply()

    // ---- cache & integrity helpers ----
    fun cacheDir(ctx: Context): File = File(ctx.cacheDir, "updates").apply { mkdirs() }

    private fun safeName(s: String): String = s.replace(Regex("[^A-Za-z0-9._-]"), "_")

    fun apkFile(ctx: Context, item: Item): File =
        File(cacheDir(ctx), "${safeName(item.id)}-${safeName(item.availableApp)}-${safeName(item.availablePatches ?: "")}.apk")

    fun partFile(ctx: Context, item: Item): File =
        File(cacheDir(ctx), "${apkFile(ctx, item).name}.part")

    private fun sha256(f: File): String {
        val m = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { i ->
            val b = ByteArray(64 * 1024)
            while (true) {
                val n = i.read(b)
                if (n < 0) break
                m.update(b, 0, n)
            }
        }
        return m.digest().joinToString("") { b -> "%02x".format(b) }
    }

    /** Verifies file existence, checksum (or size), and that Android can parse the APK archive for the expected package. */
    fun isValidApk(ctx: Context, file: File, item: Item, precomputedSha256: String? = null): Boolean {
        if (!file.exists() || file.length() <= 0L) return false
        if (item.sha256 != null) {
            val got = precomputedSha256 ?: runCatching { sha256(file) }.getOrNull() ?: return false
            if (!got.equals(item.sha256, ignoreCase = true)) return false
        } else if (item.size > 0 && file.length() != item.size) {
            return false
        }
        val pkgInfo = runCatching {
            ctx.packageManager.getPackageArchiveInfo(file.absolutePath, 0)
        }.getOrNull() ?: return false
        if (item.pkg.isNotEmpty() && pkgInfo.packageName != item.pkg) return false
        return true
    }

    /** Returns the cached verified APK for [item] if present and valid; deletes corrupt copies and returns null. */
    fun cachedApk(ctx: Context, item: Item): File? {
        val f = apkFile(ctx, item)
        if (!f.exists()) return null
        return if (isValidApk(ctx, f, item)) f else {
            f.delete()
            null
        }
    }

    /** Deletes both the finished APK and any partial download for [item] (call only after confirmed install success). */
    fun deleteCachedApk(ctx: Context, item: Item) {
        runCatching { apkFile(ctx, item).delete() }
        runCatching { partFile(ctx, item).delete() }
        runCatching { File(cacheDir(ctx), "${apkFile(ctx, item).name}.enc.part").delete() }
    }

    private fun decryptAsset(ctx: Context, src: File, dst: File, onProgress: (Float) -> Unit): String {
        val certHex = certs(ctx, ctx.packageName)?.firstOrNull()
            ?: error("Missing app signature")
        val keyBytes = MessageDigest.getInstance("SHA-256")
            .digest("morphe-asset-v1:$certHex".toByteArray(Charsets.UTF_8))
        val digest = MessageDigest.getInstance("SHA-256")
        val header = ByteArray(5)
        val totalLen = src.length()
        FileInputStream(src).use { raw ->
            check(raw.read(header) == 5 && String(header, 0, 4, Charsets.US_ASCII) == "MENC") {
                "Invalid encrypted header"
            }
            val version = header[4].toInt()
            if (version == 2) {
                val iv = ByteArray(16)
                check(raw.read(iv) == 16) { "Truncated IV" }
                val payloadTotal = (totalLen - 21L).coerceAtLeast(1L)
                val cipher = Cipher.getInstance("AES/CTR/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(iv))
                val inBuf = ByteArray(256 * 1024)
                val outBuf = ByteArray(256 * 1024 + cipher.blockSize)
                var done = 0L
                var lastReportMs = 0L
                onProgress(0f)
                FileOutputStream(dst).use { out ->
                    while (true) {
                        val n = raw.read(inBuf)
                        if (n < 0) break
                        val decLen = cipher.update(inBuf, 0, n, outBuf, 0)
                        if (decLen > 0) {
                            digest.update(outBuf, 0, decLen)
                            out.write(outBuf, 0, decLen)
                        }
                        done += n
                        val now = android.os.SystemClock.elapsedRealtime()
                        if (now - lastReportMs >= 100L) {
                            lastReportMs = now
                            onProgress((done.toFloat() / payloadTotal).coerceIn(0f, 1f))
                        }
                    }
                    val tailLen = cipher.doFinal(outBuf, 0)
                    if (tailLen > 0) {
                        digest.update(outBuf, 0, tailLen)
                        out.write(outBuf, 0, tailLen)
                    }
                    out.flush()
                }
                onProgress(1f)
            } else if (version == 1) {
                val iv = ByteArray(12)
                check(raw.read(iv) == 12) { "Truncated IV" }
                val payloadTotal = (totalLen - 17L - 16L).coerceAtLeast(1L)
                val cipher = Cipher.getInstance("AES/GCM/NoPadding")
                cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), GCMParameterSpec(128, iv))
                cipher.updateAAD(header)
                val buf = ByteArray(256 * 1024)
                var done = 0L
                var lastReportMs = 0L
                onProgress(0f)
                CipherInputStream(raw, cipher).use { dec ->
                    FileOutputStream(dst).use { out ->
                        while (true) {
                            val n = dec.read(buf)
                            if (n < 0) break
                            digest.update(buf, 0, n)
                            out.write(buf, 0, n)
                            done += n
                            val now = android.os.SystemClock.elapsedRealtime()
                            if (now - lastReportMs >= 100L) {
                                lastReportMs = now
                                onProgress((done.toFloat() / payloadTotal).coerceIn(0f, 1f))
                            }
                        }
                        out.flush()
                    }
                }
                onProgress(1f)
            } else {
                error("Unsupported encrypted version: $version")
            }
        }
        return digest.digest().joinToString("") { b -> "%02x".format(b) }
    }

    /** Clears all cached APKs and partial downloads in the updates cache directory. */
    fun clearCache(ctx: Context) {
        cacheDir(ctx).listFiles()?.forEach { runCatching { it.delete() } }
    }

    /** Total size in bytes of all files currently stored in the updates cache directory. */
    fun cacheSizeBytes(ctx: Context): Long =
        cacheDir(ctx).listFiles()?.sumOf { if (it.isFile) it.length() else 0L } ?: 0L

    // ---- check ----
    suspend fun check(ctx: Context): List<Item> = withContext(Dispatchers.IO) {
        val items = mutableListOf<Item>()
        val rel = latest(BuildConfig.GITHUB_REPO)
        fun url(name: String) = rel.assets.first { it.name == name }.browser_download_url
        val doc = json.decodeFromString<VersionsDoc>(url("versions.json").let(::get))

        // 1) the manager itself
        doc.manager?.let { m ->
            val self = BuildConfig.VERSION_CODE.toLong()
            val it = Item(
                "manager", "App Updater", Kind.MANAGER, ctx.packageName,
                if (m.versionCode > self) Status.UPDATE else Status.UP_TO_DATE,
                BuildConfig.VERSION_NAME, m.versionName, null, null,
                url(m.asset), m.sha256, m.size,
                availableVersionCode = m.versionCode,
            )
            items += it.copy(downloaded = cachedApk(ctx, it) != null)
        }

        // 2) MicroG-RE straight from its own GitHub releases
        runCatching {
            val mg = latest(MICROG_REPO)
            val asset = mg.assets.firstOrNull { Regex("^microg-[\\d.]+-icon-arm64-v8a\\.apk$").matches(it.name) }
                ?: mg.assets.firstOrNull { Regex("^microg-[\\d.]+\\.apk$").matches(it.name) }
                ?: mg.assets.first { it.name.endsWith(".apk") }
            val inst = installed(ctx, MICROG_PKG)
            val saved = savedPatches(ctx, "microg")
            val it = Item(
                "microg", "MicroG-RE", Kind.MICROG, MICROG_PKG,
                when {
                    inst == null -> Status.NOT_INSTALLED
                    saved != mg.tag_name -> Status.UPDATE
                    else -> Status.UP_TO_DATE
                },
                inst?.first, mg.tag_name, null, null, asset.browser_download_url, null, asset.size,
            )
            items += it.copy(downloaded = cachedApk(ctx, it) != null)
        }

        // 3) patched apps (all signed with our key; an installed app with another signature is the original)
        val mine = certs(ctx, ctx.packageName)
        for (a in doc.apps) {
            val inst = installed(ctx, a.`package`)
            val other = inst != null && mine != null && certs(ctx, a.`package`)?.let { it != mine } == true
            val savedP = savedPatches(ctx, a.id)
            val appNewer = inst != null && (if (a.appVersionCode > 0) a.appVersionCode > inst.second else newer(a.appVersion, inst.first))
            val patchNewer = inst != null && (savedP == null || newer(a.patchesVersion, savedP))
            val it = Item(
                a.id, a.name, Kind.APP, a.`package`,
                when {
                    inst == null -> Status.NOT_INSTALLED
                    other -> Status.CONFLICT                  // original app present: mod cannot be installed over it
                    appNewer || patchNewer -> Status.UPDATE   // either one rising triggers the prompt
                    else -> Status.UP_TO_DATE
                },
                inst?.first, a.appVersion, savedP, a.patchesVersion, url(a.asset), a.sha256, a.size,
                patchesRepo = a.patchesRepo,
                availableVersionCode = a.appVersionCode,
                encrypted = a.encrypted,
            )
            items += it.copy(downloaded = cachedApk(ctx, it) != null)
        }
        items
    }

    // ---- download (resumable + verified + persistent cache) ----
    suspend fun download(
        ctx: Context,
        item: Item,
        forceRedownload: Boolean = false,
        onProgress: (Float, Long, ProgressStage) -> Unit,
    ): File = withContext(Dispatchers.IO) {
        if (forceRedownload) {
            deleteCachedApk(ctx, item)
        } else {
            // Reuse verified cached APK without redownloading.
            cachedApk(ctx, item)?.let {
                onProgress(1f, 0L, ProgressStage.DOWNLOADING)
                return@withContext it
            }
        }

        val dir = cacheDir(ctx)
        val out = apkFile(ctx, item)
        val part = partFile(ctx, item)
        val encPart = File(dir, "${out.name}.enc.part")
        val prefix = "${safeName(item.id)}-"
        // Drop older versions for this app id, keeping only the current target apk/part.
        dir.listFiles()?.filter {
            it.name.startsWith(prefix) && it.name != out.name && it.name != part.name && it.name != encPart.name
        }?.forEach { it.delete() }

        var precomputedSha256: String? = null
        if (item.encrypted) {
            downloadToPart(item, encPart, allowRetry416 = true) { p, bps ->
                onProgress(p, bps, ProgressStage.DOWNLOADING)
            }
            val decSha = runCatching {
                decryptAsset(ctx, encPart, part) { p ->
                    onProgress(p, 0L, ProgressStage.DECRYPTING)
                }
            }.getOrElse { e ->
                encPart.delete()
                part.delete()
                error(tr("Decryption failed: ${e.message}", "Giải mã tệp thất bại: ${e.message}"))
            }
            encPart.delete()
            precomputedSha256 = decSha
        } else {
            downloadToPart(item, part, allowRetry416 = true) { p, bps ->
                onProgress(p, bps, ProgressStage.DOWNLOADING)
            }
        }

        if (!isValidApk(ctx, part, item, precomputedSha256 = precomputedSha256)) {
            part.delete()
            error(tr("Downloaded APK is corrupted", "Tệp APK tải về bị hỏng"))
        }

        if (out.exists()) out.delete()
        if (!part.renameTo(out)) {
            part.copyTo(out, overwrite = true)
            part.delete()
        }
        onProgress(1f, 0L, ProgressStage.DOWNLOADING)
        out
    }

    private fun downloadToPart(item: Item, part: File, allowRetry416: Boolean, onProgress: (Float, Long) -> Unit) {
        val existing = if (part.exists() && part.length() > 0L) part.length() else 0L
        val reqBuilder = Request.Builder().url(item.url).header("User-Agent", UA)
        if (existing > 0L) {
            reqBuilder.header("Range", "bytes=$existing-")
        }
        http.newCall(reqBuilder.build()).execute().use { r ->
            if (r.code == 416) {
                if (allowRetry416) {
                    part.delete()
                    downloadToPart(item, part, allowRetry416 = false, onProgress = onProgress)
                    return
                }
                error("HTTP 416")
            }
            check(r.isSuccessful) { "HTTP ${r.code}" }
            val body = r.body ?: error("Empty response body")
            val append = r.code == 206 && existing > 0L
            val startBytes = if (append) existing else 0L
            val remLen = body.contentLength()
            val total = when {
                append && remLen > 0L -> startBytes + remLen
                remLen > 0L -> remLen
                else -> item.size
            }
            if (total > 0L && startBytes > 0L) {
                onProgress((startBytes.toFloat() / total).coerceIn(0f, 1f), 0L)
            }
            body.byteStream().use { input ->
                FileOutputStream(part, append).use { output ->
                    val buf = ByteArray(64 * 1024)
                    var done = startBytes
                    var winStart = android.os.SystemClock.elapsedRealtime()
                    var winBytes = 0L
                    var speedBps = 0L
                    while (true) {
                        val n = input.read(buf)
                        if (n < 0) break
                        output.write(buf, 0, n)
                        done += n
                        winBytes += n
                        val now = android.os.SystemClock.elapsedRealtime()
                        val elapsed = now - winStart
                        if (elapsed >= 250L) {
                            val instBps = (winBytes * 1000L) / elapsed
                            speedBps = if (speedBps == 0L) instBps else (speedBps * 7L + instBps * 3L) / 10L
                            winStart = now
                            winBytes = 0L
                        }
                        if (total > 0L) {
                            onProgress((done.toFloat() / total).coerceIn(0f, 1f), speedBps)
                        }
                    }
                    output.flush()
                }
            }
        }
    }
}
