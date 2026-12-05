package com.cloudora.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Receipt
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudora.app.pay.AlipayLauncher
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.model.ProductInfo
import com.cloudora.kmp.points.PointsDeduction
import java.util.Locale
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RechargeScreen(
    eid: String,
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    LaunchedEffect(eid) {
        viewModel.clearRechargeDraft()
        viewModel.loadProducts(eid)
        viewModel.loadPoints()
    }

    var selectedProductId by rememberSaveable(eid) { mutableStateOf<String?>(null) }
    var launchFeedback by remember { mutableStateOf<String?>(null) }
    // 小额自定义充值
    var customMode by rememberSaveable(eid) { mutableStateOf(false) }
    var customAmountText by rememberSaveable(eid) { mutableStateOf("") }

    val products = uiState.products
    val defaultIndexedProduct = products.withIndex().firstOrNull { (_, item) ->
        (item.curPrice ?: 0.0) > 0.0
    } ?: products.withIndex().firstOrNull()
    val defaultProductKey = defaultIndexedProduct?.let { (index, item) ->
        item.id ?: "idx_$index"
    }

    val selectedProduct = products.withIndex().firstOrNull { (index, item) ->
        (item.id ?: "idx_$index") == selectedProductId
    }?.value ?: defaultIndexedProduct?.value
    val selectedPrice = selectedProduct?.curPrice ?: 0.0
    val canSubmitFixedAmount = selectedProduct != null && selectedPrice > 0.0

    val pointsBalance = uiState.taskData?.accScoreRsp?.score?.toLongOrNull() ?: 0L
    val customAmount = customAmountText.trim().toDoubleOrNull()
    val canSubmitCustomAmount = selectedProduct != null &&
        customAmount != null && customAmount >= 0.01 && customAmount <= 10_000.0

    LaunchedEffect(products) {
        if (selectedProductId == null && defaultProductKey != null) {
            selectedProductId = defaultProductKey
        }
    }

    fun launchAlipayPayment(orderInfo: String) {
        scope.launch {
            val act = context.findActivity()
            if (act != null) {
                val res = AlipayLauncher.payWithAlipaySdk(act, orderInfo)
                viewModel.onAlipayPayFinished(res)
                launchFeedback = when {
                    res.isSuccess -> "支付宝支付成功"
                    res.resultStatus == "6001" -> "已取消支付"
                    else -> "支付未完成 (${res.resultStatus})：${res.memo.ifBlank { "请稍后刷新账单确认" }}"
                }
            } else {
                launchFeedback = AlipayLauncher.launchOrderInfoOrCopy(context, orderInfo)
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("钱包充值") },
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
                        onClick = { viewModel.loadProducts(eid) },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新套餐",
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
                Text(
                    text = "机构编号：$eid",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )

                RechargePointsHint(
                    points = pointsBalance,
                    uid = uiState.uid,
                    onOpenVoucher = { uid ->
                        AlipayLauncher.launchPointsVoucher(context, uid).fold(
                            onSuccess = { launchFeedback = "已打开支付宝积分代金券页面" },
                            onFailure = { launchFeedback = it.message ?: "打开支付宝失败" },
                        )
                    },
                )

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = !customMode,
                        onClick = { customMode = false },
                        label = { Text("套餐充值") },
                    )
                    FilterChip(
                        selected = customMode,
                        onClick = { customMode = true },
                        label = { Text("自定义小额") },
                    )
                }

                Text(
                    text = if (customMode) "1. 输入充值金额" else "1. 选择充值套餐",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )

                if (!customMode) {
                uiState.productsError?.let { errorMsg ->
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
                                    text = "充值套餐加载失败",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }
                            Text(
                                text = errorMsg,
                                style = MaterialTheme.typography.bodySmall,
                            )
                            Button(
                                onClick = { viewModel.loadProducts(eid) },
                                enabled = !uiState.isLoading,
                            ) {
                                Text("重试")
                            }
                        }
                    }
                }

                if (products.isEmpty() && uiState.productsError == null) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Text(
                                text = "暂无可用充值套餐",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "请点击右上角刷新重试，或确认机构编号是否正确。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else if (products.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        products.forEachIndexed { index, product ->
                            val key = product.id ?: "idx_$index"
                            val isSelected = (selectedProductId ?: defaultProductKey) == key
                            ProductPackageCard(
                                product = product,
                                selected = isSelected,
                                onSelect = { selectedProductId = key },
                            )
                        }
                    }
                }

                if (selectedProduct != null && !canSubmitFixedAmount) {
                    Text(
                        text = "请选择固定金额套餐",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        fontWeight = FontWeight.Medium,
                    )
                }
                }

                if (customMode) {
                    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            OutlinedTextField(
                                value = customAmountText,
                                onValueChange = { raw ->
                                    customAmountText = raw.filter { ch ->
                                        ch.isDigit() || ch == '.'
                                    }.take(8)
                                },
                                singleLine = true,
                                label = { Text("充值金额（元）") },
                                placeholder = { Text("例如 5") },
                                supportingText = {
                                    Text(
                                        if (customAmount == null || customAmount <= 0.0) {
                                            "最低 0.01 元，套餐仅作为账单商品引用"
                                        } else {
                                            "将支付 ¥${formatRechargePrice(customAmount)}"
                                        },
                                    )
                                },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Text(
                                text = "快捷金额",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                listOf(1.0, 5.0, 10.0, 20.0, 50.0).forEach { quick ->
                                    OutlinedButton(
                                        onClick = { customAmountText = formatRechargePrice(quick) },
                                        modifier = Modifier.weight(1f),
                                        contentPadding = PaddingValues(0.dp),
                                    ) {
                                        Text("¥${formatRechargePrice(quick)}")
                                    }
                                }
                            }

                            Text(
                                text = "说明：账单由服务端创建（/bill/save 的 payment 字段），" +
                                    "金额异常时服务端可能拒绝，请以返回结果为准。",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }

                // Primary CTA: one-tap Alipay SDK recharge
                Button(
                    onClick = {
                        selectedProduct?.let { prod ->
                            launchFeedback = null
                            if (customMode) {
                                val amount = customAmount
                                if (amount != null) {
                                    viewModel.rechargeCustomAmount(eid, prod, amount) { orderInfo ->
                                        launchAlipayPayment(orderInfo)
                                    }
                                }
                            } else {
                                viewModel.rechargeAndPayWithAlipay(eid, prod) { orderInfo ->
                                    launchAlipayPayment(orderInfo)
                                }
                            }
                        }
                    },
                    enabled = (if (customMode) canSubmitCustomAmount else canSubmitFixedAmount) &&
                        !uiState.isLoading,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Payment,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (customMode) {
                            "支付宝充值 ¥${formatRechargePrice(customAmount ?: 0.0)}"
                        } else if (selectedPrice > 0.0) {
                            "支付宝立即充值 ¥${formatRechargePrice(selectedPrice)}"
                        } else {
                            "支付宝立即充值"
                        },
                    )
                }

                // Step-by-step secondary control
                OutlinedButton(
                    onClick = {
                        selectedProduct?.let { prod ->
                            launchFeedback = null
                            viewModel.createBillAndLoadChannels(
                                eid = eid,
                                product = prod,
                                customPayment = if (customMode) customAmount else null,
                            )
                        }
                    },
                    enabled = (if (customMode) canSubmitCustomAmount else canSubmitFixedAmount) &&
                        !uiState.isLoading,
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(
                        imageVector = Icons.Filled.Receipt,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("分步操作：仅创建充值账单")
                }

                // Step 2: Bill created & channels loaded
                uiState.createdBillId?.let { billId ->
                    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            Text(
                                text = "2. 充值账单与支付渠道",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "账单号：$billId",
                                style = MaterialTheme.typography.bodyMedium,
                                fontFamily = FontFamily.Monospace,
                            )

                            if (uiState.payChannels.isNotEmpty()) {
                                HorizontalDivider()
                                Text(
                                    text = "可用支付渠道",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                uiState.payChannels.forEach { channel ->
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = channel.name ?: "渠道 #${channel.type}",
                                                style = MaterialTheme.typography.bodyMedium,
                                                fontWeight = FontWeight.Medium,
                                            )
                                            channel.desc?.takeIf { it.isNotBlank() }?.let { desc ->
                                                Text(
                                                    text = desc,
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(8.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant,
                                        ) {
                                            Text(
                                                text = "type=${channel.type}",
                                                style = MaterialTheme.typography.labelSmall,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }
                            }

                            FilledTonalButton(
                                onClick = {
                                    launchFeedback = null
                                    viewModel.prepayAlipay(billId)
                                },
                                enabled = !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Payment,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("获取支付宝预支付参数")
                            }
                        }
                    }
                }

                // Step 3: OrderInfo ready — re-launch Alipay SDK or copy orderInfo
                uiState.prepayOrderInfo?.let { orderInfo ->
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
                            Text(
                                text = "3. 支付宝支付参数已就绪",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )

                            Surface(
                                shape = RoundedCornerShape(8.dp),
                                color = MaterialTheme.colorScheme.surface,
                                contentColor = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = orderInfo,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontFamily = FontFamily.Monospace,
                                    maxLines = 5,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }

                            Button(
                                onClick = { launchAlipayPayment(orderInfo) },
                                enabled = !uiState.isLoading,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.Payment,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp),
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("重新拉起支付宝 SDK")
                            }

                            FilledTonalButton(
                                onClick = {
                                    AlipayLauncher.copyToClipboard(context, "Alipay OrderInfo", orderInfo)
                                    launchFeedback = "已复制订单参数到剪贴板"
                                },
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("复制订单参数")
                            }

                            launchFeedback?.let { feedback ->
                                Text(
                                    text = feedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProductPackageCard(
    product: ProductInfo,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val curPrice = product.curPrice ?: 0.0
    val ogiPrice = product.ogiPrice ?: 0.0

    val border = if (selected) {
        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
    } else {
        BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant)
    }

    OutlinedCard(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect),
        border = border,
        colors = CardDefaults.outlinedCardColors(
            containerColor = if (selected) {
                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
            } else {
                MaterialTheme.colorScheme.surface
            },
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "已选中",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                    Text(
                        text = product.name?.takeIf { it.isNotBlank() } ?: "充值套餐",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                product.desc?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = if (curPrice < 0.0) {
                        "自定义金额"
                    } else {
                        "¥${formatRechargePrice(curPrice)}"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
                if (ogiPrice > curPrice && curPrice > 0.0) {
                    Text(
                        text = "赠送 ¥${formatRechargePrice(ogiPrice - curPrice)}",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

private fun formatRechargePrice(value: Double): String = String.format(Locale.US, "%.2f", value)

@Composable
private fun RechargePointsHint(
    points: Long,
    uid: String,
    onOpenVoucher: (String) -> Unit,
) {
    val cents = PointsDeduction.pointsToCents(points)
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "积分抵扣",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = PointsDeduction.describe(points),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FilledTonalButton(
                onClick = { onOpenVoucher(uid) },
                enabled = points > 0L && uid.isNotBlank(),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Text(
                    if (cents > 0L) {
                        "去支付宝领取代金券（可抵 ${PointsDeduction.formatCents(cents)} 元）"
                    } else {
                        "去支付宝查看代金券"
                    },
                )
            }
        }
    }
}
