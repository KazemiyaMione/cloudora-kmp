package com.cloudora.app.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.pm.PackageInfoCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.cloudora.app.ui.screens.AlipayPgaScreen
import com.cloudora.app.ui.screens.DeviceDetailScreen
import com.cloudora.app.ui.screens.DisclaimerScreen
import com.cloudora.app.ui.screens.HomeDevicesScreen
import com.cloudora.app.ui.screens.LoginScreen
import com.cloudora.app.ui.screens.PointsScreen
import com.cloudora.app.ui.screens.RechargeScreen
import com.cloudora.app.ui.screens.ScanQrScreen
import com.cloudora.app.ui.screens.WalletScreen
import com.cloudora.app.ui.theme.CloudoraThemeConfig
import com.cloudora.app.ui.theme.ExpressiveIconBadge
import com.cloudora.app.ui.theme.LocalExpressiveShapes
import com.cloudora.app.ui.theme.ThemeCustomizerSheet
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.config.RemoteConfig

private object Routes {
    const val HOME = "home"
    const val SCAN = "scan"
    const val WALLET = "wallet"
    const val POINTS = "points"
    const val PGA = "pga"
    const val DEVICE_DETAIL = "device/{did}"
    const val RECHARGE = "recharge/{eid}"

    fun deviceDetail(did: String): String = "device/${Uri.encode(did)}"
    fun recharge(eid: String): String = "recharge/${Uri.encode(eid)}"
}

private data class BottomNavTab(
    val route: String,
    val label: String,
    val icon: ImageVector,
)

private val bottomNavTabs = listOf(
    BottomNavTab(Routes.HOME, "首页", Icons.Rounded.Home),
    BottomNavTab(Routes.SCAN, "扫码", Icons.Rounded.QrCodeScanner),
    BottomNavTab(Routes.WALLET, "钱包", Icons.Rounded.AccountBalanceWallet),
    BottomNavTab(Routes.POINTS, "积分", Icons.Rounded.Stars),
    BottomNavTab(Routes.PGA, "代付/我的", Icons.Rounded.Person),
)

