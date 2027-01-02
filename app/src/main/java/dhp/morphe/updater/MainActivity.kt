@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dhp.morphe.updater

import android.app.Activity
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Chat
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Extension
import androidx.compose.material.icons.filled.Forum
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Movie
import androidx.compose.material.icons.filled.MusicNote
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PhotoCamera
import androidx.compose.material.icons.filled.PhotoLibrary
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.SwapHoriz
import androidx.compose.material.icons.outlined.Verified
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Badge
import androidx.compose.material3.BadgedBox
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        Lang.load(this)
        ThemeMode.load(this)
        setContent {
            val systemDark = isSystemInDarkTheme()
            val dark = when (ThemeMode.current) {
                AppThemeMode.SYSTEM -> systemDark
                AppThemeMode.LIGHT -> false
                AppThemeMode.DARK -> true
            }
            LaunchedEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(android.graphics.Color.TRANSPARENT, android.graphics.Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
            }
            val scheme = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) {
                darkColorScheme(
                    primary = Color(0xFFA8C7FA),
                    onPrimary = Color(0xFF062E6F),
                    primaryContainer = Color(0xFF0842A0),
                    onPrimaryContainer = Color(0xFFD3E3FD),
                    secondary = Color(0xFFBBC7DB),
                    onSecondary = Color(0xFF253140),
                    secondaryContainer = Color(0xFF3B4858),
                    onSecondaryContainer = Color(0xFFD7E3F7),
                    tertiary = Color(0xFF9ECAFF),
                    onTertiary = Color(0xFF003258),
                    tertiaryContainer = Color(0xFF00497D),
                    onTertiaryContainer = Color(0xFFD1E4FF),
                    background = Color(0xFF101318),
                    onBackground = Color(0xFFE0E2EC),
                    surface = Color(0xFF101318),
                    onSurface = Color(0xFFE0E2EC),
                    surfaceVariant = Color(0xFF43474E),
                    onSurfaceVariant = Color(0xFFC3C6CF),
                    surfaceContainerLowest = Color(0xFF0B0E13),
                    surfaceContainerLow = Color(0xFF181C22),
                    surfaceContainer = Color(0xFF1C2026),
                    surfaceContainerHigh = Color(0xFF272A31),
                    surfaceContainerHighest = Color(0xFF32353C),
                    outline = Color(0xFF8D9199),
                    outlineVariant = Color(0xFF43474E),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF1B6EF3),
                    onPrimary = Color(0xFFFFFFFF),
                    primaryContainer = Color(0xFFD6E3FF),
                    onPrimaryContainer = Color(0xFF001B3E),
                    secondary = Color(0xFF545F71),
                    onSecondary = Color(0xFFFFFFFF),
                    secondaryContainer = Color(0xFFD8E3F8),
                    onSecondaryContainer = Color(0xFF111C2B),
                    tertiary = Color(0xFF0061A4),
                    onTertiary = Color(0xFFFFFFFF),
                    tertiaryContainer = Color(0xFFD1E4FF),
                    onTertiaryContainer = Color(0xFF001D36),
                    background = Color(0xFFF8F9FF),
                    onBackground = Color(0xFF191C20),
                    surface = Color(0xFFF8F9FF),
                    onSurface = Color(0xFF191C20),
                    surfaceVariant = Color(0xFFE0E2EC),
                    onSurfaceVariant = Color(0xFF43474E),
                    surfaceContainerLowest = Color(0xFFFFFFFF),
                    surfaceContainerLow = Color(0xFFF2F3FA),
                    surfaceContainer = Color(0xFFECEEF4),
                    surfaceContainerHigh = Color(0xFFE6E8EE),
                    surfaceContainerHighest = Color(0xFFE0E2E9),
                    outline = Color(0xFF74777F),
                    outlineVariant = Color(0xFFC3C6CF),
                )
            }
            MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                    UpdaterScreen()
                }
            }
        }
    }
}

private enum class MainTab { INSTALLED, AVAILABLE, ORIGINAL, ALL, SETTINGS }

private fun repoUrl(repo: String): String {
    val r = repo.trim().trimEnd('/')
    if (r.startsWith("http://") || r.startsWith("https://")) return r
    val first = r.substringBefore('/')
    return if ('.' in first) "https://$r" else "https://github.com/$r"
}

private fun repoLabel(repo: String): String =
    repo.trim().removePrefix("https://").removePrefix("http://").trimEnd('/')

private fun formatSize(bytes: Long): String {
    if (bytes <= 0L) return ""
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) String.format(Locale.US, "%.1f MB", mb)
    else String.format(Locale.US, "%.0f KB", bytes / 1024.0)
}

@Composable
private fun tabTitle(tab: MainTab): String = when (tab) {
    MainTab.INSTALLED -> tr("App Updater", "Trình cập nhật")
    MainTab.AVAILABLE -> tr("Available", "Chưa cài đặt")
    MainTab.ORIGINAL -> tr("Original apps", "Ứng dụng gốc")
    MainTab.ALL -> tr("All apps", "Tất cả ứng dụng")
    MainTab.SETTINGS -> tr("Settings", "Cài đặt")
}

@Composable
private fun tabLabel(tab: MainTab): String = when (tab) {
    MainTab.INSTALLED -> tr("Installed", "Đã cài")
    MainTab.AVAILABLE -> tr("Available", "Chưa cài")
    MainTab.ORIGINAL -> tr("Original", "Bản gốc")
    MainTab.ALL -> tr("All", "Tất cả")
    MainTab.SETTINGS -> tr("Settings", "Cài đặt")
}

private fun tabIcon(tab: MainTab, selected: Boolean): ImageVector = when (tab) {
    MainTab.INSTALLED -> if (selected) Icons.Filled.Verified else Icons.Outlined.Verified
    MainTab.AVAILABLE -> if (selected) Icons.Filled.Explore else Icons.Outlined.Explore
    MainTab.ORIGINAL -> if (selected) Icons.Filled.SwapHoriz else Icons.Outlined.SwapHoriz
    MainTab.ALL -> if (selected) Icons.Filled.Apps else Icons.Outlined.Apps
    MainTab.SETTINGS -> if (selected) Icons.Filled.Settings else Icons.Outlined.Settings
}

