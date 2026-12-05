package com.cloudora.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ReceiptLong
import androidx.compose.material.icons.filled.AccountBalanceWallet
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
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
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.ui.platform.LocalContext
import com.cloudora.app.pay.AlipayLauncher
import com.cloudora.app.ui.theme.LocalExpressiveShapes
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.model.BillData
import com.cloudora.kmp.model.WalletInfo
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val BillStatusFilters: List<Pair<String, Int>> = listOf(
    "全部" to 0,
    "已付款" to 3,
    "未付款" to 1,
    "已取消" to 9,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WalletScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    onNavigateRecharge: (String) -> Unit,
) {
    LaunchedEffect(Unit) {
        viewModel.loadWallets()
        viewModel.loadBills(page = 0, status = uiState.billFilterStatus)
    }

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var pendingRefundTarget by remember { mutableStateOf<Pair<String, String>?>(null) }
    var selectedBillForDetail by remember { mutableStateOf<BillData?>(null) }
    val context = LocalContext.current

    selectedBillForDetail?.let { detailBill ->
        BillDetailSheet(
            bill = detailBill,
            onCopyId = { id ->
                AlipayLauncher.copyToClipboard(context, "Cloudora Bill ID", id)
            },
            onDismiss = { selectedBillForDetail = null },
        )
    }

    val walletReq = uiState.walletReq
    val defaultWallet = walletReq?.aw
    val enterpriseWallets = walletReq?.eps.orEmpty()

    pendingRefundTarget?.let { (eid, enterpriseName) ->
        AlertDialog(
            onDismissRequest = { pendingRefundTarget = null },
            title = { Text("确认申请退款") },
            text = {
                Text("确定向「$enterpriseName」发起钱包余额退款申请吗？提交后将由平台按规则处理。")
            },
            confirmButton = {
                Button(
                    onClick = {
                        pendingRefundTarget = null
                        viewModel.requestRefund(eid)
                    },
                ) {
                    Text("确认退款")
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRefundTarget = null }) {
                    Text("取消")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("钱包与账单") },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.loadWallets()
                            viewModel.loadBills(page = 0, status = uiState.billFilterStatus)
                        },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新钱包和账单",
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
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("我的钱包") },
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("账单记录") },
                )
            }

            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "default_wallet") {
                        DefaultWalletCard(
                            wallet = defaultWallet,
                            onNavigateRecharge = onNavigateRecharge,
                        )
                    }

                    walletReq?.rfdProg?.takeIf { (it.count ?: 0) > 0 }?.let { rfd ->
                        item(key = "refund_progress") {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(4.dp),
                                ) {
                                    Text(
                                        text = "退款进度",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "进行中 ${rfd.count ?: 0} 笔，失败 ${rfd.fail ?: 0} 笔，总额 ¥${formatWalletAmount(rfd.total ?: 0.0)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }

                    item(key = "eps_header") {
                        Text(
                            text = "机构钱包 (${enterpriseWallets.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    if (enterpriseWallets.isEmpty()) {
                        item(key = "empty_eps") {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    Text(
                                        text = "暂无机构钱包",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "使用设备或刷新后将自动显示对应机构的余额账户。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = enterpriseWallets,
                            key = { it.id ?: it.ep?.id ?: it.hashCode().toString() },
                        ) { wallet ->
                            EnterpriseWalletCard(
                                wallet = wallet,
                                onRecharge = { eid -> onNavigateRecharge(eid) },
                                onRequestRefund = { eid, name ->
                                    pendingRefundTarget = eid to name
                                },
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "bill_status_filters") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            val currentStatus = uiState.billFilterStatus ?: 0
                            BillStatusFilters.forEach { (label, chipStatus) ->
                                FilterChip(
                                    selected = currentStatus == chipStatus,
                                    onClick = {
                                        viewModel.loadBills(page = 0, status = chipStatus)
                                    },
                                    label = { Text(label) },
                                )
                            }
                        }
                    }

                    uiState.billsError?.let { errorMsg ->
                        item(key = "bills_error") {
                            ElevatedCard(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.elevatedCardColors(
                                    containerColor = MaterialTheme.colorScheme.errorContainer,
                                    contentColor = MaterialTheme.colorScheme.onErrorContainer,
                                ),
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ErrorOutline,
                                            contentDescription = null,
                                        )
                                        Text(
                                            text = "账单加载失败",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.SemiBold,
                                        )
                                    }
                                    Text(
                                        text = errorMsg,
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                    Button(
                                        onClick = {
                                            viewModel.loadBills(
                                                page = 0,
                                                status = uiState.billFilterStatus,
                                            )
                                        },
                                        enabled = !uiState.isLoading,
                                    ) {
                                        Text("重试")
                                    }
                                }
                            }
                        }
                    }

                    if (uiState.bills.isEmpty() && uiState.billsError == null) {
                        item(key = "empty_bills") {
                            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.ReceiptLong,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(36.dp),
                                    )
                                    Text(
                                        text = "暂无账单记录",
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.SemiBold,
                                    )
                                    Text(
                                        text = "当前筛选条件下没有记录，您可切换上方状态或点击刷新。",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    } else {
                        items(
                            items = uiState.bills,
                            key = { it.id ?: "${it.ctime ?: 0L}_${it.hashCode()}" },
                        ) { bill ->
                            BillItemCard(
                                bill = bill,
                                onClick = { selectedBillForDetail = bill },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DefaultWalletCard(
    wallet: WalletInfo?,
    onNavigateRecharge: (String) -> Unit,
) {
    val defaultEid = wallet?.ep?.id?.takeIf { it.isNotBlank() }

    ElevatedCard(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.elevatedCardColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.AccountBalanceWallet,
                        contentDescription = null,
                    )
                    Text(
                        text = wallet?.ep?.name?.takeIf { it.isNotBlank() } ?: "账户默认钱包",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (defaultEid != null) {
                    FilledTonalButton(onClick = { onNavigateRecharge(defaultEid) }) {
                        Text("充值")
                    }
                }
            }

            Text(
                text = "¥${formatWalletAmount(wallet?.total ?: 0.0)}",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                WalletMetric("线上现金", wallet?.olCash ?: 0.0)
                WalletMetric("线下余额", wallet?.ofCash ?: 0.0)
                WalletMetric("线上赠送", wallet?.olGift ?: 0.0)
            }
        }
    }
}

@Composable
private fun EnterpriseWalletCard(
    wallet: WalletInfo,
    onRecharge: (String) -> Unit,
    onRequestRefund: (String, String) -> Unit,
) {
    val eid = wallet.ep?.id?.takeIf { it.isNotBlank() } ?: ""
    val enterpriseName = wallet.ep?.name?.takeIf { it.isNotBlank() } ?: "机构 (${eid.ifEmpty { "--" }})"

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
                    text = enterpriseName,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "¥${formatWalletAmount(wallet.total)}",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                WalletMetric("线上现金", wallet.olCash)
                WalletMetric("线下余额", wallet.ofCash)
                WalletMetric("线上赠送", wallet.olGift)
            }

            if (eid.isNotBlank()) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Button(
                        onClick = { onRecharge(eid) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("充值")
                    }
                    OutlinedButton(
                        onClick = { onRequestRefund(eid, enterpriseName) },
                        modifier = Modifier.weight(1f),
                    ) {
                        Text("申请退款")
                    }
                }
            }
        }
    }
}

@Composable
private fun WalletMetric(label: String, amount: Double) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            text = "¥${formatWalletAmount(amount)}",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
        )
    }
}