@Composable
fun CloudoraApp(
    viewModel: CloudoraViewModel,
    themeConfig: CloudoraThemeConfig = CloudoraThemeConfig(),
    onThemeConfigChange: (CloudoraThemeConfig) -> Unit = {},
    onExitApp: () -> Unit,
) {
    val context = LocalContext.current
    val appVersion = remember(context) { readAppVersion(context) }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showThemeSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        while (true) {
            viewModel.refreshRemoteConfig(manual = false, currentVersionCode = appVersion.code)
            kotlinx.coroutines.delay(5 * 60_000L)
        }
    }

    // 1. Emergency Kill Switch / Min Supported Version Gate — blocks entire app when enabled
    val remoteConfig = uiState.remoteConfig
    if (remoteConfig != null && remoteConfig.isBlocked(appVersion.code)) {
        KillSwitchBlockingScreen(
            config = remoteConfig,
            currentVersionName = appVersion.name,
            isBelowMinVersion = remoteConfig.isBelowMinVersion(appVersion.code),
            isChecking = uiState.isCheckingUpdate,
            onRetry = {
                viewModel.refreshRemoteConfig(manual = true, currentVersionCode = appVersion.code)
            },
            onOpenLink = { url ->
                runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
            },
            onExit = onExitApp,
        )
        return
    }

    // 2. Remote Update Dialog
    if (uiState.showUpdateDialog && remoteConfig != null && remoteConfig.hasUpdate(appVersion.code)) {
        AlertDialog(
            onDismissRequest = {
                if (!remoteConfig.forceUpdate) {
                    viewModel.dismissUpdateDialog()
                }
            },
            icon = {
                Icon(
                    imageVector = Icons.Rounded.SystemUpdate,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                )
            },
            title = {
                Text(
                    text = "发现新版本 v${remoteConfig.latestVersionName.ifBlank { remoteConfig.latestVersionCode.toString() }}",
                    fontWeight = FontWeight.Bold,
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        text = "当前版本：v${appVersion.name}",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    if (remoteConfig.changelog.isNotBlank()) {
                        Text(
                            text = remoteConfig.changelog,
                            style = MaterialTheme.typography.bodyMedium,
                        )
                    }
                    if (remoteConfig.forceUpdate) {
                        Text(
                            text = "此版本为重要更新，请升级后继续使用。",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val url = remoteConfig.downloadUrl.ifBlank { RemoteConfig.DEFAULT_RELEASE_URL }
                        runCatching { context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url))) }
                    },
                    shape = LocalExpressiveShapes.current.buttonShape,
                ) {
                    Text("前往下载")
                }
            },
            dismissButton = {
                if (!remoteConfig.forceUpdate) {
                    TextButton(onClick = { viewModel.dismissUpdateDialog() }) {
                        Text("稍后再说")
                    }
                } else {
                    TextButton(onClick = onExitApp) {
                        Text("退出应用")
                    }
                }
            },
        )
    }

    if (showThemeSheet) {
        ThemeCustomizerSheet(
            config = themeConfig,
            onConfigChange = onThemeConfigChange,
            onDismiss = { showThemeSheet = false },
        )
    }

    if (!uiState.disclaimerAccepted) {
        DisclaimerScreen(
            onAccept = { viewModel.acceptDisclaimer() },
            onExit = onExitApp,
        )
        return
    }

    if (!uiState.isLoggedIn) {
        LoginScreen(
            uiState = uiState,
            viewModel = viewModel,
        )
        return
    }

    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentRoute = navBackStackEntry?.destination?.route
    val showBottomBar = bottomNavTabs.any { it.route == currentRoute }

    LaunchedEffect(uiState.errorMessage, uiState.statusMessage) {
        val message = uiState.errorMessage ?: uiState.statusMessage
        if (!message.isNullOrBlank()) {
            snackbarHostState.showSnackbar(message)
            viewModel.clearMessages()
        }
    }

    Scaffold(
        snackbarHost = { SnackbarHost(hostState = snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    bottomNavTabs.forEach { tab ->
                        val selected = currentRoute == tab.route
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateToTab(navController, tab.route) },
                            icon = {
                                Icon(
                                    imageVector = tab.icon,
                                    contentDescription = tab.label,
                                )
                            },
                            label = {
                                Text(
                                    text = tab.label,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            },
                        )
                    }
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier.padding(innerPadding),
        ) {
            composable(Routes.HOME) {
                HomeDevicesScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onOpenDevice = { did ->
                        if (did.isNotBlank()) {
                            navController.navigate(Routes.deviceDetail(did)) {
                                launchSingleTop = true
                            }
                        }
                    },
                    onNavigateScan = { navigateToTab(navController, Routes.SCAN) },
                    onNavigateWallet = { navigateToTab(navController, Routes.WALLET) },
                    onNavigatePga = { navigateToTab(navController, Routes.PGA) },
                    onOpenThemeCustomizer = { showThemeSheet = true },
                )
            }

            composable(Routes.SCAN) {
                ScanQrScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onDeviceResolved = { did ->
                        if (did.isNotBlank()) {
                            navController.navigate(Routes.deviceDetail(did)) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }

            composable(Routes.WALLET) {
                WalletScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    onNavigateRecharge = { eid ->
                        if (eid.isNotBlank()) {
                            navController.navigate(Routes.recharge(eid)) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }

            composable(Routes.POINTS) {
                PointsScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                )
            }

            composable(Routes.PGA) {
                AlipayPgaScreen(
                    uiState = uiState,
                    viewModel = viewModel,
                    themeConfig = themeConfig,
                    appVersionName = appVersion.name,
                    onCheckUpdate = {
                        viewModel.refreshRemoteConfig(manual = true, currentVersionCode = appVersion.code)
                    },
                    onOpenThemeCustomizer = { showThemeSheet = true },
                    onLogout = { viewModel.logout() },
                )
            }

            composable(
                route = Routes.DEVICE_DETAIL,
                arguments = listOf(navArgument("did") { type = NavType.StringType }),
            ) { backStackEntry ->
                val did = Uri.decode(backStackEntry.arguments?.getString("did").orEmpty())
                DeviceDetailScreen(
                    did = did,
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                    onNavigateRecharge = { eid ->
                        if (eid.isNotBlank()) {
                            navController.navigate(Routes.recharge(eid)) {
                                launchSingleTop = true
                            }
                        }
                    },
                )
            }

            composable(
                route = Routes.RECHARGE,
                arguments = listOf(navArgument("eid") { type = NavType.StringType }),
            ) { backStackEntry ->
                val eid = Uri.decode(backStackEntry.arguments?.getString("eid").orEmpty())
                RechargeScreen(
                    eid = eid,
                    uiState = uiState,
                    viewModel = viewModel,
                    onBack = { navController.popBackStack() },
                )
            }
        }
    }
}

private fun navigateToTab(
    navController: NavHostController,
    route: String,
) {
    navController.navigate(route) {
        popUpTo(navController.graph.findStartDestination().id) {
            saveState = true
        }
        launchSingleTop = true
        restoreState = true
    }
}

private data class AppVersionInfo(val code: Int, val name: String)

private fun readAppVersion(context: Context): AppVersionInfo = runCatching {
    val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
        context.packageManager.getPackageInfo(
            context.packageName,
            android.content.pm.PackageManager.PackageInfoFlags.of(0),
        )
    } else {
        @Suppress("DEPRECATION")
        context.packageManager.getPackageInfo(context.packageName, 0)
    }
    AppVersionInfo(
        code = PackageInfoCompat.getLongVersionCode(info).toInt(),
        name = info.versionName ?: "1.0.0",
    )
}.getOrDefault(AppVersionInfo(code = 10003, name = "1.0.3"))

