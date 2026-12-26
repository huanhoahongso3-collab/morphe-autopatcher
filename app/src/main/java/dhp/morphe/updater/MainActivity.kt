@file:OptIn(ExperimentalMaterial3ExpressiveApi::class, ExperimentalMaterial3Api::class)

package dhp.morphe.updater

import android.app.Activity
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.animateFloat
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.foundation.clickable
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.rotate
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.DownloadDone
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.RocketLaunch
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        Lang.load(this)
        setContent {
            val dark = isSystemInDarkTheme()
            val scheme = if (Build.VERSION.SDK_INT >= 31) {
                if (dark) dynamicDarkColorScheme(this) else dynamicLightColorScheme(this)
            } else if (dark) darkColorScheme() else lightColorScheme()
            MaterialExpressiveTheme(colorScheme = scheme, motionScheme = MotionScheme.expressive()) {
                Surface(Modifier.fillMaxSize()) { UpdaterScreen() }
            }
        }
    }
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
            ctx.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) notifLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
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

    // System uninstall dialog launcher (for replacing original app with different signature).
    val uninstallLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult(),
    ) {
        vm.afterUninstall()
    }
    LaunchedEffect(st.uninstallRequest) {
        val item = st.uninstallRequest ?: return@LaunchedEffect
        vm.clearUninstallRequest()
        @Suppress("DEPRECATION")
        val intent = Intent(Intent.ACTION_DELETE, Uri.parse("package:${item.pkg}")).apply {
            putExtra(Intent.EXTRA_RETURN_RESULT, true)
        }
        runCatching { uninstallLauncher.launch(intent) }.onFailure { vm.afterUninstall() }
    }

    val pending = st.items.count { it.status == Status.UPDATE && it.kind != Kind.MANAGER }

    // Keep AppState.foreground accurate and drain queued background downloads on resume.
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val obs = androidx.lifecycle.LifecycleEventObserver { _, e ->
            when (e) {
                androidx.lifecycle.Lifecycle.Event.ON_RESUME -> vm.onAppResumed()
                androidx.lifecycle.Lifecycle.Event.ON_PAUSE -> AppState.foreground = false
                else -> {}
            }
        }
        owner.lifecycle.addObserver(obs)
        onDispose {
            owner.lifecycle.removeObserver(obs)
            AppState.foreground = false
        }
    }

    var showSettings by remember { mutableStateOf(false) }
    st.conflict?.let { c ->
        AlertDialog(
            onDismissRequest = vm::dismissConflict,
            title = { Text(tr("Mod not installed", "Bản mod chưa được cài")) },
            text = {
                Text(
                    tr("${c.name} was not installed: the app on your phone is the original (signed with a different key), ", "${c.name} chưa được cài: ứng dụng trên máy là bản gốc (ký bằng khóa khác), ") +
                        tr("so Android will not let the mod replace it.\n\n", "nên Android không cho bản mod ghi đè lên.\n\n") +
                        tr("Uninstall the original app, then install the mod.\n\n", "Hãy gỡ ứng dụng gốc rồi cài bản mod.\n\n") +
                        tr("Warning: you will lose that app's data.", "Cảnh báo: bạn sẽ mất dữ liệu của ứng dụng đó."),
                )
            },
            confirmButton = {
                TextButton(onClick = { vm.replaceOriginal(c) }) { Text(tr("Uninstall original & install", "Gỡ bản gốc & cài mod")) }
            },
            dismissButton = { TextButton(onClick = vm::dismissConflict) { Text(tr("Cancel", "Hủy")) } },
        )
    }

    Box(Modifier.fillMaxSize()) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("App Updater", "Trình Cập Nhật"), style = MaterialTheme.typography.titleLarge) },
                actions = {
                    IconButton(onClick = { showSettings = true }) { Icon(Icons.Filled.Settings, "Settings") }
                    IconButton(onClick = vm::refresh) {
                        val spin = androidx.compose.animation.core.rememberInfiniteTransition(label = "spin")
                        val angle by spin.animateFloat(
                            0f, 360f,
                            androidx.compose.animation.core.infiniteRepeatable(
                                androidx.compose.animation.core.tween(900, easing = androidx.compose.animation.core.LinearEasing),
                            ),
                            label = "angle",
                        )
                        Icon(Icons.Filled.Refresh, tr("Refresh", "Làm mới"),
                            Modifier.rotate(if (st.loading) angle else 0f))
                    }
                },
            )
        },
        floatingActionButton = {
            if (pending > 0) ExtendedFloatingActionButton(
                onClick = vm::updateAll,
                icon = { Icon(Icons.Filled.SystemUpdate, null) },
                text = { Text(tr("Update all ($pending)", "Cập nhật tất cả ($pending)")) },
            )
        },
    ) { pad ->
        Column(Modifier.padding(pad).fillMaxSize()) {
            st.installingNotice?.let { notice ->
                Surface(
                    color = MaterialTheme.colorScheme.tertiaryContainer,
                    contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                    shape = MaterialTheme.shapes.large,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Icon(Icons.Filled.Warning, contentDescription = null)
                        Text(
                            notice,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            modifier = Modifier.weight(1f),
                        )
                        LoadingIndicator(Modifier.size(28.dp))
                    }
                }
            }
            PullToRefreshBox(
                isRefreshing = st.loading && st.items.isNotEmpty(),
                onRefresh = vm::refresh,
                modifier = Modifier.weight(1f).fillMaxWidth(),
            ) {
                if (st.loading && st.items.isEmpty()) LoadingIndicator(Modifier.align(Alignment.Center).size(64.dp))
                LazyColumn(
                    modifier = Modifier.alpha(if (st.loading && st.items.isNotEmpty()) 0.6f else 1f),
                    contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 96.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    st.error?.let { item { Text(it, color = MaterialTheme.colorScheme.error) } }
                    st.note?.let { item { Text(it, style = MaterialTheme.typography.bodyMedium) } }
                    items(st.items, key = { it.id }) { ItemCard(it, onAction = { vm.update(it) }, modifier = Modifier.animateItem()) }
                    item {
                        Column(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            FilledTonalButton(onClick = {
                                ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${BuildConfig.GITHUB_REPO}")))
                            }) {
                                Icon(painterResource(R.drawable.ic_github), null, Modifier.size(ButtonDefaults.IconSize))
                                Spacer(Modifier.width(ButtonDefaults.IconSpacing))
                                Text(BuildConfig.GITHUB_REPO)
                            }
                            Text(
                                tr("Open source on GitHub", "Mã nguồn mở trên GitHub"),
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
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
    androidx.compose.animation.AnimatedVisibility(
        visible = showSettings,
        enter = androidx.compose.animation.slideInHorizontally { it } + androidx.compose.animation.fadeIn(),
        exit = androidx.compose.animation.slideOutHorizontally { it } + androidx.compose.animation.fadeOut(),
    ) {
        Surface(Modifier.fillMaxSize()) { SettingsScreen(sui, vm) { showSettings = false } }
    }
    }
}

@Composable
fun ItemCard(item: Item, onAction: () -> Unit, modifier: Modifier = Modifier) {
    val update = item.status == Status.UPDATE
    ElevatedCard(
        modifier = modifier,
        colors = CardDefaults.elevatedCardColors(
            containerColor = if (update) MaterialTheme.colorScheme.primaryContainer
            else MaterialTheme.colorScheme.surfaceContainerLow,
        ),
        shape = MaterialTheme.shapes.extraLarge,
    ) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                    Text(statusText(item.status), style = MaterialTheme.typography.labelLarge)
                }
                when (val p = item.progress) {
                    null -> if (item.status != Status.UP_TO_DATE) {
                        Button(onClick = onAction) {
                            Text(
                                when {
                                    item.status == Status.CONFLICT -> tr("Replace original", "Thay bản gốc")
                                    item.downloaded -> tr("Install now", "Cài ngay")
                                    item.status == Status.NOT_INSTALLED -> tr("Install", "Cài đặt")
                                    else -> tr("Update", "Cập nhật")
                                },
                            )
                        }
                    }
                    else -> if (p < 0f) LoadingIndicator(Modifier.size(40.dp))
                }
            }
            if (item.downloaded && item.status != Status.UP_TO_DATE && item.progress == null) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(
                        Icons.Filled.DownloadDone,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        tr("Downloaded • Ready to install", "Đã tải • Sẵn sàng cài đặt"),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
            Text(versionLine(tr("App", "Ứng dụng"), item.installedApp, item.availableApp), style = MaterialTheme.typography.bodyMedium)
            item.availablePatches?.let {
                Text(versionLine(tr("Patches", "Bản vá"), item.installedPatches, it), style = MaterialTheme.typography.bodyMedium)
            }
            if (item.patchesRepo.isNotEmpty()) {
                val c = LocalContext.current
                Text(
                    tr("Patches from ${item.patchesRepo}", "Bản vá từ ${item.patchesRepo}"),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.clickable {
                        c.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/${item.patchesRepo}")))
                    },
                )
            }
            item.progress?.takeIf { it in 0f..1f }?.let { LinearWavyProgressIndicator(progress = { it }, modifier = Modifier.fillMaxWidth()) }
            item.error?.let { Text(it, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall) }
        }
    }
}

private fun statusText(s: Status) = when (s) {
    Status.NOT_INSTALLED -> tr("Not installed", "Chưa cài đặt")
    Status.UPDATE -> tr("Update available", "Có bản cập nhật")
    Status.UP_TO_DATE -> tr("Up to date", "Đã là mới nhất")
    Status.UNKNOWN -> tr("Unknown", "Không rõ")
    Status.CONFLICT -> tr("Mod not installed - the original app is installed (different signature)", "Bản mod chưa cài - đang cài bản gốc (khác chữ ký)")
}

private fun versionLine(label: String, old: String?, new: String) =
    if (old == null || old == new) "$label  $new" else "$label  $old → $new"

@androidx.compose.runtime.Immutable
data class SettingsUi(val mode: InstallMode, val priv: PrivStatus, val autoUpdate: Boolean, val autoUpdateOnStart: Boolean)

/** Full settings page (a normal screen with a plain LazyColumn: no bottom-sheet drag fighting the scroll). */
@Composable
private fun SettingsScreen(st: SettingsUi, vm: UpdaterViewModel, onBack: () -> Unit) {
    val c = LocalContext.current
    val privOk = st.mode != InstallMode.NORMAL
    androidx.activity.compose.BackHandler(onBack = onBack)
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(tr("Settings", "Cài đặt"), style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(androidx.compose.material.icons.Icons.AutoMirrored.Filled.ArrowBack, tr("Back", "Quay lại"))
                    }
                },
            )
        },
    ) { pad ->
        LazyColumn(
            Modifier.padding(pad).fillMaxSize(),
            contentPadding = PaddingValues(16.dp, 8.dp, 16.dp, 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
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
                            ) { Text(label) }
                        }
                    }
                    Text(
                        when (st.mode) {
                            InstallMode.NORMAL -> tr("Android asks you to confirm every install.", "Android hỏi xác nhận mỗi lần cài.")
                            InstallMode.SHIZUKU -> when {
                                !st.priv.shizukuRunning -> tr("Shizuku is not running.", "Shizuku chưa chạy.")
                                !st.priv.shizukuGranted -> tr("Running - tap Shizuku again to allow access.", "Đang chạy - chạm Shizuku lần nữa để cấp quyền.")
                                else -> tr("Running and allowed: silent installs.", "Đang chạy và đã cấp quyền: cài im lặng.")
                            }
                            InstallMode.ROOT ->
                                if (st.priv.rootAvailable) tr("Root granted: silent installs.", "Đã có root: cài im lặng.")
                                else tr("Root not available / not granted.", "Không có root / chưa cấp quyền.")
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            item(key = "updates") {
                SettingsCard(Icons.Filled.Autorenew, tr("Updates", "Cập nhật")) {
                    SwitchRow(
                        Icons.Filled.Schedule, tr("Auto update", "Tự động cập nhật"),
                        tr("Checks twice a week and installs updates silently.", "Kiểm tra 2 lần mỗi tuần và tự cài cập nhật."),
                        st.autoUpdate, privOk,
                    ) { vm.setAutoUpdate(it) }
                    SwitchRow(
                        Icons.Filled.RocketLaunch, tr("Auto update at app startup", "Tự động cập nhật khi mở ứng dụng"),
                        tr("Checks and installs when this app opens.", "Kiểm tra và cài khi mở ứng dụng này."),
                        st.autoUpdateOnStart, privOk,
                    ) { vm.setAutoUpdateOnStart(it) }
                    if (!privOk) Text(
                        tr("Needs Shizuku or Root mode.", "Cần chế độ Shizuku hoặc Root."),
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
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
                                onClick = { Lang.set(c, l) },
                                shape = SegmentedButtonDefaults.itemShape(i, langs.size),
                            ) { Text(label, maxLines = 1) }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SettingsCard(icon: ImageVector, title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(shape = MaterialTheme.shapes.extraLarge, color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Surface(shape = CircleShape, color = MaterialTheme.colorScheme.primaryContainer, modifier = Modifier.size(40.dp)) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(icon, null, tint = MaterialTheme.colorScheme.onPrimaryContainer)
                    }
                }
                Text(title, style = MaterialTheme.typography.titleLarge)
            }
            content()
        }
    }
}

@Composable
private fun SwitchRow(icon: ImageVector, title: String, sub: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked && enabled, onCheckedChange = onChange, enabled = enabled)
    }
}
