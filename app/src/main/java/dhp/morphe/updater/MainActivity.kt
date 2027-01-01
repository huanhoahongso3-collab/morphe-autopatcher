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
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Apps
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.SwapHoriz
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExperimentalMaterial3ExpressiveApi
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LargeTopAppBar
import androidx.compose.material3.LinearWavyProgressIndicator
import androidx.compose.material3.LoadingIndicator
import androidx.compose.material3.MaterialExpressiveTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MotionScheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) {
                darkColorScheme(
                    primary = Color(0xFFA8C7FA),
                    onPrimary = Color(0xFF062E6F),
                    primaryContainer = Color(0xFF0842A0),
                    onPrimaryContainer = Color(0xFFD3E3FD),
                    secondary = Color(0xFFBEC6DC),
                    surface = Color(0xFF111318),
                    surfaceContainerLow = Color(0xFF191C22),
                    surfaceContainer = Color(0xFF1D2026),
                    surfaceContainerHigh = Color(0xFF282A30),
                )
            } else {
                lightColorScheme(
                    primary = Color(0xFF1B6EF3),
                    onPrimary = Color.White,
                    primaryContainer = Color(0xFFD3E3FD),
                    onPrimaryContainer = Color(0xFF041E49),
                    surface = Color(0xFFF8F9FD),
                    surfaceContainerLow = Color(0xFFF2F4FA),
                    surfaceContainer = Color(0xFFECEFF6),
                    surfaceContainerHigh = Color(0xFFE6E9F0),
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

private enum class AppFilter { ALL, UPDATES, INSTALLED, NOT_INSTALLED }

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

private fun sortRank(item: Item): Int = when {
    item.kind == Kind.MANAGER && item.status == Status.UPDATE -> 0
    item.status == Status.UPDATE -> 1
    item.status == Status.CONFLICT -> 2
    item.status == Status.UP_TO_DATE -> 3
    item.status == Status.NOT_INSTALLED -> 4
    else -> 5
}

@Composable
fun UpdaterScreen(vm: UpdaterViewModel = viewModel()) {
    val st by vm.state.collectAsStateWithLifecycle()
    val ctx = LocalContext.current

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
                "Đang cài đặt ${item.name}… Vui lòng không thoát màn hình",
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

    val pending = st.items.count { it.status == Status.UPDATE && it.kind != Kind.MANAGER }
    val installedCount = st.items.count { it.status == Status.UP_TO_DATE || it.status == Status.UPDATE }
    val notInstalledCount = st.items.count { it.status == Status.NOT_INSTALLED }

    var filter by remember { mutableStateOf(AppFilter.ALL) }
    val visibleItems = remember(st.items, filter) {
        val filtered = when (filter) {
            AppFilter.ALL -> st.items
            AppFilter.UPDATES -> st.items.filter { it.status == Status.UPDATE || it.status == Status.CONFLICT }
            AppFilter.INSTALLED -> st.items.filter { it.status == Status.UP_TO_DATE || it.status == Status.UPDATE || it.status == Status.CONFLICT }
            AppFilter.NOT_INSTALLED -> st.items.filter { it.status == Status.NOT_INSTALLED }
        }
        filtered.sortedWith(compareBy({ sortRank(it) }, { it.name.lowercase() }))
    }

    var showSettings by remember { mutableStateOf(false) }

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
            title = { Text(tr("Mod not installed", "Bản mod chưa được cài")) },
            text = {
                Text(
                    tr(
                        "${c.name} was not installed because the original app (different signature) is already installed. " +
                            "Android will not replace it in place.\n\n" +
                            "Uninstall the original app first, then install the mod.\n\n" +
                            "Warning: this will erase that app's local data.",
                        "${c.name} chưa được cài vì ứng dụng gốc (khác chữ ký) đang có trên máy. " +
                            "Android không cho phép bản mod ghi đè trực tiếp.\n\n" +
                            "Hãy gỡ ứng dụng gốc trước rồi cài bản mod.\n\n" +
                            "Cảnh báo: thao tác này sẽ xóa dữ liệu cục bộ của ứng dụng đó.",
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
                        "Thao tác này sẽ gỡ ${u.name} (${u.pkg}) và dữ liệu ứng dụng khỏi máy của bạn.",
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
                        "${m.name} cần MicroG-RE (GmsCore) để chạy và đăng nhập.\n\n" +
                            "Hãy cài MicroG-RE trước, hoặc vẫn tiếp tục cài ${m.name}.",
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
                        "Máy bạn vẫn đang cài MicroG bản cũ (app.revanced.android.gms). " +
                            "Morphe đã chuyển sang gói mới (app.morphe.android.gms).\n\n" +
                            "Hãy gỡ MicroG bản cũ trước khi cài bản mới để tránh xung đột.",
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

    Box(Modifier.fillMaxSize()) {
        Scaffold(
            modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
            containerColor = MaterialTheme.colorScheme.surface,
            topBar = {
                LargeTopAppBar(
                    title = {
                        Text(
                            tr("App Updater", "Trình Cập Nhật"),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    },
                    actions = {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(Icons.Filled.Settings, tr("Settings", "Cài đặt"))
                        }
                        IconButton(onClick = vm::refresh) {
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
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface,
                        scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                    ),
                    scrollBehavior = scrollBehavior,
                )
            },
            floatingActionButton = {
                if (pending > 0) {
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
            PullToRefreshBox(
                isRefreshing = st.loading && st.items.isNotEmpty(),
                onRefresh = vm::refresh,
                modifier = Modifier.padding(pad).fillMaxSize(),
            ) {
                if (st.loading && st.items.isEmpty()) {
                    Column(
                        Modifier.align(Alignment.Center),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        LoadingIndicator(Modifier.size(64.dp))
                        Text(
                            tr("Checking latest releases…", "Đang kiểm tra bản phát hành mới nhất…"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .alpha(if (st.loading && st.items.isNotEmpty()) 0.72f else 1f),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 104.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        item(key = "hero") {
                            SummaryBanner(
                                pending = pending,
                                installed = installedCount,
                                available = notInstalledCount,
                                total = st.items.size,
                            )
                        }

                        st.error?.let { err ->
                            item(key = "error") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.errorContainer,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.ErrorOutline,
                                            null,
                                            tint = MaterialTheme.colorScheme.onErrorContainer,
                                        )
                                        Text(
                                            err,
                                            color = MaterialTheme.colorScheme.onErrorContainer,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }

                        st.installingNotice?.let { notice ->
                            item(key = "installing_notice") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.tertiaryContainer,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.SystemUpdate,
                                            null,
                                            tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                        Text(
                                            notice,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                        )
                                    }
                                }
                            }
                        }

                        st.note?.let { note ->
                            item(key = "note") {
                                Surface(
                                    shape = RoundedCornerShape(18.dp),
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                ) {
                                    Row(
                                        Modifier.fillMaxWidth().padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    ) {
                                        Icon(
                                            Icons.Filled.Info,
                                            null,
                                            tint = MaterialTheme.colorScheme.onSecondaryContainer,
                                        )
                                        Text(
                                            note,
                                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                                            style = MaterialTheme.typography.bodyMedium,
                                        )
                                    }
                                }
                            }
                        }

                        if (st.items.isNotEmpty()) {
                            item(key = "filters") {
                                LazyRow(
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    contentPadding = PaddingValues(vertical = 2.dp),
                                ) {
                                    val chips = listOf(
                                        AppFilter.ALL to tr("All (${st.items.size})", "Tất cả (${st.items.size})"),
                                        AppFilter.UPDATES to tr("Updates ($pending)", "Cập nhật ($pending)"),
                                        AppFilter.INSTALLED to tr("Installed ($installedCount)", "Đã cài ($installedCount)"),
                                        AppFilter.NOT_INSTALLED to tr("Available ($notInstalledCount)", "Chưa cài ($notInstalledCount)"),
                                    )
                                    items(chips, key = { it.first.name }) { (f, label) ->
                                        FilterChip(
                                            selected = filter == f,
                                            onClick = { filter = f },
                                            label = { Text(label) },
                                            shape = CircleShape,
                                        )
                                    }
                                }
                            }
                        }

                        if (visibleItems.isEmpty() && st.items.isNotEmpty()) {
                            item(key = "empty_filter") {
                                Box(
                                    Modifier.fillMaxWidth().padding(vertical = 36.dp),
                                    contentAlignment = Alignment.Center,
                                ) {
                                    Text(
                                        tr("No apps in this filter.", "Không có ứng dụng trong mục này."),
                                        style = MaterialTheme.typography.bodyLarge,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        } else {
                            items(visibleItems, key = { it.id }) { item ->
                                ItemCard(
                                    item = item,
                                    onAction = { vm.update(item) },
                                    onUninstall = { vm.requestUninstall(item) },
                                    modifier = Modifier.animateItem(),
                                )
                            }
                        }

                        item(key = "footer") {
                            Column(
                                Modifier.fillMaxWidth().padding(top = 12.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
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
                                    Text(BuildConfig.GITHUB_REPO)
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
            }
        }

        val sui = remember(st.mode, st.priv, st.autoUpdate, st.autoUpdateOnStart) {
            SettingsUi(st.mode, st.priv, st.autoUpdate, st.autoUpdateOnStart)
        }
        AnimatedVisibility(
            visible = showSettings,
            enter = slideInHorizontally { it } + fadeIn(),
            exit = slideOutHorizontally { it } + fadeOut(),
        ) {
            Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
                SettingsScreen(sui, vm) { showSettings = false }
            }
        }
    }
}

@Composable
private fun SummaryBanner(pending: Int, installed: Int, available: Int, total: Int) {
    val hasUpdates = pending > 0
    val container = if (hasUpdates) MaterialTheme.colorScheme.primaryContainer
    else MaterialTheme.colorScheme.surfaceContainerHigh
    val content = if (hasUpdates) MaterialTheme.colorScheme.onPrimaryContainer
    else MaterialTheme.colorScheme.onSurface

    Surface(
        shape = RoundedCornerShape(28.dp),
        color = container,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            Modifier.padding(20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = if (hasUpdates) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.size(48.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            if (hasUpdates) Icons.Filled.AutoAwesome else Icons.Filled.CheckCircle,
                            contentDescription = null,
                            tint = if (hasUpdates) MaterialTheme.colorScheme.onPrimary
                            else MaterialTheme.colorScheme.onSecondaryContainer,
                        )
                    }
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        if (hasUpdates) tr("$pending update(s) ready", "$pending bản cập nhật sẵn sàng")
                        else tr("Everything is up to date", "Tất cả đều mới nhất"),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = content,
                    )
                    Text(
                        if (hasUpdates) tr("Tap Update all or choose apps below.", "Chạm Cập nhật tất cả hoặc chọn từng ứng dụng bên dưới.")
                        else tr("Tracking $total patched apps and tools.", "Đang theo dõi $total ứng dụng và công cụ."),
                        style = MaterialTheme.typography.bodySmall,
                        color = content.copy(alpha = 0.8f),
                    )
                }
            }
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                StatChip(tr("Installed", "Đã cài"), installed.toString(), hasUpdates, Modifier.weight(1f))
                StatChip(tr("Updates", "Cập nhật"), pending.toString(), hasUpdates, Modifier.weight(1f))
                StatChip(tr("Available", "Chưa cài"), available.toString(), hasUpdates, Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun StatChip(label: String, value: String, onPrimaryContainer: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = if (onPrimaryContainer) MaterialTheme.colorScheme.surface.copy(alpha = 0.55f)
        else MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.Start,
        ) {
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Text(
                label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
        }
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
            modifier = Modifier.size(48.dp).clip(RoundedCornerShape(14.dp)),
        )
    } else {
        val (icon, bg, fg) = when (item.kind) {
            Kind.MANAGER -> Triple(
                Icons.Filled.SystemUpdate,
                MaterialTheme.colorScheme.primaryContainer,
                MaterialTheme.colorScheme.onPrimaryContainer,
            )
            Kind.MICROG -> Triple(
                Icons.Filled.Shield,
                MaterialTheme.colorScheme.tertiaryContainer,
                MaterialTheme.colorScheme.onTertiaryContainer,
            )
            Kind.APP -> Triple(
                Icons.Filled.Apps,
                MaterialTheme.colorScheme.secondaryContainer,
                MaterialTheme.colorScheme.onSecondaryContainer,
            )
        }
        Surface(
            shape = RoundedCornerShape(14.dp),
            color = bg,
            modifier = Modifier.size(48.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(24.dp))
            }
        }
    }
}

@Composable
fun ItemCard(item: Item, onAction: () -> Unit, onUninstall: () -> Unit, modifier: Modifier = Modifier) {
    val isUpdate = item.status == Status.UPDATE
    val isConflict = item.status == Status.CONFLICT
    val containerColor = when {
        isUpdate -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
        isConflict -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
        else -> MaterialTheme.colorScheme.surfaceContainerLow
    }

    ElevatedCard(
        modifier = modifier.fillMaxWidth().animateContentSize(),
        colors = CardDefaults.elevatedCardColors(containerColor = containerColor),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = if (isUpdate) 2.dp else 0.dp),
        shape = RoundedCornerShape(24.dp),
    ) {
        Column(
            Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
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

            // Version & size metadata block
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    MetaRow(
                        label = tr("App", "Ứng dụng"),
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
                            value = tr("Ready to install", "Sẵn sàng cài đặt"),
                            trailing = null,
                        )
                    }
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
                        .padding(horizontal = 4.dp, vertical = 2.dp),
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
                                tr("Downloading ${(p * 100).toInt()}%", "Đang tải ${(p * 100).toInt()}%"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            val spd = Repository.formatSpeed(item.speedBytesPerSec)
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

            // Action buttons row (keeps header row full-width so status pills never clip)
            val showUninstall = item.kind != Kind.MANAGER && item.status != Status.NOT_INSTALLED
            val showPrimary = item.status != Status.UP_TO_DATE
            if (item.progress == null && (showUninstall || showPrimary)) {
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
                            Status.NOT_INSTALLED -> tr("Install", "Cài") to Icons.Filled.Download
                            Status.CONFLICT -> tr("Replace", "Thay thế") to Icons.Filled.SwapHoriz
                            else -> if (item.downloaded) {
                                tr("Install", "Cài ngay") to Icons.Filled.Download
                            } else {
                                tr("Update", "Cập nhật") to Icons.Filled.CloudDownload
                            }
                        }
                        if (isUpdate) {
                            Button(
                                onClick = onAction,
                                shape = CircleShape,
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                            ) {
                                Icon(icon, null, Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(label, maxLines = 1)
                            }
                        } else if (isConflict) {
                            Button(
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
                        } else {
                            FilledTonalButton(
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

@Composable
private fun StatusPill(status: Status) {
    val (text, bg, fg) = when (status) {
        Status.UPDATE -> Triple(
            tr("Update available", "Có bản cập nhật"),
            MaterialTheme.colorScheme.primary,
            MaterialTheme.colorScheme.onPrimary,
        )
        Status.UP_TO_DATE -> Triple(
            tr("Up to date", "Đã mới nhất"),
            MaterialTheme.colorScheme.secondaryContainer,
            MaterialTheme.colorScheme.onSecondaryContainer,
        )
        Status.NOT_INSTALLED -> Triple(
            tr("Not installed", "Chưa cài đặt"),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Status.CONFLICT -> Triple(
            tr("Signature conflict", "Khác chữ ký (bản gốc)"),
            MaterialTheme.colorScheme.error,
            MaterialTheme.colorScheme.onError,
        )
        Status.UNKNOWN -> Triple(
            tr("Unknown", "Không rõ"),
            MaterialTheme.colorScheme.surfaceContainerHighest,
            MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
    Surface(shape = CircleShape, color = bg) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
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

/** Full settings screen with M3 Expressive grouped cards and cache management. */
@Composable
private fun SettingsScreen(st: SettingsUi, vm: UpdaterViewModel, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val privOk = st.mode != InstallMode.NORMAL
    var cacheBytes by remember { mutableLongStateOf(Repository.cacheSizeBytes(ctx)) }

    BackHandler(onBack = onBack)

    val scrollBehavior = TopAppBarDefaults.pinnedScrollBehavior()

    Scaffold(
        modifier = Modifier.nestedScroll(scrollBehavior.nestedScrollConnection),
        containerColor = MaterialTheme.colorScheme.surface,
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings", "Cài đặt"), fontWeight = FontWeight.Bold) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "Quay lại"))
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface,
                    scrolledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                ),
                scrollBehavior = scrollBehavior,
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 36.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "mode") {
                SettingsCard(Icons.Filled.Bolt, tr("Install mode", "Chế độ cài đặt")) {
                    val modes = listOf(
                        InstallMode.NORMAL to tr("Normal", "Thường"),
                        InstallMode.SHIZUKU to "Shizuku",
                        InstallMode.ROOT to "Root",
                    )
                    SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                        modes.forEachIndexed { i, (m, label) ->
                            SegmentedButton(
                                selected = st.mode == m,
                                onClick = { vm.setMode(m) },
                                shape = SegmentedButtonDefaults.itemShape(i, modes.size),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                    val (statusMsg, ok) = when (st.mode) {
                        InstallMode.NORMAL -> tr("Android asks you to confirm every install.", "Android hỏi xác nhận mỗi lần cài.") to true
                        InstallMode.SHIZUKU -> when {
                            !st.priv.shizukuRunning -> tr("Shizuku is not running.", "Shizuku chưa chạy.") to false
                            !st.priv.shizukuGranted -> tr("Running — tap Shizuku again to grant access.", "Đang chạy — chạm Shizuku lần nữa để cấp quyền.") to false
                            else -> tr("Connected: silent installs enabled.", "Đã kết nối: bật cài đặt im lặng.") to true
                        }
                        InstallMode.ROOT ->
                            if (st.priv.rootAvailable) tr("Root granted: silent installs enabled.", "Đã có root: bật cài đặt im lặng.") to true
                            else tr("Root not available or not granted.", "Không có root hoặc chưa cấp quyền.") to false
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
                        tr("Background updates", "Cập nhật nền"),
                        tr("Checks twice a week and installs silently.", "Kiểm tra 2 lần mỗi tuần và tự cài cập nhật."),
                        st.autoUpdate,
                        privOk,
                    ) { vm.setAutoUpdate(it) }
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                    SwitchRow(
                        Icons.Filled.RocketLaunch,
                        tr("Update on startup", "Cập nhật khi mở app"),
                        tr("Checks and installs when this app opens.", "Kiểm tra và cài khi mở ứng dụng này."),
                        st.autoUpdateOnStart,
                        privOk,
                    ) { vm.setAutoUpdateOnStart(it) }
                    if (!privOk) {
                        Text(
                            tr("Requires Shizuku or Root mode.", "Cần chế độ Shizuku hoặc Root."),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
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
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                }
            }

            item(key = "storage") {
                SettingsCard(Icons.Filled.Storage, tr("Storage & cache", "Bộ nhớ & bộ nhớ đệm")) {
                    Row(
                        Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                tr("Downloaded APKs", "APK đã tải"),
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
                SettingsCard(Icons.Filled.Info, tr("About", "Thông tin")) {
                    MetaRow(tr("Version", "Phiên bản"), BuildConfig.VERSION_NAME, "arm64-v8a")
                    MetaRow(tr("Repository", "Kho mã"), BuildConfig.GITHUB_REPO, null)
                }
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