@Composable
fun UpdaterScreen(vm: UpdaterViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current
    val useRail = LocalConfiguration.current.screenWidthDp >= 600

    // Ask for "install unknown apps" once; PackageInstaller needs it.
    LaunchedEffect(Unit) {
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
        }
    }

    // Android 13+: ask once so the update progress notification can be shown.
    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { }
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    // Traditional system PackageInstaller launcher (attached to Activity -> stays persistent on screen, returns result).
    val installLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) { res ->
        vm.onInstallResult(res.resultCode)
    }
    LaunchedEffect(st.installRequest) {
        val (item, file) = st.installRequest ?: return@LaunchedEffect
        vm.clearInstallRequest()
        if (!ctx.packageManager.canRequestPackageInstalls()) {
            vm.onInstallPermissionMissing(item)
            ctx.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${ctx.packageName}")))
            return@LaunchedEffect
        }
        Toast.makeText(
            ctx,
            tr(
                "Installing ${item.name}… Please do not exit this screen",
                "Đang cài đặt ${item.name}… Vui lòng giữ nguyên màn hình",
            ),
            Toast.LENGTH_LONG,
        ).show()
        runCatching {
            installLauncher.launch(Installer.buildInstallIntent(ctx, file))
        }.onFailure {
            vm.onInstallResult(Activity.RESULT_CANCELED)
        }
    }

    // System uninstall launcher for replacing an original (differently-signed) app.
    val uninstallLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        vm.afterUninstall()
    }
    LaunchedEffect(st.uninstallRequest) {
        val req = st.uninstallRequest ?: return@LaunchedEffect
        vm.clearUninstallRequest()
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${req.pkg}")).apply {
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
        runCatching { uninstallLauncher.launch(intent) }.onFailure { vm.afterUninstall() }
    }

    // Keep AppState.foreground accurate and drain queued background downloads on resume.
    val owner = LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = LifecycleEventObserver { _, e ->
            when (e) {
                Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                Lifecycle.Event.ON_PAUSE -> AppState.foreground = false
                else -> Unit
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            AppState.foreground = false
        }
    }

    // Partition items cleanly: installed mods vs available vs original (non-mod signature).
    val installedUpdates = remember(st.items) {
        st.items
            .filter { it.status == Status.UPDATE }
            .sortedWith(compareBy({ if (it.kind == Kind.MANAGER) 0 else 1 }, { it.name.lowercase() }))
    }
    val installedUpToDate = remember(st.items) {
        st.items
            .filter { it.status == Status.UP_TO_DATE }
            .sortedBy { it.name.lowercase() }
    }
    val availableItems = remember(st.items) {
        st.items
            .filter { it.status == Status.NOT_INSTALLED }
            .sortedBy { it.name.lowercase() }
    }
    val originalItems = remember(st.items) {
        st.items
            .filter { it.status == Status.CONFLICT }
            .sortedBy { it.name.lowercase() }
    }
    val allItems = remember(st.items) {
        st.items.sortedWith(
            compareBy(
                {
                    when {
                        it.kind == Kind.MANAGER && it.status == Status.UPDATE -> 0
                        it.status == Status.UPDATE -> 1
                        it.status == Status.CONFLICT -> 2
                        it.status == Status.UP_TO_DATE -> 3
                        it.status == Status.NOT_INSTALLED -> 4
                        else -> 5
                    }
                },
                { it.name.lowercase() },
            ),
        )
    }

    val pending = remember(installedUpdates) {
        installedUpdates.count { it.kind != Kind.MANAGER }
    }
    val updatesCount = installedUpdates.size
    val modsCount = installedUpdates.size + installedUpToDate.size
    val originalCount = originalItems.size

    var currentTab by rememberSaveable { mutableStateOf(MainTab.INSTALLED) }

    // Pressing Back on secondary tabs returns to the primary Installed tab.
    BackHandler(enabled = currentTab != MainTab.INSTALLED) {
        currentTab = MainTab.INSTALLED
    }

    // ---- Confirmation & prompt dialogs ----
    st.conflict?.let { c ->
        AlertDialog(
            onDismissRequest = vm::dismissConflict,
            icon = {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(tr("Mod not installed", "Không thể cài đè bản gốc")) },
            text = {
                Text(
                    tr(
                        "${c.name} was not installed because the original app (different signature) is already installed. " +
                            "Android will not replace it in place.\n\n" +
                            "Uninstall the original app first, then install the mod.\n\n" +
                            "Warning: this will erase that app's local data.",
                        "Không thể cài ${c.name} vì máy đang có ứng dụng gốc (khác chữ ký). " +
                            "Android không cho phép cài đè trực tiếp.\n\n" +
                            "Bạn cần gỡ bản gốc trước rồi mới cài bản mod.\n\n" +
                            "Lưu ý: Gỡ ứng dụng gốc sẽ xóa toàn bộ dữ liệu của ứng dụng đó.",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.replaceOriginal(c) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(tr("Uninstall & install", "Gỡ & cài mod"))
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissConflict) { Text(tr("Cancel", "Hủy")) }
            },
        )
    }

    st.uninstallConfirm?.let { u ->
        AlertDialog(
            onDismissRequest = vm::dismissUninstallConfirm,
            icon = {
                Icon(
                    Icons.Filled.DeleteOutline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(tr("Uninstall ${u.name}?", "Gỡ cài đặt ${u.name}?")) },
            text = {
                Text(
                    tr(
                        "This will remove ${u.name} (${u.pkg}) and its app data from your device.",
                        "Thao tác này sẽ gỡ ${u.name} (${u.pkg}) và xóa toàn bộ dữ liệu của ứng dụng khỏi máy.",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.confirmUninstall(u) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(tr("Uninstall", "Gỡ cài đặt"))
                }
            },
            dismissButton = {
                TextButton(onClick = vm::dismissUninstallConfirm) { Text(tr("Cancel", "Hủy")) }
            },
        )
    }

    st.microgPrompt?.let { m ->
        AlertDialog(
            onDismissRequest = vm::dismissMicrogPrompt,
            icon = {
                Icon(
                    Icons.Filled.Shield,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = { Text(tr("MicroG-RE required", "Cần cài MicroG-RE")) },
            text = {
                Text(
                    tr(
                        "${m.name} requires MicroG-RE (GmsCore) to run and sign in.\n\n" +
                            "Install MicroG-RE first, or continue installing ${m.name} anyway.",
                        "${m.name} cần MicroG-RE (GmsCore) để hoạt động và đăng nhập.\n\n" +
                            "Hãy cài MicroG-RE trước, hoặc tiếp tục cài ${m.name} ngay.",
                    ),
                )
            },
            confirmButton = {
                Button(onClick = vm::installMicrogFromPrompt) {
                    Text(tr("Install MicroG-RE", "Cài MicroG-RE"))
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.continueWithoutMicrog(m) }) {
                    Text(tr("Install anyway", "Vẫn cài"))
                }
            },
        )
    }

    st.oldMicrogPrompt?.let { m ->
        AlertDialog(
            onDismissRequest = vm::dismissOldMicrogPrompt,
            icon = {
                Icon(
                    Icons.Filled.Warning,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.error,
                )
            },
            title = { Text(tr("Old MicroG detected", "Phát hiện MicroG bản cũ")) },
            text = {
                Text(
                    tr(
                        "You still have the old MicroG (app.revanced.android.gms) installed. " +
                            "Morphe migrated to a new package (app.morphe.android.gms).\n\n" +
                            "Uninstall the old MicroG before installing the new one to avoid conflicts.",
                        "Máy bạn vẫn đang cài MicroG bản cũ (app.revanced.android.gms), " +
                            "trong khi Morphe đã chuyển sang gói mới (app.morphe.android.gms).\n\n" +
                            "Hãy gỡ bản cũ trước khi cài bản mới để tránh xung đột.",
                    ),
                )
            },
            confirmButton = {
                Button(
                    onClick = { vm.uninstallOldMicrogAndInstall(m) },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text(tr("Uninstall old & install", "Gỡ bản cũ & cài mới"))
                }
            },
            dismissButton = {
                TextButton(onClick = { vm.continueInstallNewMicrog(m) }) {
                    Text(tr("Install anyway", "Vẫn cài"))
                }
            },
        )
    }

    val scrollBehavior = TopAppBarDefaults.exitUntilCollapsedScrollBehavior()
    val settingsUi = remember(st.mode, st.priv, st.autoUpdate, st.autoUpdateOnStart) {
        SettingsUi(st.mode, st.priv, st.autoUpdate, st.autoUpdateOnStart)
    }

    val mainContent: @Composable () -> Unit = {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                LargeTopAppBar(
                    title = {
                        Text(
                            tabTitle(currentTab),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        if (currentTab != MainTab.SETTINGS) {
                            FilledTonalIconButton(
                                onClick = vm::refresh,
                                modifier = Modifier.padding(end = 8.dp),
                            ) {
                                val spin = rememberInfiniteTransition(label = "spin")
                                val angle by spin.animateFloat(
                                    0f,
                                    360f,
                                    infiniteRepeatable(tween(900, easing = LinearEasing)),
                                    label = "angle",
                                )
                                Icon(
                                    Icons.Filled.Refresh,
                                    tr("Refresh", "Làm mới"),
                                    Modifier.rotate(if (st.loading) angle else 0f),
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
            bottomBar = {
                if (!useRail) {
                    NavigationBar(containerColor = MaterialTheme.colorScheme.surfaceContainer) {
                        MainTab.entries.forEach { tab ->
                            val selected = currentTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { currentTab = tab },
                                icon = {
                                    TabIconWithBadge(
                                        tab = tab,
                                        selected = selected,
                                        updatesCount = updatesCount,
                                        originalCount = originalCount,
                                    )
                                },
                                label = {
                                    Text(
                                        tabLabel(tab),
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                },
                            )
                        }
                    }
                }
            },
            floatingActionButton = {
                if (currentTab == MainTab.INSTALLED && pending > 0) {
                    ExtendedFloatingActionButton(
                        onClick = vm::updateAll,
                        icon = { Icon(Icons.Filled.SystemUpdate, null) },
                        text = { Text(tr("Update all ($pending)", "Cập nhật tất cả ($pending)")) },
                        containerColor = MaterialTheme.colorScheme.primary,
                        contentColor = MaterialTheme.colorScheme.onPrimary,
                    )
                }
            },
        ) { pad ->
            Crossfade(
                targetState = currentTab,
                modifier = Modifier.padding(pad).fillMaxSize(),
                label = "tab_crossfade",
            ) { tab ->
                if (tab == MainTab.SETTINGS) {
                    SettingsTabContent(settingsUi, vm)
                } else {
                    PullToRefreshBox(
                        isRefreshing = st.loading && st.items.isNotEmpty(),
                        onRefresh = vm::refresh,
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        if (st.loading && st.items.isEmpty()) {
                            Column(
                                Modifier.align(Alignment.Center),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                LoadingIndicator(Modifier.size(64.dp))
                                Text(
                                    tr("Checking latest releases…", "Đang kiểm tra bản mới…"),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        } else {
                            when (tab) {
                                MainTab.INSTALLED -> InstalledTabContent(
                                    loading = st.loading,
                                    error = st.error,
                                    installingNotice = st.installingNotice,
                                    note = st.note,
                                    updates = installedUpdates,
                                    upToDate = installedUpToDate,
                                    pendingCount = pending,
                                    modsCount = modsCount,
                                    originalCount = originalCount,
                                    onAction = vm::update,
                                    onUninstall = vm::requestUninstall,
                                    onGoToAvailable = { currentTab = MainTab.AVAILABLE },
                                    onGoToOriginal = { currentTab = MainTab.ORIGINAL },
                                )
                                MainTab.AVAILABLE -> AvailableTabContent(
                                    loading = st.loading,
                                    error = st.error,
                                    installingNotice = st.installingNotice,
                                    note = st.note,
                                    items = availableItems,
                                    onAction = vm::update,
                                    onUninstall = vm::requestUninstall,
                                )
                                MainTab.ORIGINAL -> OriginalTabContent(
                                    loading = st.loading,
                                    error = st.error,
                                    installingNotice = st.installingNotice,
                                    note = st.note,
                                    items = originalItems,
                                    onAction = vm::update,
                                    onUninstall = vm::requestUninstall,
                                )
                                MainTab.ALL -> AllTabContent(
                                    loading = st.loading,
                                    error = st.error,
                                    installingNotice = st.installingNotice,
                                    note = st.note,
                                    items = allItems,
                                    onAction = vm::update,
                                    onUninstall = vm::requestUninstall,
                                )
                                MainTab.SETTINGS -> Unit
                            }
                        }
                    }
                }
            }
        }
    }

    if (useRail) {
        Row(Modifier.fillMaxSize()) {
            NavigationRail(
                containerColor = MaterialTheme.colorScheme.surfaceContainer,
                modifier = Modifier.fillMaxHeight(),
            ) {
                Spacer(Modifier.weight(1f))
                MainTab.entries.forEach { tab ->
                    val selected = currentTab == tab
                    NavigationRailItem(
                        selected = selected,
                        onClick = { currentTab = tab },
                        icon = {
                            TabIconWithBadge(
                                tab = tab,
                                selected = selected,
                                updatesCount = updatesCount,
                                originalCount = originalCount,
                            )
                        },
                        label = { Text(tabLabel(tab), maxLines = 1) },
                    )
                }
                Spacer(Modifier.weight(1f))
            }
            Box(Modifier.weight(1f).fillMaxHeight()) {
                mainContent()
            }
        }
    } else {
        mainContent()
    }
}

@Composable
private fun TabIconWithBadge(
    tab: MainTab,
    selected: Boolean,
    updatesCount: Int,
    originalCount: Int,
) {
    val icon = tabIcon(tab, selected)
    when {
        tab == MainTab.INSTALLED && updatesCount > 0 -> {
            BadgedBox(
                badge = {
                    Badge { Text(updatesCount.toString()) }
                },
            ) {
                Icon(icon, contentDescription = null)
            }
        }
        tab == MainTab.ORIGINAL && originalCount > 0 -> {
            BadgedBox(
                badge = {
                    Badge(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ) {
                        Text(originalCount.toString())
                    }
                },
            ) {
                Icon(icon, contentDescription = null)
            }
        }
        else -> Icon(icon, contentDescription = null)
    }
}

@Composable
private fun StatusBanners(
    error: String?,
    installingNotice: String?,
    note: String?,
) {
    error?.let { err ->
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.errorContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.ErrorOutline, null, tint = MaterialTheme.colorScheme.onErrorContainer)
                Text(
                    err,
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
    installingNotice?.let { notice ->
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.tertiaryContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.SystemUpdate, null, tint = MaterialTheme.colorScheme.onTertiaryContainer)
                Text(
                    notice,
                    color = MaterialTheme.colorScheme.onTertiaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
    note?.let { msg ->
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = MaterialTheme.colorScheme.secondaryContainer,
        ) {
            Row(
                Modifier.fillMaxWidth().padding(14.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Icon(Icons.Filled.Info, null, tint = MaterialTheme.colorScheme.onSecondaryContainer)
                Text(
                    msg,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(title: String, count: Int, highlight: Boolean = false) {
    Row(
        Modifier.fillMaxWidth().padding(top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            Modifier
                .width(4.dp)
                .height(16.dp)
                .clip(CircleShape)
                .background(
                    if (highlight) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                ),
        )
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = if (highlight) MaterialTheme.colorScheme.onSurface
            else MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Surface(
            shape = CircleShape,
            color = if (highlight) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerHighest,
        ) {
            Text(
                count.toString(),
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = if (highlight) MaterialTheme.colorScheme.onPrimaryContainer
                else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun EmptyStateCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Column(
        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.32f),
            modifier = Modifier.size(84.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(60.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.size(28.dp),
                        )
                    }
                }
            }
        }
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Text(
            subtitle,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        if (actionLabel != null && onAction != null) {
            FilledTonalButton(
                onClick = onAction,
                shape = CircleShape,
                modifier = Modifier.padding(top = 4.dp),
            ) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
private fun InstalledTabContent(
    loading: Boolean,
    error: String?,
    installingNotice: String?,
    note: String?,
    updates: List<Item>,
    upToDate: List<Item>,
    pendingCount: Int,
    modsCount: Int,
    originalCount: Int,
    onAction: (Item) -> Unit,
    onUninstall: (Item) -> Unit,
    onGoToAvailable: () -> Unit,
    onGoToOriginal: () -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().alpha(if (loading) 0.72f else 1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "hero") {
            SummaryBanner(
                updates = pendingCount,
                mods = modsCount,
                original = originalCount,
                onTapOriginal = if (originalCount > 0) onGoToOriginal else null,
            )
        }

        if (error != null || installingNotice != null || note != null) {
            item(key = "banners") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusBanners(error, installingNotice, note)
                }
            }
        }

        if (updates.isEmpty() && upToDate.isEmpty()) {
            item(key = "empty_installed") {
                EmptyStateCard(
                    icon = Icons.Outlined.Verified,
                    title = tr("No mods installed yet", "Chưa có bản mod nào"),
                    subtitle = tr(
                        "Browse the Available tab to install patched apps.",
                        "Mở tab Chưa cài để tải và cài đặt các bản mod.",
                    ),
                    actionLabel = tr("Browse available", "Xem ứng dụng"),
                    onAction = onGoToAvailable,
                )
            }
        } else {
            if (updates.isNotEmpty()) {
                item(key = "hdr_updates") {
                    SectionHeader(tr("Updates available", "Có bản cập nhật"), updates.size, highlight = true)
                }
                items(updates, key = { it.id }) { item ->
                    ItemCard(
                        item = item,
                        onAction = { onAction(item) },
                        onUninstall = { onUninstall(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
            if (upToDate.isNotEmpty()) {
                item(key = "hdr_uptodate") {
                    SectionHeader(tr("Up to date", "Đã mới nhất"), upToDate.size)
                }
                items(upToDate, key = { it.id }) { item ->
                    ItemCard(
                        item = item,
                        onAction = { onAction(item) },
                        onUninstall = { onUninstall(item) },
                        modifier = Modifier.animateItem(),
                    )
                }
            }
        }
    }
}

@Composable
private fun AvailableTabContent(
    loading: Boolean,
    error: String?,
    installingNotice: String?,
    note: String?,
    items: List<Item>,
    onAction: (Item) -> Unit,
    onUninstall: (Item) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().alpha(if (loading) 0.72f else 1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (error != null || installingNotice != null || note != null) {
            item(key = "banners") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusBanners(error, installingNotice, note)
                }
            }
        }

        if (items.isEmpty()) {
            item(key = "empty_available") {
                EmptyStateCard(
                    icon = Icons.Filled.CheckCircle,
                    title = tr("All apps are installed", "Đã cài hết ứng dụng"),
                    subtitle = tr(
                        "Every tracked app is already installed on your device or listed under Original.",
                        "Tất cả ứng dụng hiện có đều đã cài trên máy hoặc đang ở mục Bản gốc.",
                    ),
                )
            }
        } else {
            items(items, key = { it.id }) { item ->
                ItemCard(
                    item = item,
                    onAction = { onAction(item) },
                    onUninstall = { onUninstall(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun OriginalTabContent(
    loading: Boolean,
    error: String?,
    installingNotice: String?,
    note: String?,
    items: List<Item>,
    onAction: (Item) -> Unit,
    onUninstall: (Item) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().alpha(if (loading) 0.72f else 1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (items.isNotEmpty()) {
            item(key = "original_info") {
                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(
                            Icons.Filled.Info,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                        Text(
                            tr(
                                "These apps are installed with their original (non-mod) signature. Tap Replace to uninstall the original and install the mod.",
                                "Các ứng dụng dưới đây là bản gốc (khác chữ ký với bản mod). Nhấn Thay thế để gỡ bản gốc rồi cài bản mod.",
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
            }
        }

        if (error != null || installingNotice != null || note != null) {
            item(key = "banners") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusBanners(error, installingNotice, note)
                }
            }
        }

        if (items.isEmpty()) {
            item(key = "empty_original") {
                EmptyStateCard(
                    icon = Icons.Filled.CheckCircle,
                    title = tr("No original apps found", "Không có bản gốc xung đột"),
                    subtitle = tr(
                        "None of the tracked apps are currently installed with a conflicting non-mod signature.",
                        "Không phát hiện ứng dụng gốc nào trùng với danh sách bản mod.",
                    ),
                )
            }
        } else {
            items(items, key = { it.id }) { item ->
                ItemCard(
                    item = item,
                    onAction = { onAction(item) },
                    onUninstall = { onUninstall(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun AllTabContent(
    loading: Boolean,
    error: String?,
    installingNotice: String?,
    note: String?,
    items: List<Item>,
    onAction: (Item) -> Unit,
    onUninstall: (Item) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize().alpha(if (loading) 0.72f else 1f),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (error != null || installingNotice != null || note != null) {
            item(key = "banners") {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatusBanners(error, installingNotice, note)
                }
            }
        }

        if (items.isEmpty()) {
            item(key = "empty_all") {
                EmptyStateCard(
                    icon = Icons.Outlined.Apps,
                    title = tr("No apps found", "Không có ứng dụng nào"),
                    subtitle = tr(
                        "Pull down to refresh the latest release list.",
                        "Kéo xuống để làm mới danh sách bản phát hành.",
                    ),
                )
            }
        } else {
            items(items, key = { it.id }) { item ->
                ItemCard(
                    item = item,
                    onAction = { onAction(item) },
                    onUninstall = { onUninstall(item) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun SummaryBanner(
    updates: Int,
    mods: Int,
    original: Int,
    onTapOriginal: (() -> Unit)?,
) {
    val hasUpdates = updates > 0
    val cs = MaterialTheme.colorScheme
    val gradient = if (hasUpdates) {
        Brush.linearGradient(listOf(cs.primaryContainer, cs.tertiaryContainer.copy(alpha = 0.72f)))
    } else {
        Brush.linearGradient(listOf(cs.surfaceContainerHigh, cs.secondaryContainer.copy(alpha = 0.45f)))
    }
    val borderColor = if (hasUpdates) cs.primary.copy(alpha = 0.25f) else cs.outlineVariant.copy(alpha = 0.4f)
    val content = if (hasUpdates) cs.onPrimaryContainer else cs.onSurface

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, borderColor),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier
                .background(gradient)
                .padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = if (hasUpdates) cs.primary else cs.secondaryContainer,
                    modifier = Modifier.size(52.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (hasUpdates) Icons.Filled.AutoAwesome else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (hasUpdates) cs.onPrimary else cs.onSecondaryContainer,
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        if (hasUpdates) tr("$updates update(s) ready", "Có $updates bản cập nhật")
                        else tr("All mods up to date", "Đã cập nhật mới nhất"),
                        style = MaterialTheme.typography.headlineSmall,
                        fontWeight = FontWeight.Bold,
                        color = content,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        if (hasUpdates) tr("Tap Update all or update individually below.", "Nhấn Cập nhật tất cả hoặc chọn từng ứng dụng bên dưới.")
                        else tr("Showing only installed mod apps.", "Chỉ hiển thị các bản mod đã cài trên máy."),
                        style = MaterialTheme.typography.bodySmall,
                        color = content.copy(alpha = 0.8f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatChip(
                    icon = Icons.Filled.Verified,
                    label = tr("Mods", "Bản mod"),
                    value = mods.toString(),
                    highlight = hasUpdates,
                    modifier = Modifier.weight(1f),
                )
                StatChip(
                    icon = Icons.Filled.SystemUpdate,
                    label = tr("Updates", "Cập nhật"),
                    value = updates.toString(),
                    highlight = hasUpdates,
                    modifier = Modifier.weight(1f),
                )
                StatChip(
                    icon = Icons.Filled.SwapHoriz,
                    label = tr("Original", "Bản gốc"),
                    value = original.toString(),
                    highlight = hasUpdates,
                    alert = onTapOriginal != null,
                    onClick = onTapOriginal,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun StatChip(
    icon: ImageVector,
    label: String,
    value: String,
    highlight: Boolean,
    modifier: Modifier = Modifier,
    alert: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val clickableMod = if (onClick != null) {
        Modifier.clip(RoundedCornerShape(16.dp)).clickable(role = Role.Button, onClick = onClick)
    } else {
        Modifier
    }
    val bg = when {
        alert -> cs.errorContainer.copy(alpha = 0.55f)
        highlight -> cs.surface.copy(alpha = 0.62f)
        else -> cs.surfaceContainerLow
    }
    val accent = if (alert) cs.onErrorContainer else cs.primary
    val valueColor = if (alert) cs.onErrorContainer else cs.onSurface
    val labelColor = if (alert) cs.onErrorContainer.copy(alpha = 0.85f) else cs.onSurfaceVariant

    Surface(
        modifier = modifier.then(clickableMod),
        shape = RoundedCornerShape(16.dp),
        color = bg,
    ) {
        Column(
            Modifier.padding(horizontal = 11.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(16.dp))
                Text(
                    value,
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = valueColor,
                    modifier = Modifier.weight(1f),
                )
                if (onClick != null) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = labelColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun fallbackAppIcon(item: Item): ImageVector = when (item.kind) {
    Kind.MANAGER -> Icons.Filled.SystemUpdate
    Kind.MICROG -> Icons.Filled.Shield
    Kind.APP -> when (item.id) {
        "youtube" -> Icons.Filled.PlayArrow
        "spotify" -> Icons.Filled.MusicNote
        "google-photos" -> Icons.Filled.PhotoLibrary
        "tiktok", "capcut" -> Icons.Filled.Movie
        "proton-vpn" -> Icons.Filled.VpnKey
        "block-blast" -> Icons.Filled.Extension
        "facebook" -> Icons.Filled.Forum
        "messenger", "zalo" -> Icons.Filled.Chat
        "instagram", "locket" -> Icons.Filled.PhotoCamera
        else -> Icons.Filled.Apps
    }
}

@Composable
private fun AppIconBadge(item: Item) {
    val ctx = LocalContext.current
    val bitmap = remember(item.pkg, item.status) {
        runCatching {
            ctx.packageManager.getApplicationIcon(item.pkg).toBitmap(96, 96).asImageBitmap()
        }.getOrNull()
    }
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = item.name,
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(16.dp)),
        )
    } else {
        val cs = MaterialTheme.colorScheme
        val palette = listOf(
            cs.primaryContainer to cs.onPrimaryContainer,
            cs.secondaryContainer to cs.onSecondaryContainer,
            cs.tertiaryContainer to cs.onTertiaryContainer,
        )
        val (bg, fg) = when (item.kind) {
            Kind.MANAGER -> cs.primaryContainer to cs.onPrimaryContainer
            Kind.MICROG -> cs.tertiaryContainer to cs.onTertiaryContainer
            Kind.APP -> palette[(item.id.hashCode() and 0x7FFFFFFF) % palette.size]
        }
        Surface(
            shape = RoundedCornerShape(16.dp),
            color = bg,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(fallbackAppIcon(item), contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun ItemCard(item: Item, onAction: () -> Unit, onUninstall: () -> Unit, modifier: Modifier = Modifier) {
    val isUpdate = item.status == Status.UPDATE
    val isConflict = item.status == Status.CONFLICT
    val cs = MaterialTheme.colorScheme
    val containerColor = when {
        isUpdate -> cs.primaryContainer.copy(alpha = 0.55f)
        isConflict -> cs.errorContainer.copy(alpha = 0.35f)
        else -> cs.surfaceContainerLow
    }
    val borderColor = when {
        isUpdate -> cs.primary.copy(alpha = 0.35f)
        isConflict -> cs.error.copy(alpha = 0.32f)
        else -> cs.outlineVariant.copy(alpha = 0.32f)
    }

    Card(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.cardColors(containerColor = containerColor),
        border = BorderStroke(1.dp, borderColor),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            // Header row
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                AppIconBadge(item)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        item.name,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    StatusPill(item.status)
                }
                if (item.progress?.let { it < 0f } == true) {
                    LoadingIndicator(Modifier.size(36.dp))
                }
            }

            // Clean typographic metadata (no nested box container)
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                MetaRow(
                    label = tr("App", "Phiên bản"),
                    value = versionValue(item.installedApp, item.availableApp),
                    trailing = formatSize(item.size).takeIf { it.isNotEmpty() },
                )
                item.availablePatches?.let { patches ->
                    MetaRow(
                        label = tr("Patches", "Bản vá"),
                        value = versionValue(item.installedPatches, patches),
                        trailing = if (item.downloaded && item.progress == null && item.status != Status.UP_TO_DATE) {
                            tr("Ready", "Đã tải")
                        } else null,
                    )
                }
                if (item.availablePatches == null && item.downloaded && item.progress == null && item.status != Status.UP_TO_DATE) {
                    MetaRow(
                        label = tr("Cache", "Bộ nhớ đệm"),
                        value = tr("Ready to install", "Sẵn sàng cài"),
                        trailing = null,
                    )
                }
            }

            // Patch source link (supports GitHub + Codeberg)
            if (item.patchesRepo.isNotEmpty()) {
                val ctx = LocalContext.current
                val url = remember(item.patchesRepo) { repoUrl(item.patchesRepo) }
                val label = remember(item.patchesRepo) { repoLabel(item.patchesRepo) }
                Row(
                    Modifier
                        .clip(CircleShape)
                        .clickable {
                            ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                        }
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        Icons.Filled.OpenInNew,
                        contentDescription = null,
                        modifier = Modifier.size(13.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        label,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            // Active progress bar
            item.progress?.let { p ->
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (p in 0f..1f) {
                        LinearWavyProgressIndicator(progress = { p }, modifier = Modifier.fillMaxWidth())
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                if (item.stage == ProgressStage.DECRYPTING) {
                                    tr("Decrypting ${(p * 100).toInt()}%", "Đang giải mã ${(p * 100).toInt()}%")
                                } else {
                                    tr("Downloading ${(p * 100).toInt()}%", "Đang tải ${(p * 100).toInt()}%")
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val spd = if (item.stage == ProgressStage.DOWNLOADING) {
                                Repository.formatSpeed(item.speedBytesPerSec)
                            } else ""
                            if (spd.isNotEmpty()) {
                                Text(
                                    spd,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    } else {
                        Text(
                            tr("Installing…", "Đang cài đặt…"),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }

            // Action row separated by subtle divider
            val showUninstall = item.kind != Kind.MANAGER && item.status != Status.NOT_INSTALLED
            val showPrimary = item.status != Status.UP_TO_DATE
            if (item.progress == null && (showUninstall || showPrimary)) {
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (showUninstall) {
                        OutlinedButton(
                            onClick = onUninstall,
                            shape = CircleShape,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                        ) {
                            Icon(Icons.Filled.DeleteOutline, null, Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text(tr("Uninstall", "Gỡ cài đặt"), maxLines = 1)
                        }
                    }
                    if (showPrimary) {
                        val (label, icon) = when (item.status) {
                            Status.NOT_INSTALLED -> tr("Install", "Cài đặt") to Icons.Filled.Download
                            Status.CONFLICT -> tr("Replace", "Thay thế") to Icons.Filled.SwapHoriz
                            else -> if (item.downloaded) {
                                tr("Install", "Cài ngay") to Icons.Filled.Download
                            } else {
                                tr("Update", "Cập nhật") to Icons.Filled.CloudDownload
                            }
                        }
                        when {
                            isUpdate -> Button(
                                onClick = onAction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Icon(icon, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(label, maxLines = 1)
                            }
                            isConflict -> Button(
                                onClick = onAction,
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.colorScheme.error,
                                    contentColor = MaterialTheme.colorScheme.onError,
                                ),
                                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 8.dp),
                            ) {
                                Icon(icon, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(label, maxLines = 1)
                            }
                            else -> FilledTonalButton(
                                onClick = onAction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Icon(icon, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(label, maxLines = 1)
                            }
                        }
                    }
                }
            }

            // Error banner
            item.error?.let { err ->
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                ) {
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            Icons.Filled.ErrorOutline,
                            null,
                            tint = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            err,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MetaRow(label: String, value: String, trailing: String?) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.width(68.dp),
        )
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        trailing?.let {
            Text(
                it,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private data class PillStyle(
    val text: String,
    val icon: ImageVector,
    val bg: Color,
    val fg: Color,
)

@Composable
private fun StatusPill(status: Status) {
    val cs = MaterialTheme.colorScheme
    val style = when (status) {
        Status.UPDATE -> PillStyle(
            tr("Update available", "Có bản mới"),
            Icons.Filled.AutoAwesome,
            cs.primary,
            cs.onPrimary,
        )
        Status.UP_TO_DATE -> PillStyle(
            tr("Up to date", "Mới nhất"),
            Icons.Filled.CheckCircle,
            cs.secondaryContainer,
            cs.onSecondaryContainer,
        )
        Status.NOT_INSTALLED -> PillStyle(
            tr("Not installed", "Chưa cài"),
            Icons.Filled.Download,
            cs.surfaceContainerHighest,
            cs.onSurfaceVariant,
        )
        Status.CONFLICT -> PillStyle(
            tr("Original app", "Bản gốc"),
            Icons.Filled.Warning,
            cs.error,
            cs.onError,
        )
        Status.UNKNOWN -> PillStyle(
            tr("Unknown", "Không rõ"),
            Icons.Filled.Info,
            cs.surfaceContainerHighest,
            cs.onSurfaceVariant,
        )
    }
    Surface(shape = CircleShape, color = style.bg) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Icon(
                style.icon,
                contentDescription = null,
                tint = style.fg,
                modifier = Modifier.size(13.dp),
            )
            Text(
                style.text,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Medium,
                color = style.fg,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private fun versionValue(old: String?, new: String): String =
    if (old == null || old == new) new else "$old → $new"

@Immutable
data class SettingsUi(
    val mode: InstallMode,
    val priv: PrivStatus,
    val autoUpdate: Boolean,
    val autoUpdateOnStart: Boolean,
)

/** Settings tab content embedded directly inside the main Scaffold. */
@Composable
private fun SettingsTabContent(st: SettingsUi, vm: UpdaterViewModel) {
    val ctx = LocalContext.current
    val privOk = st.mode != InstallMode.NORMAL
    var cacheBytes by remember { mutableLongStateOf(Repository.cacheSizeBytes(ctx)) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "mode") {
            SettingsCard(Icons.Filled.Bolt, tr("Install mode", "Phương thức cài đặt")) {
                val modes = listOf(
                    InstallMode.NORMAL to tr("Normal", "Mặc định"),
                    InstallMode.SHIZUKU to "Shizuku",
                    InstallMode.ROOT to "Root",
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    modes.forEachIndexed { i, (m, label) ->
                        SegmentedButton(
                            selected = st.mode == m,
                            onClick = { vm.setMode(m) },
                            shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
                val (statusMsg, ok) = when (st.mode) {
                    InstallMode.NORMAL -> tr("Android asks you to confirm every install.", "Android sẽ hiện hộp thoại xác nhận cho mỗi lần cài.") to true
                    InstallMode.SHIZUKU -> when {
                        !st.priv.shizukuRunning -> tr("Shizuku is not running.", "Shizuku chưa hoạt động.") to false
                        !st.priv.shizukuGranted -> tr("Running — tap Shizuku again to grant access.", "Shizuku đang chạy — nhấn lại vào Shizuku để cấp quyền.") to false
                        else -> tr("Connected: silent installs enabled.", "Đã kết nối Shizuku — hỗ trợ cài đặt tự động không cần xác nhận.") to true
                    }
                    InstallMode.ROOT ->
                        if (st.priv.rootAvailable) tr("Root granted: silent installs enabled.", "Đã cấp quyền Root — hỗ trợ cài đặt tự động không cần xác nhận.") to true
                        else tr("Root not available or not granted.", "Thiết bị chưa có Root hoặc chưa cấp quyền.") to false
                }
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (ok) MaterialTheme.colorScheme.secondaryContainer
                    else MaterialTheme.colorScheme.errorContainer,
                ) {
                    Text(
                        statusMsg,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ok) MaterialTheme.colorScheme.onSecondaryContainer
                        else MaterialTheme.colorScheme.onErrorContainer,
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                    )
                }
            }
        }

        item(key = "updates") {
            SettingsCard(Icons.Filled.Autorenew, tr("Auto updates", "Tự động cập nhật")) {
                SwitchRow(
                    Icons.Filled.Schedule,
                    tr("Background updates", "Cập nhật ngầm"),
                    tr("Checks twice a week and installs silently.", "Tự kiểm tra 2 lần mỗi tuần và âm thầm cài bản mới."),
                    st.autoUpdate,
                    privOk,
                ) { vm.setAutoUpdate(it) }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                SwitchRow(
                    Icons.Filled.RocketLaunch,
                    tr("Update on startup", "Cập nhật khi mở ứng dụng"),
                    tr("Checks and installs when this app opens.", "Tự kiểm tra và cài bản mới ngay khi mở trình cập nhật."),
                    st.autoUpdateOnStart,
                    privOk,
                ) { vm.setAutoUpdateOnStart(it) }
                if (!privOk) {
                    Text(
                        tr("Requires Shizuku or Root mode.", "Chỉ hoạt động ở chế độ Shizuku hoặc Root."),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        item(key = "theme") {
            SettingsCard(Icons.Filled.Palette, tr("Theme", "Giao diện")) {
                val themes = listOf(
                    AppThemeMode.SYSTEM to tr("System", "Hệ thống"),
                    AppThemeMode.LIGHT to tr("Light", "Sáng"),
                    AppThemeMode.DARK to tr("Dark", "Tối"),
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    themes.forEachIndexed { i, (mode, label) ->
                        SegmentedButton(
                            selected = ThemeMode.current == mode,
                            onClick = { ThemeMode.set(ctx, mode) },
                            shape = SegmentedButtonDefaults.itemShape(i, themes.size),
                        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }

        item(key = "lang") {
            SettingsCard(Icons.Filled.Language, tr("Language", "Ngôn ngữ")) {
                val langs = listOf(
                    AppLang.SYSTEM to tr("System", "Hệ thống"),
                    AppLang.ENGLISH to "English",
                    AppLang.VIETNAMESE to "Tiếng Việt",
                )
                SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                    langs.forEachIndexed { i, (l, label) ->
                        SegmentedButton(
                            selected = Lang.current == l,
                            onClick = { Lang.set(ctx, l) },
                            shape = SegmentedButtonDefaults.itemShape(i, langs.size),
                        ) { Text(label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                    }
                }
            }
        }

        item(key = "storage") {
            SettingsCard(Icons.Filled.Storage, tr("Storage & cache", "Bộ nhớ đệm")) {
                Row(
                    Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            tr("Downloaded APKs", "Tệp APK đã tải"),
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            if (cacheBytes > 0L) formatSize(cacheBytes)
                            else tr("Empty (0 KB)", "Trống (0 KB)"),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    FilledTonalButton(
                        onClick = {
                            Repository.clearCache(ctx)
                            cacheBytes = Repository.cacheSizeBytes(ctx)
                        },
                        enabled = cacheBytes > 0L,
                        shape = CircleShape,
                    ) {
                        Icon(Icons.Filled.DeleteOutline, null, Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(tr("Clear cache", "Xóa bộ nhớ đệm"))
                    }
                }
            }
        }

        item(key = "about") {
            SettingsCard(Icons.Filled.Info, tr("About", "Giới thiệu")) {
                MetaRow(tr("Version", "Phiên bản"), BuildConfig.VERSION_NAME, "arm64-v8a")
                MetaRow(tr("Repository", "Mã nguồn"), BuildConfig.GITHUB_REPO, null)
                FilledTonalButton(
                    onClick = {
                        ctx.startActivity(
                            Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")),
                        )
                    },
                    shape = CircleShape,
                ) {
                    Icon(
                        painterResource(R.drawable.ic_github),
                        null,
                        Modifier.size(ButtonDefaults.IconSize),
                    )
                    Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                    Text(tr("Open on GitHub", "Xem trên GitHub"))
                }
                Text(
                    tr("Open source on GitHub • arm64-v8a", "Mã nguồn mở trên GitHub • arm64-v8a"),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        shape = RoundedCornerShape(24.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier.size(36.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            icon,
                            null,
                            tint = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(
    icon: ImageVector,
    title: String,
    sub: String,
    checked: Boolean,
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked && enabled, onCheckedChange = onChange, enabled = enabled)
    }
}
