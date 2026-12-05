package com.cloudora.app.ui.screens

import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.rounded.Campaign
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import com.cloudora.app.ui.theme.ExpressiveActionTile
import com.cloudora.app.ui.theme.ExpressiveHeroCard
import com.cloudora.app.ui.theme.ExpressiveTonalCard
import com.cloudora.app.ui.theme.LocalExpressiveShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.model.AddressInfo
import com.cloudora.kmp.model.DeviceInfo
import com.cloudora.kmp.model.DeviceRunStatus
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private object AvatarBitmapCache {
    private val cache = LruCache<String, Bitmap>(16)

    @Synchronized
    fun get(url: String): Bitmap? = cache.get(url)

    @Synchronized
    fun put(url: String, bitmap: Bitmap) {
        cache.put(url, bitmap)
    }
}

@Composable
internal fun UserAvatar(
    img: String?,
    baseUrl: String,
    name: String?,
    size: Dp = 56.dp,
    localAvatarPath: String? = null,
) {
    val localFile = remember(localAvatarPath) {
        localAvatarPath?.trim()?.takeIf { it.isNotEmpty() }?.let { File(it) }?.takeIf { it.exists() && it.isFile }
    }
    val localCacheKey = remember(localFile) {
        localFile?.let { "local:${it.absolutePath}:${it.lastModified()}" }
    }
    val resolvedUrl = remember(img, baseUrl) {
        val trimmed = img?.trim().orEmpty()
        when {
            trimmed.isEmpty() -> null
            trimmed.startsWith("http://", ignoreCase = true) ||
                trimmed.startsWith("https://", ignoreCase = true) -> trimmed
            else -> {
                val root = baseUrl.trimEnd('/')
                if (root.isEmpty()) null else "$root/api/v1/fs/dl?q=${Uri.encode(trimmed)}&v=true"
            }
        }
    }

    val activeKey = localCacheKey ?: resolvedUrl
    var bitmap by remember(activeKey) {
        mutableStateOf(activeKey?.let { AvatarBitmapCache.get(it) })
    }

    LaunchedEffect(activeKey) {
        if (activeKey != null && bitmap == null) {
            val loaded = withContext(Dispatchers.IO) {
                if (localFile != null) {
                    runCatching { BitmapFactory.decodeFile(localFile.absolutePath) }.getOrNull()
                } else if (resolvedUrl != null) {
                    runCatching {
                        val conn = URL(resolvedUrl).openConnection() as? HttpURLConnection
                            ?: return@runCatching null
                        try {
                            conn.connectTimeout = 8_000
                            conn.readTimeout = 8_000
                            conn.instanceFollowRedirects = true
                            if (conn.responseCode in 200..299) {
                                val bytes = conn.inputStream.use { it.readBytes() }
                                if (bytes.isNotEmpty()) {
                                    BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
                                } else {
                                    null
                                }
                            } else {
                                null
                            }
                        } finally {
                            conn.disconnect()
                        }
                    }.getOrNull()
                } else {
                    null
                }
            }
            if (loaded != null) {
                AvatarBitmapCache.put(activeKey, loaded)
                bitmap = loaded
            }
        }
    }

    val currentBitmap = bitmap
    if (currentBitmap != null) {
        Image(
            bitmap = currentBitmap.asImageBitmap(),
            contentDescription = name?.takeIf { it.isNotBlank() } ?: "用户头像",
            contentScale = ContentScale.Crop,
            modifier = Modifier
                .size(size)
                .clip(CircleShape),
        )
    } else {
        val initialChar = name?.trim()?.firstOrNull()?.uppercaseChar()?.toString()
        Surface(
            shape = CircleShape,
            color = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.28f)),
            modifier = Modifier.size(size),
        ) {
            Box(contentAlignment = Alignment.Center) {
                if (!initialChar.isNullOrBlank()) {
                    Text(
                        text = initialChar,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Person,
                        contentDescription = "用户头像",
                        modifier = Modifier.size(size * 0.52f),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDevicesScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    onOpenDevice: (String) -> Unit,
    onNavigateScan: () -> Unit,
    onNavigateWallet: () -> Unit,
    onNavigatePga: () -> Unit,
    onOpenThemeCustomizer: () -> Unit = {},
) {
    LaunchedEffect(Unit) {
        if (uiState.masterData == null) {
            viewModel.loadMaster()
        }
        if (uiState.taskData == null) {
            viewModel.loadPoints()
        }
    }

    val masterData = uiState.masterData
    val account = masterData?.account
    val favDevices = masterData?.favos.orEmpty()
    val rawPhone = account?.phone?.takeIf { it.isNotBlank() } ?: viewModel.sessionStore.phone
    val isAlipayBound = !account?.accountSettingInfo?.oid.isNullOrBlank()
    val personalScoreText = uiState.taskData?.accScoreRsp?.score
        ?.toDoubleOrNull()
        ?.toLong()
        ?.toString()
        ?: "--"
    val shapes = LocalExpressiveShapes.current

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Cloudora 首页", fontWeight = FontWeight.Bold) },
                actions = {
                    FilledTonalIconButton(
                        onClick = onOpenThemeCustomizer,
                        modifier = Modifier.padding(end = 4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Palette,
                            contentDescription = "外观与主题定制",
                        )
                    }
                    IconButton(
                        onClick = {
                            viewModel.loadMaster()
                            viewModel.loadPoints()
                        },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新首页数据",
                        )
                    }
                },
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onNavigateScan,
                shape = shapes.buttonShape,
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                icon = {
                    Icon(
                        imageVector = Icons.Filled.QrCodeScanner,
                        contentDescription = null,
                    )
                },
                text = { Text("扫码用水") },
            )
        },
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                val announcement = uiState.remoteConfig?.announcement
                if (announcement != null &&
                    announcement.enabled &&
                    announcement.message.isNotBlank() &&
                    announcement.id != uiState.dismissedAnnouncementId
                ) {
                    item(key = "remote_announcement") {
                        val homeContext = LocalContext.current
                        ExpressiveTonalCard(
                            containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                            onClick = announcement.linkUrl.takeIf { it.isNotBlank() }?.let { url ->
                                {
                                    runCatching {
                                        homeContext.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            },
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 14.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Campaign,
                                    contentDescription = "公告",
                                    tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                    modifier = Modifier.size(22.dp),
                                )
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    if (announcement.title.isNotBlank()) {
                                        Text(
                                            text = announcement.title,
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                                        )
                                    }
                                    Text(
                                        text = announcement.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onTertiaryContainer,
                                    )
                                }
                                IconButton(
                                    onClick = { viewModel.dismissAnnouncement(announcement.id) },
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "关闭公告",
                                        tint = MaterialTheme.colorScheme.onTertiaryContainer,
                                        modifier = Modifier.size(18.dp),
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "account_summary") {
                    AccountSummaryCard(
                        img = account?.img,
                        localAvatarPath = uiState.localAvatarPath,
                        baseUrl = uiState.baseUrl,
                        nickname = account?.name?.takeIf { it.isNotBlank() } ?: "未设置昵称",
                        maskedPhone = maskPhoneNumber(rawPhone),
                        alipayBound = isAlipayBound,
                        totalScore = personalScoreText,
                        arrear = account?.arrear ?: 0.0,
                    )
                }

                item(key = "quick_actions") {
                    QuickActionsRow(
                        onNavigateScan = onNavigateScan,
                        onNavigateWallet = onNavigateWallet,
                        onNavigatePga = onNavigatePga,
                    )
                }

                item(key = "favorites_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "常用设备 (${favDevices.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (favDevices.isNotEmpty()) {
                            AssistChip(
                                onClick = onNavigateScan,
                                label = { Text("扫码添加") },
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Filled.QrCodeScanner,
                                        contentDescription = null,
                                        modifier = Modifier.size(16.dp),
                                    )
                                },
                            )
                        }
                    }
                }

                if (favDevices.isEmpty()) {
                    item(key = "empty_favorites") {
                        EmptyFavoritesCard(onNavigateScan = onNavigateScan)
                    }
                } else {
                    items(
                        items = favDevices,
                        key = { device -> device.id ?: device.hashCode().toString() },
                    ) { device ->
                        FavoriteDeviceCard(
                            device = device,
                            onClick = {
                                device.id?.takeIf { it.isNotBlank() }?.let(onOpenDevice)
                            },
                            onUnfavorite = {
                                device.id?.takeIf { it.isNotBlank() }?.let { id ->
                                    viewModel.toggleFavorite(id, remove = true)
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun AccountSummaryCard(
    img: String?,
    localAvatarPath: String?,
    baseUrl: String,
    nickname: String,
    maskedPhone: String,
    alipayBound: Boolean,
    totalScore: String,
    arrear: Double,
) {
    ExpressiveHeroCard {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.weight(1f),
                ) {
                    UserAvatar(
                        img = img,
                        baseUrl = baseUrl,
                        name = nickname,
                        size = 52.dp,
                        localAvatarPath = localAvatarPath,
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            text = nickname,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = maskedPhone,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                            )
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (alipayBound) {
                                    MaterialTheme.colorScheme.primary
                                } else {
                                    MaterialTheme.colorScheme.surface.copy(alpha = 0.7f)
                                },
                                contentColor = if (alipayBound) {
                                    MaterialTheme.colorScheme.onPrimary
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                },
                            ) {
                                Text(
                                    text = if (alipayBound) "已绑支付宝" else "未绑支付宝",
                                    style = MaterialTheme.typography.labelSmall,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                Surface(
                    shape = RoundedCornerShape(20.dp),
                    color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                    contentColor = MaterialTheme.colorScheme.onSurface,
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Stars,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp),
                        )
                        Text(
                            text = "积分 $totalScore",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }

            if (arrear > 0.0) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.errorContainer,
                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Warning,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp),
                        )
                        Text(
                            text = "当前存在欠费：¥${String.format(Locale.US, "%.2f", arrear)}",
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun QuickActionsRow(
    onNavigateScan: () -> Unit,
    onNavigateWallet: () -> Unit,
    onNavigatePga: () -> Unit,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        ExpressiveActionTile(
            title = "扫码用水",
            subtitle = "即扫即用",
            icon = Icons.Filled.QrCodeScanner,
            onClick = onNavigateScan,
            badgeColor = MaterialTheme.colorScheme.primaryContainer,
            badgeContentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            modifier = Modifier.weight(1f),
        )
        ExpressiveActionTile(
            title = "钱包充值",
            subtitle = "余额与账单",
            icon = Icons.Filled.AccountBalanceWallet,
            onClick = onNavigateWallet,
            badgeColor = MaterialTheme.colorScheme.secondaryContainer,
            badgeContentColor = MaterialTheme.colorScheme.onSecondaryContainer,
            modifier = Modifier.weight(1f),
        )
        ExpressiveActionTile(
            title = "支付宝代付",
            subtitle = "免密签约",
            icon = Icons.Filled.Payment,
            onClick = onNavigatePga,
            badgeColor = MaterialTheme.colorScheme.tertiaryContainer,
            badgeContentColor = MaterialTheme.colorScheme.onTertiaryContainer,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun FavoriteDeviceCard(
    device: DeviceInfo,
    onClick: () -> Unit,
    onUnfavorite: () -> Unit,
) {
    val isOnline = device.status == 1
    val isRunning = isOnline && (
        DeviceRunStatus.isRunning(device.gene?.status) ||
            device.subs.any { it.status == 1 }
        )
    val addressText = formatAddress(device.addr)

    ExpressiveTonalCard(
        onClick = onClick,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = Icons.Filled.WaterDrop,
                    contentDescription = null,
                    tint = when {
                        isRunning -> MaterialTheme.colorScheme.tertiary
                        isOnline -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.outline
                    },
                    modifier = Modifier.size(22.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = device.name?.takeIf { it.isNotBlank() } ?: "未命名设备",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "ID: ${device.id ?: "--"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = when {
                        isRunning -> MaterialTheme.colorScheme.tertiaryContainer
                        isOnline -> MaterialTheme.colorScheme.secondaryContainer
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                ) {
                    Text(
                        text = when {
                            isRunning -> "运行中"
                            isOnline -> "在线"
                            else -> "离线"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = when {
                            isRunning -> MaterialTheme.colorScheme.onTertiaryContainer
                            isOnline -> MaterialTheme.colorScheme.onSecondaryContainer
                            else -> MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    )
                }

                IconButton(onClick = onUnfavorite) {
                    Icon(
                        imageVector = Icons.Filled.Favorite,
                        contentDescription = "取消收藏",
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }

            device.ep?.name?.takeIf { it.isNotBlank() }?.let { enterpriseName ->
                Text(
                    text = "所属机构：$enterpriseName",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            if (addressText.isNotBlank()) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = addressText,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun EmptyFavoritesCard(onNavigateScan: () -> Unit) {
    OutlinedCard(
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                imageVector = Icons.Filled.QrCodeScanner,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(40.dp),
            )
            Text(
                text = "暂无常用设备",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "扫描设备二维码即可进入设备详情并快速收藏。",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Button(onClick = onNavigateScan) {
                Icon(
                    imageVector = Icons.Filled.QrCodeScanner,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("立即扫码")
            }
        }
    }
}

private fun maskPhoneNumber(phone: String?): String {
    val clean = phone?.trim().orEmpty()
    if (clean.isEmpty()) return "未绑定手机号"
    return if (clean.length >= 7) {
        "${clean.take(3)}****${clean.takeLast(4)}"
    } else {
        clean
    }
}

private fun formatAddress(addr: AddressInfo?): String {
    if (addr == null) return ""
    return listOfNotNull(
        addr.prov?.takeIf { it.isNotBlank() },
        addr.city?.takeIf { it.isNotBlank() },
        addr.dist?.takeIf { it.isNotBlank() },
        addr.detail?.takeIf { it.isNotBlank() },
    ).joinToString(" ")
}
