package dhp.morphe.updater

import android.content.Context
import android.content.Intent
import android.content.pm.PackageInstaller
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.FileProvider
import java.io.File

object Installer {
    /**
     * Builds the traditional Android PackageInstaller intent using FileProvider.
     * Deliberately omits FLAG_ACTIVITY_NEW_TASK so that launching via
     * ActivityResultContracts.StartActivityForResult keeps the dialog attached to MainActivity,
     * persistent on screen (does not auto-hide), and returns a result when finished/canceled.
     */
    fun buildInstallIntent(ctx: Context, apk: File): Intent {
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", apk)
        return Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
    }

    /** Installs [apk] silently via Shizuku/Root. Callback receives (success, message, statusCode). */
    fun installPrivileged(mode: InstallMode, apk: File, onDone: (Boolean, String?, Int) -> Unit) {
        Thread {
            val usable = runCatching { Privileged.usable(mode) }.getOrDefault(false)
            if (!usable) {
                onDone(false, "unavailable", -1)
                return@Thread
            }
            val err = runCatching { Privileged.install(mode, apk) }.getOrElse { it.message ?: "failed" }
            when {
                err == null -> {
                    onDone(true, null, 0)
                }
                "INSTALL_FAILED_UPDATE_INCOMPATIBLE" in err || "signatures" in err.lowercase() -> {
                    onDone(false, err, PackageInstaller.STATUS_FAILURE_INCOMPATIBLE)
                }
                else -> {
                    onDone(false, err, PackageInstaller.STATUS_FAILURE)
                }
            }
        }.start()
    }

    /**
     * Checks whether the target [item]'s available version is now installed on the device.
     * Used after the traditional installer returns to accurately verify success vs cancel/failure,
     * even on OEM ROMs that don't always return RESULT_OK.
     */
    @Suppress("DEPRECATION")
    fun isInstalledVersion(ctx: Context, item: Item, preUpdateTime: Long = 0L): Boolean {
        val info = try {
            ctx.packageManager.getPackageInfo(item.pkg, 0)
        } catch (_: PackageManager.NameNotFoundException) {
            return false
        }
        val instName = info.versionName ?: ""
        val instCode = if (Build.VERSION.SDK_INT >= 28) info.longVersionCode else info.versionCode.toLong()

        // If the package timestamp didn't change and it was already installed before, the installer didn't commit an update.
        if (preUpdateTime > 0L && info.lastUpdateTime > preUpdateTime) {
            return true
        }

        if (item.kind == Kind.MANAGER) {
            return instName == item.availableApp ||
                (instName.isNotEmpty() && !Repository.newer(item.availableApp, instName))
        }

        if (item.kind == Kind.APP) {
            val mine = Repository.certs(ctx, ctx.packageName)
            val theirs = Repository.certs(ctx, item.pkg)
            if (mine != null && theirs != null && mine != theirs) {
                return false
            }
        }

        if (item.kind == Kind.MICROG) {
            val cleanAvail = item.availableApp.trimStart('v', 'V')
            val cleanInst = instName.trimStart('v', 'V')
            if (preUpdateTime > 0L && cleanInst == cleanAvail) {
                return info.lastUpdateTime > preUpdateTime
            }
            return cleanInst.isNotEmpty() && (cleanInst == cleanAvail || !Repository.newer(cleanAvail, cleanInst))
        }

        // For patch-only updates (same app version already installed), require lastUpdateTime to have increased.
        if (preUpdateTime > 0L && item.installedApp == item.availableApp && item.availablePatches != item.installedPatches) {
            return info.lastUpdateTime > preUpdateTime
        }

        if (item.availableVersionCode > 0) {
            return instCode >= item.availableVersionCode
        }
        return instName == item.availableApp || (instName.isNotEmpty() && !Repository.newer(item.availableApp, instName))
    }

    /** Returns the current lastUpdateTime of [pkg], or 0 if not installed. */
    fun lastUpdateTime(ctx: Context, pkg: String): Long = try {
        ctx.packageManager.getPackageInfo(pkg, 0).lastUpdateTime
    } catch (_: PackageManager.NameNotFoundException) {
        0L
    }
}
