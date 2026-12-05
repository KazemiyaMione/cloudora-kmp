package com.cloudora.app.ui

import android.net.Uri
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material.icons.rounded.QrCodeScanner
import androidx.compose.material.icons.rounded.Stars
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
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
import com.cloudora.app.ui.theme.ThemeCustomizerSheet
import com.cloudora.app.viewmodel.CloudoraViewModel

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
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showThemeSheet by remember { mutableStateOf(false) }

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