@Composable
private fun BillItemCard(
    bill: BillData,
    onClick: () -> Unit,
) {
    val billCata = bill.cata ?: 0
    val billCtime = bill.ctime ?: 0L
    val billStatus = bill.status ?: 0
    val billType = bill.type ?: 0
    val billDiscount = bill.discount ?: 0.0
    val billDir = bill.dir

    val title = bill.dev?.name?.takeIf { it.isNotBlank() }
        ?: bill.ep?.name?.takeIf { it.isNotBlank() }
        ?: "账单 #${bill.id ?: "--"}"
    val subtitle = listOfNotNull(
        bill.ep?.name?.takeIf { it.isNotBlank() && it != title },
        bill.note?.takeIf { it.isNotBlank() },
        bill.msg?.takeIf { it.isNotBlank() },
        if (billDiscount > 0.0) "优惠 ¥${formatWalletAmount(billDiscount)}" else null,
    ).joinToString(" · ")

    val dirLabel = when (billDir) {
        2 -> "退款"
        1 -> "支付"
        else -> null
    }

    ElevatedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (dirLabel != null) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = if (billDir == 2) {
                                MaterialTheme.colorScheme.tertiaryContainer
                            } else {
                                MaterialTheme.colorScheme.primaryContainer
                            },
                        ) {
                            Text(
                                text = dirLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (billDir == 2) {
                                    MaterialTheme.colorScheme.onTertiaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                    }
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "¥${formatWalletAmount(bill.payment ?: 0.0)}",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = formatWalletTimestamp(billCtime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    if (billCata != 0 || billType != 0) {
                        Text(
                            text = billCategoryLabel(billCata, billType),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = billStatusLabel(billStatus),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            if (subtitle.isNotBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

private fun formatWalletAmount(amount: Double): String = String.format(Locale.US, "%.2f", amount)

private fun billStatusLabel(status: Int): String = when (status) {
    0 -> "待确认"
    1 -> "未付款"
    2 -> "处理中"
    3 -> "已付款"
    4 -> "已退款"
    9 -> "已取消"
    else -> "状态 $status"
}

private fun billCategoryLabel(cata: Int, type: Int): String = when (cata) {
    1 -> "消费"
    2 -> "退款"
    3 -> "充值"
    else -> if (type != 0) "类型 $type" else ""
}

private fun formatWalletTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "--"
    val millis = if (timestamp < 10_000_000_000L) timestamp * 1000L else timestamp
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun BillDetailSheet(
    bill: BillData,
    onCopyId: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val shapes = LocalExpressiveShapes.current
    val billStatus = bill.status ?: 0
    val billCata = bill.cata ?: 0
    val billType = bill.type ?: 0
    val billDir = bill.dir ?: 0
    val billDiscount = bill.discount ?: 0.0

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        shape = shapes.heroCardShape,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "账单详情",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Surface(
                    shape = shapes.chipShape,
                    color = MaterialTheme.colorScheme.secondaryContainer,
                ) {
                    Text(
                        text = billStatusLabel(billStatus),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    )
                }
            }

            Surface(
                shape = shapes.cardShape,
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = when (billDir) {
                            2 -> "退款金额"
                            else -> "实付金额"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    Text(
                        text = "¥${formatWalletAmount(bill.payment ?: 0.0)}",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                    )
                    if (billDiscount > 0.0) {
                        Text(
                            text = "已优惠 ¥${formatWalletAmount(billDiscount)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                        )
                    }
                }
            }

            HorizontalDivider()

            bill.id?.takeIf { it.isNotBlank() }?.let { id ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "账单编号",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = id,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                        )
                        IconButton(onClick = { onCopyId(id) }) {
                            Icon(
                                imageVector = Icons.Filled.ContentCopy,
                                contentDescription = "复制账单编号",
                                modifier = Modifier.size(16.dp),
                            )
                        }
                    }
                }
            }

            BillDetailRow("账单类型", billCategoryLabel(billCata, billType).ifBlank { "--" })
            bill.dev?.name?.takeIf { it.isNotBlank() }?.let { BillDetailRow("关联设备", it) }
            bill.dev?.id?.takeIf { it.isNotBlank() }?.let { BillDetailRow("设备编号", it) }
            bill.ep?.name?.takeIf { it.isNotBlank() }?.let { BillDetailRow("所属机构", it) }
            BillDetailRow("创建时间", formatWalletTimestamp(bill.ctime ?: 0L))
            bill.utime?.takeIf { it > 0L }?.let { BillDetailRow("更新时间", formatWalletTimestamp(it)) }
            bill.note?.takeIf { it.isNotBlank() }?.let { BillDetailRow("备注", it) }
            bill.msg?.takeIf { it.isNotBlank() }?.let { BillDetailRow("说明", it) }

            Spacer(modifier = Modifier.height(4.dp))

            FilledTonalButton(
                onClick = onDismiss,
                shape = shapes.buttonShape,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(46.dp),
            ) {
                Text("关闭")
            }
        }
    }
}

@Composable
private fun BillDetailRow(label: String, value: String) {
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
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