@Composable
private fun KillSwitchBlockingScreen(
    config: RemoteConfig,
    currentVersionName: String,
    isBelowMinVersion: Boolean,
    isChecking: Boolean,
    onRetry: () -> Unit,
    onOpenLink: (String) -> Unit,
    onExit: () -> Unit,
) {
    val shapes = LocalExpressiveShapes.current
    val title = if (config.killSwitch.enabled) {
        config.killSwitch.title.ifBlank { "应用已停止服务" }
    } else {
        "当前版本已停止支持"
    }
    val message = if (config.killSwitch.enabled) {
        config.killSwitch.message.ifBlank { "当前客户端已通过远程配置暂停使用，请前往仓库查看最新公告。" }
    } else {
        "当前版本 (v$currentVersionName) 过低，请更新至最新版本 v${config.latestVersionName} 后继续使用。"
    }
    val targetLink = if (config.killSwitch.enabled) {
        config.killSwitch.linkUrl.ifBlank { RemoteConfig.DEFAULT_RELEASE_URL }
    } else {
        config.downloadUrl.ifBlank { RemoteConfig.DEFAULT_RELEASE_URL }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(28.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                ExpressiveIconBadge(
                    icon = Icons.Rounded.Block,
                    contentDescription = null,
                    size = 76.dp,
                    containerColor = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    scalloped = true,
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    textAlign = TextAlign.Center,
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
                Spacer(modifier = Modifier.height(8.dp))
                if (targetLink.isNotBlank()) {
                    Button(
                        onClick = { onOpenLink(targetLink) },
                        shape = shapes.buttonShape,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(48.dp),
                    ) {
                        Text(if (isBelowMinVersion && !config.killSwitch.enabled) "前往下载最新版本" else "查看仓库公告")
                    }
                }
                FilledTonalButton(
                    onClick = onRetry,
                    enabled = !isChecking,
                    shape = shapes.buttonShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(if (isChecking) "正在重新检测..." else "重新检测状态")
                }
                OutlinedButton(
                    onClick = onExit,
                    shape = shapes.buttonShape,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text("退出应用")
                }
            }
        }
    }
}
