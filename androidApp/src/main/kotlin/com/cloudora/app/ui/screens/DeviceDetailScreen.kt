package com.cloudora.app.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Timer
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.WaterDrop
import androidx.compose.material.icons.outlined.FavoriteBorder
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.model.AddressInfo
import com.cloudora.kmp.model.DevicePropertyInfo
import com.cloudora.kmp.model.DeviceRunStatus
import com.cloudora.kmp.model.PaymentType
import java.util.Locale
import kotlinx.coroutines.delay
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DeviceDetailScreen(
    did: String,
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    onBack: () -> Unit,
    onNavigateRecharge: (String) -> Unit,
) {
    LaunchedEffect(did) {
        viewModel.loadDeviceDetail(did)
    }

    DisposableEffect(did) {
        onDispose {
            viewModel.stopDevicePolling()
        }
    }

    val detail = uiState.currentDeviceDetail
    val device = detail?.device
    val wallet = detail?.wallet
    val subs = device?.subs.orEmpty()
    val isFavorite = uiState.masterData?.favos?.any { it.id == did } == true

    var selectedCnt by rememberSaveable(did) { mutableIntStateOf(1) }
    var selectedPtype by rememberSaveable(did) { mutableIntStateOf(PaymentType.WALLET) }

    val enterpriseId = device?.ep?.id?.takeIf { it.isNotBlank() }
        ?: wallet?.ep?.id?.takeIf { it.isNotBlank() }
        ?: ""
    val isOnline = device?.status == 1
    val gene = device?.gene
    val geneStatus = gene?.status
    val isRunning = DeviceRunStatus.isRunning(geneStatus) || subs.any { it.status == 1 }
    val isForceLocked = geneStatus == DeviceRunStatus.FORCE_LOCKED
    val isErrorState = geneStatus == DeviceRunStatus.ERR
    val currentUid = viewModel.sessionStore.uid.ifBlank { uiState.masterData?.account?.id.orEmpty() }
    val usedByOther = isRunning &&
        !detail?.user?.id.isNullOrBlank() &&
        currentUid.isNotBlank() &&
        detail?.user?.id != currentUid

    val showRunStatusCard = isRunning || uiState.deviceActionState != null || isErrorState || isForceLocked
    val runningOutputText = extractGeneOutput(gene?.out)
        ?: subs.firstOrNull { it.status == 1 }?.out?.let { formatMoney(it) }
    val outputUnit = device?.bm?.unit?.takeIf { it.isNotBlank() } ?: "升"

    val statusBadgeText = when {
        !isOnline -> "离线"
        isRunning -> "运行中"
        isForceLocked -> "已禁用"
        isErrorState -> "异常"
        else -> "在线空闲"
    }
    val statusBadgeContainer = when {
        !isOnline -> MaterialTheme.colorScheme.surfaceVariant
        isRunning -> MaterialTheme.colorScheme.tertiaryContainer
        isForceLocked || isErrorState -> MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.primaryContainer
    }
    val statusBadgeContent = when {
        !isOnline -> MaterialTheme.colorScheme.onSurfaceVariant
        isRunning -> MaterialTheme.colorScheme.onTertiaryContainer
        isForceLocked || isErrorState -> MaterialTheme.colorScheme.onErrorContainer
        else -> MaterialTheme.colorScheme.onPrimaryContainer
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(device?.name?.takeIf { it.isNotBlank() } ?: "设备详情") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "返回",
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleFavorite(did, remove = isFavorite) },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = if (isFavorite) Icons.Filled.Favorite else Icons.Outlined.FavoriteBorder,
                            contentDescription = if (isFavorite) "取消收藏" else "收藏设备",
                            tint = if (isFavorite) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    IconButton(
                        onClick = { viewModel.loadDeviceDetail(did) },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新设备",
                        )
                    }
                },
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

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                // Device Info Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = device?.name?.takeIf { it.isNotBlank() } ?: "设备 #$did",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.weight(1f),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = statusBadgeContainer,
                            ) {
                                Text(
                                    text = statusBadgeText,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = FontWeight.SemiBold,
                                    color = statusBadgeContent,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                                )
                            }
                        }

                        HorizontalDivider()

                        DeviceInfoRow(label = "设备编号", value = device?.id ?: did)

                        val brandModel = listOfNotNull(
                            device?.bm?.brand?.takeIf { it.isNotBlank() },
                            device?.bm?.model?.takeIf { it.isNotBlank() },
                        ).joinToString(" / ")
                        if (brandModel.isNotBlank()) {
                            DeviceInfoRow(label = "品牌/型号", value = brandModel)
                        }

                        device?.ep?.name?.takeIf { it.isNotBlank() }?.let { epName ->
                            DeviceInfoRow(label = "所属机构", value = epName)
                        }

                        val addrText = formatDeviceAddress(device?.addr)
                        if (addrText.isNotBlank()) {
                            DeviceInfoRow(label = "安装地址", value = addrText)
                        }
                    }
                }

                // Dedicated Running Status Card
                if (showRunStatusCard) {
                    DeviceRunningStatusCard(
                        gene = gene,
                        isRunning = isRunning,
                        isError = isErrorState || isForceLocked,
                        usedByOther = usedByOther,
                        isDevicePolling = uiState.isDevicePolling,
                        deviceActionState = uiState.deviceActionState,
                        outputText = runningOutputText,
                        outputUnit = outputUnit,
                    )
                }

                // Enterprise Wallet Balance Card
                ElevatedCard(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                        contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    ),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.AccountBalanceWallet,
                                    contentDescription = null,
                                )
                                Text(
                                    text = "机构钱包余额",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            if (enterpriseId.isNotBlank()) {
                                FilledTonalButton(
                                    onClick = { onNavigateRecharge(enterpriseId) },
                                ) {
                                    Text("去充值")
                                }
                            }
                        }

                        Text(
                            text = "¥${formatMoney(wallet?.total ?: 0.0)}",
                            style = MaterialTheme.typography.headlineMedium,
                            fontWeight = FontWeight.Bold,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                text = "线上现金：¥${formatMoney(wallet?.olCash ?: 0.0)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Text(
                                text = "线下余额：¥${formatMoney(wallet?.ofCash ?: 0.0)}",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                }

                // Sub-outlet / Channel Selector
                if (subs.isNotEmpty()) {
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Text(
                                text = "选择出水口 / 通道",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                subs.forEachIndexed { index, sub ->
                                    val cntValue = index + 1
                                    val statusLabel = when (sub.status) {
                                        1 -> "运行中"
                                        0 -> "空闲"
                                        2 -> "异常"
                                        else -> "通道 $cntValue"
                                    }
                                    FilterChip(
                                        selected = selectedCnt == cntValue,
                                        onClick = { selectedCnt = cntValue },
                                        label = { Text("出水口 $cntValue ($statusLabel)") },
                                    )
                                }
                            }
                        }
                    }
                }

                // Payment Type Selector
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Text(
                            text = "支付方式",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            FilterChip(
                                selected = selectedPtype == PaymentType.WALLET,
                                onClick = { selectedPtype = PaymentType.WALLET },
                                label = { Text("钱包扣款 (91)") },
                            )
                            FilterChip(
                                selected = selectedPtype == PaymentType.ALIPAY_APP,
                                onClick = { selectedPtype = PaymentType.ALIPAY_APP },
                                label = { Text("支付宝 (21)") },
                            )
                        }
                    }
                }

                // Control Buttons
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    if (usedByOther) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Warning,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Text(
                                    text = "设备正被其他用户使用（运行中），请稍后再试",
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }

                        Button(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Text("设备被占用中")
                        }

                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Text("无法结束他人会话")
                        }
                    } else if (isRunning) {
                        Button(
                            onClick = { viewModel.endDevice(did) },
                            enabled = !uiState.isLoading && uiState.deviceActionState == null,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.error,
                                contentColor = MaterialTheme.colorScheme.onError,
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(52.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("结束使用 / 立即结算")
                        }

                        OutlinedButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("设备运行中...")
                        }
                    } else {
                        Button(
                            onClick = {
                                viewModel.startDevice(
                                    did = did,
                                    ptype = selectedPtype,
                                    cnt = selectedCnt,
                                )
                            },
                            enabled = isOnline &&
                                !isForceLocked &&
                                !uiState.isLoading &&
                                uiState.deviceActionState == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(50.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(if (!isOnline) "设备离线" else "启动设备")
                        }

                        OutlinedButton(
                            onClick = { viewModel.endDevice(did) },
                            enabled = !uiState.isLoading && uiState.deviceActionState == null,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Stop,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("手动结束 / 结算")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DeviceRunningStatusCard(
    gene: DevicePropertyInfo?,
    isRunning: Boolean,
    isError: Boolean,
    usedByOther: Boolean,
    isDevicePolling: Boolean,
    deviceActionState: String?,
    outputText: String?,
    outputUnit: String,
) {
    var nowMs by remember { mutableLongStateOf(System.currentTimeMillis()) }

    LaunchedEffect(isRunning, gene?.expS, gene?.expE) {
        if (isRunning) {
            while (true) {
                nowMs = System.currentTimeMillis()
                delay(1000L)
            }
        }
    }

    var localRunStartMs by remember(isRunning) {
        mutableLongStateOf(if (isRunning) System.currentTimeMillis() else 0L)
    }

    val expSMs = normalizeEpochMs(gene?.expS)
    val expEMs = normalizeEpochMs(gene?.expE)
    val geneTimeRaw = gene?.time ?: 0L
    val geneTimeEpochMs = if (geneTimeRaw >= 1_000_000_000L) normalizeEpochMs(geneTimeRaw) else null
    val maxReasonableElapsedMs = 24L * 3600L * 1000L

    val timerDisplay = when {
        expEMs != null && expEMs > nowMs && (expEMs - nowMs) <= maxReasonableElapsedMs ->
            "预计剩余：${formatDurationSeconds((expEMs - nowMs) / 1000L)}"
        expSMs != null && expSMs <= nowMs && (nowMs - expSMs) <= maxReasonableElapsedMs ->
            "已运行：${formatDurationSeconds((nowMs - expSMs) / 1000L)}"
        geneTimeEpochMs != null && geneTimeEpochMs <= nowMs && (nowMs - geneTimeEpochMs) <= maxReasonableElapsedMs ->
            "已运行：${formatDurationSeconds((nowMs - geneTimeEpochMs) / 1000L)}"
        geneTimeRaw in 1L..86_400L ->
            "计时：${formatDurationSeconds(geneTimeRaw)}"
        isRunning && localRunStartMs > 0L ->
            "已运行：${formatDurationSeconds(((nowMs - localRunStartMs).coerceAtLeast(0L)) / 1000L)}"
        else -> null
    }

    val containerColor = if (isError) {
        MaterialTheme.colorScheme.errorContainer
    } else {
        MaterialTheme.colorScheme.tertiaryContainer
    }
    val contentColor = if (isError) {
        MaterialTheme.colorScheme.onErrorContainer
    } else {
        MaterialTheme.colorScheme.onTertiaryContainer
    }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = containerColor,
            contentColor = contentColor,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "运行状态",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    if (isRunning) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.75f),
                            contentColor = MaterialTheme.colorScheme.onSurface,
                        ) {
                            Text(
                                text = if (usedByOther) "他人占用中" else "本人使用中",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                    if (isDevicePolling) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary,
                        ) {
                            Text(
                                text = "实时同步中",
                                style = MaterialTheme.typography.labelSmall,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }
            }

            Text(
                text = deviceActionState ?: DeviceRunStatus.label(gene?.status),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
            )

            if (isRunning || deviceActionState != null) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (timerDisplay != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Timer,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = timerDisplay,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }

            if (outputText != null) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.WaterDrop,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                    )
                    Text(
                        text = "当前用量：$outputText $outputUnit",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(modifier = Modifier.width(12.dp))
        Text(
            text = value,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

private fun normalizeEpochMs(ts: Long?): Long? {
    if (ts == null || ts <= 0L) return null
    return if (ts < 10_000_000_000L) ts * 1000L else ts
}

private fun formatDurationSeconds(totalSec: Long): String {
    val safe = totalSec.coerceAtLeast(0L)
    val hours = safe / 3600L
    val minutes = (safe % 3600L) / 60L
    val seconds = safe % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%02d:%02d:%02d", hours, minutes, seconds)
    } else {
        String.format(Locale.US, "%02d:%02d", minutes, seconds)
    }
}

private fun extractGeneOutput(out: JsonElement?): String? {
    if (out == null || out is JsonNull) return null
    return when (out) {
        is JsonPrimitive -> out.content.takeIf { it.isNotBlank() && it != "null" }
        else -> out.toString().takeIf { it.isNotBlank() }
    }
}

private fun formatMoney(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun formatDeviceAddress(addr: AddressInfo?): String {
    if (addr == null) return ""
    return listOfNotNull(
        addr.prov?.takeIf { it.isNotBlank() },
        addr.city?.takeIf { it.isNotBlank() },
        addr.dist?.takeIf { it.isNotBlank() },
        addr.detail?.takeIf { it.isNotBlank() },
    ).joinToString(" ")
}
