package com.cloudora.app.ui.screens

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Payment
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Gavel
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PhotoLibrary
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudora.app.pay.AlipayLauncher
import com.cloudora.app.ui.theme.CloudoraThemeConfig
import com.cloudora.app.ui.theme.ExpressiveHeroCard
import com.cloudora.app.ui.theme.ExpressiveIconBadge
import com.cloudora.app.ui.theme.ExpressiveTonalCard
import com.cloudora.app.ui.theme.LocalExpressiveShapes
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.model.CollectingAccountSettingInfo
import com.cloudora.kmp.model.PGAgreementType
import java.io.File
import java.io.FileOutputStream
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AlipayPgaScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
    themeConfig: CloudoraThemeConfig = CloudoraThemeConfig(),
    onOpenThemeCustomizer: () -> Unit = {},
    onLogout: () -> Unit,
) {
    val context = LocalContext.current

    LaunchedEffect(Unit) {
        if (uiState.masterData == null) {
            viewModel.loadMaster()
        }
        if (uiState.taskData == null) {
            viewModel.loadPoints()
        }
    }

    val inferredEid = uiState.masterData?.favos?.firstOrNull()?.ep?.id?.takeIf { it.isNotBlank() }
        ?: uiState.walletReq?.aw?.ep?.id?.takeIf { it.isNotBlank() }
        ?: uiState.walletReq?.eps?.firstOrNull()?.ep?.id?.takeIf { it.isNotBlank() }
        ?: uiState.currentDeviceDetail?.device?.ep?.id?.takeIf { it.isNotBlank() }
        ?: uiState.lastQrResult?.dev?.ep?.id?.takeIf { it.isNotBlank() }
        ?: viewModel.sessionStore.eid.takeIf { it.isNotBlank() }
        ?: ""
    var eidText by rememberSaveable { mutableStateOf(inferredEid) }
    var showUnsignDialog by remember { mutableStateOf(false) }
    var showEditProfileDialog by remember { mutableStateOf(false) }
    var showDisclaimerDialog by remember { mutableStateOf(false) }
    var editingNickname by rememberSaveable { mutableStateOf("") }
    var actionFeedback by remember { mutableStateOf<String?>(null) }

    val avatarPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        if (uri != null) {
            val savedPath = saveAvatarToInternalStorage(context, uri)
            if (savedPath != null) {
                viewModel.setLocalAvatarPath(savedPath)
            } else {
                actionFeedback = "读取或保存头像图片失败"
            }
        }
    }

    LaunchedEffect(inferredEid) {
        if (eidText.isBlank() && inferredEid.isNotBlank()) {
            eidText = inferredEid
        }
    }

    val activeEid = eidText.trim()

    LaunchedEffect(activeEid) {
        viewModel.loadPgaInfo(activeEid.ifBlank { null })
    }

    fun launchAlipayAuth(signStr: String) {
        val activity = context.findPgaActivity()
        if (activity != null) {
            AlipayLauncher.launchPgaOpenAuthSdk(activity, signStr) { res ->
                viewModel.onAlipayPgaAuthFinished(res, activeEid)
                actionFeedback = if (res.isSuccess) {
                    "支付宝代付签约成功"
                } else {
                    "签约回调 (${res.resultCode})：${res.memo.ifBlank { "请确认签约结果" }}"
                }
            }
        } else {
            val result = AlipayLauncher.launchPgaSignString(context, signStr)
            actionFeedback = result.fold(
                onSuccess = { "已拉起支付宝授权签约" },
                onFailure = { it.message ?: "拉起支付宝授权签约失败" },
            )
        }
    }

    if (showUnsignDialog) {
        AlertDialog(
            onDismissRequest = { showUnsignDialog = false },
            title = { Text("确认解除代扣签约") },
            text = {
                Text("解除后将无法自动通过支付宝免密/代扣结算，确定继续解除签约吗？")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showUnsignDialog = false
                        viewModel.unsignPga(activeEid)
                    },
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.error,
                        contentColor = MaterialTheme.colorScheme.onError,
                    ),
                ) {
                    Text("确认解约")
                }
            },
            dismissButton = {
                TextButton(onClick = { showUnsignDialog = false }) {
                    Text("取消")
                }
            },
        )
    }

    val masterData = uiState.masterData
    val account = masterData?.account
    val cas = account?.accountSettingInfo
    val uid = viewModel.sessionStore.uid.ifBlank { account?.id ?: "--" }
    val phone = account?.phone?.takeIf { it.isNotBlank() }
        ?: viewModel.sessionStore.phone.ifBlank { "--" }
    val baseUrl = uiState.baseUrl.ifBlank { viewModel.sessionStore.baseUrl }
    val nickname = account?.name?.takeIf { it.isNotBlank() } ?: "未设置昵称"
    val isAlipayBound = !cas?.oid.isNullOrBlank()
    val personalScoreText = uiState.taskData?.accScoreRsp?.score
        ?.toDoubleOrNull()
        ?.toLong()
        ?.toString()
        ?: "--"

    if (showDisclaimerDialog) {
        AlertDialog(
            onDismissRequest = { showDisclaimerDialog = false },
            title = { Text("免责声明") },
            text = {
                Text(
                    "1. 本项目为第三方独立开源学习与研究项目，与原厂及其关联公司无任何隶属、授权或合作关系。\n\n" +
                        "2. 本软件按“现状”提供，不提供任何明示或暗示的担保。因使用本软件产生的账号风险、资金交易及服务异常均由使用者自行承担。\n\n" +
                        "3. 严禁将本项目用于任何商业盈利、恶意攻击或违反当地法律法规的用途，请在合规范围内使用。",
                    style = MaterialTheme.typography.bodySmall,
                )
            },
            confirmButton = {
                Button(
                    onClick = { showDisclaimerDialog = false },
                    shape = LocalExpressiveShapes.current.buttonShape,
                ) {
                    Text("我已知晓")
                }
            },
        )
    }

    if (showEditProfileDialog) {
        AlertDialog(
            onDismissRequest = { showEditProfileDialog = false },
            title = { Text("编辑个人资料") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        UserAvatar(
                            img = account?.img,
                            baseUrl = baseUrl,
                            name = editingNickname.ifBlank { nickname },
                            size = 56.dp,
                            localAvatarPath = uiState.localAvatarPath,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilledTonalButton(
                                onClick = {
                                    avatarPickerLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                shape = LocalExpressiveShapes.current.buttonShape,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PhotoLibrary,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("更换本地头像")
                            }
                            if (uiState.localAvatarPath.isNotBlank()) {
                                TextButton(
                                    onClick = { viewModel.setLocalAvatarPath(null) },
                                ) {
                                    Text("恢复账号原头像")
                                }
                            }
                        }
                    }

                    OutlinedTextField(
                        value = editingNickname,
                        onValueChange = { editingNickname = it },
                        label = { Text("账号昵称（同步服务端）") },
                        singleLine = true,
                        shape = LocalExpressiveShapes.current.inputShape,
                        modifier = Modifier.fillMaxWidth(),
                    )

                    Text(
                        text = "提示：昵称会通过 /api/v1/acc/upt 同步到服务端；官方服务端未开放头像上传接口，自定义头像仅保存在本机客户端。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.updateNickname(editingNickname) {
                            showEditProfileDialog = false
                        }
                    },
                    enabled = editingNickname.isNotBlank() && !uiState.isLoading,
                    shape = LocalExpressiveShapes.current.buttonShape,
                ) {
                    Text("保存昵称")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEditProfileDialog = false }) {
                    Text("关闭")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("支付宝代付 / 我的") },
                actions = {
                    IconButton(
                        onClick = {
                            viewModel.loadMaster()
                            viewModel.loadPgaInfo(activeEid.ifBlank { null })
                        },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新资料与代付状态",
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
                // Rich Profile & Account Info Card
                ExpressiveHeroCard(
                    containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    contentColor = MaterialTheme.colorScheme.onSecondaryContainer,
                    accentColor = MaterialTheme.colorScheme.primary,
                ) {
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
                            Text(
                                text = "个人资料与账号信息",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            FilledTonalButton(
                                onClick = {
                                    editingNickname = account?.name.orEmpty()
                                    showEditProfileDialog = true
                                },
                                shape = LocalExpressiveShapes.current.buttonShape,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Edit,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("编辑资料")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            UserAvatar(
                                img = account?.img,
                                baseUrl = baseUrl,
                                name = nickname,
                                size = 60.dp,
                                localAvatarPath = uiState.localAvatarPath,
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp),
                            ) {
                                Text(
                                    text = nickname,
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                                Text(
                                    text = maskPgaPhone(phone),
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = if (isAlipayBound) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceVariant
                                },
                            ) {
                                Text(
                                    text = if (isAlipayBound) "已绑支付宝" else "未绑支付宝",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Medium,
                                    color = if (isAlipayBound) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                )
                            }
                        }

                        HorizontalDivider()

                        PgaInfoRow(label = "用户 UID", value = uid)
                        PgaInfoRow(label = "支付宝绑定", value = formatAlipayBindSummary(cas))
                        PgaInfoRow(
                            label = "个人积分",
                            value = personalScoreText,
                        )
                        PgaInfoRow(
                            label = "积分抵扣",
                            value = if (account?.useScore == 1) "已开启" else "未开启",
                        )
                        PgaInfoRow(
                            label = "欠费余额",
                            value = "¥${formatPgaAmount(account?.arrear ?: 0.0)}",
                        )
                        PgaInfoRow(label = "服务地址", value = baseUrl)

                        Spacer(modifier = Modifier.height(2.dp))

                        OutlinedButton(
                            onClick = onLogout,
                            modifier = Modifier.fillMaxWidth(),
                            colors = ButtonDefaults.outlinedButtonColors(
                                contentColor = MaterialTheme.colorScheme.error,
                            ),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.Logout,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("退出登录")
                        }
                    }
                }

                // PGA Error Card if any
                uiState.pgaError?.let { pgaError ->
                    ElevatedCard(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.elevatedCardColors(
                            containerColor = MaterialTheme.colorScheme.errorContainer,
                            contentColor = MaterialTheme.colorScheme.onErrorContainer,
                        ),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.ErrorOutline,
                                contentDescription = null,
                            )
                            Text(
                                text = pgaError,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                // Enterprise ID selector & PGA Status Card
                ElevatedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            text = "支付宝代扣签约",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = eidText,
                                onValueChange = { eidText = it },
                                label = { Text("机构 EID（可选查询）") },
                                placeholder = { Text("输入机构 ID 查询签约状态") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            FilledTonalButton(
                                onClick = {
                                    viewModel.loadPgaInfo(activeEid.ifBlank { null })
                                },
                                enabled = !uiState.isLoading,
                                shape = LocalExpressiveShapes.current.buttonShape,
                            ) {
                                Text("查询")
                            }
                        }

                        HorizontalDivider()

                        val pgaStatus = uiState.pgaStatus
                        PgaInfoRow(
                            label = "签约状态",
                            value = pgaStatus?.let { pgaStatusLabel(it.status) } ?: "未查询",
                        )
                        pgaStatus?.code?.takeIf { it.isNotBlank() }?.let { code ->
                            PgaInfoRow(label = "签约码 (Code)", value = code)
                        }
                        pgaStatus?.appId?.takeIf { it.isNotBlank() }?.let { appId ->
                            PgaInfoRow(label = "AppID", value = appId)
                        }

                        if (uiState.pgaChannels.isNotEmpty()) {
                            HorizontalDivider()
                            Text(
                                text = "机构支持签约渠道",
                                style = MaterialTheme.typography.labelLarge,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            uiState.pgaChannels.forEach { channel ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = channel.name ?: "代付渠道",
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
                                            text = "type=${channel.type ?: "-"}",
                                            style = MaterialTheme.typography.labelSmall,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }
                        }

                        // Always enabled when not loading (sign-pga does not require eid)
                        val alipayChannelType = uiState.pgaChannels
                            .firstOrNull { ch ->
                                ch.type == PGAgreementType.ALIPAY ||
                                    ch.name.orEmpty().contains("支付宝")
                            }
                            ?.type
                            ?: PGAgreementType.ALIPAY

                        Button(
                            onClick = {
                                actionFeedback = null
                                viewModel.signAlipayPgaAndLaunch(type = alipayChannelType) { data ->
                                    val sign = data.sign?.takeIf { it.isNotBlank() }
                                    val code = data.code?.takeIf { it.isNotBlank() }
                                    when {
                                        sign != null -> launchAlipayAuth(sign)
                                        code != null -> {
                                            val result = AlipayLauncher.launchPgaMiniProgram(context, code)
                                            actionFeedback = result.fold(
                                                onSuccess = { "已拉起支付宝小程序签约" },
                                                onFailure = { it.message ?: "拉起支付宝小程序失败" },
                                            )
                                        }
                                        else -> {
                                            actionFeedback = "服务端未返回可跳转的签约参数"
                                        }
                                    }
                                }
                            },
                            enabled = !uiState.isLoading,
                            shape = LocalExpressiveShapes.current.buttonShape,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.Payment,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("立即签约支付宝代付")
                        }

                        FilledTonalButton(
                            onClick = {
                                val pgaCode = uiState.pgaStatus?.code?.takeIf { it.isNotBlank() }
                                    ?: uiState.pgaSignResult?.code?.takeIf { it.isNotBlank() }
                                val result = if (pgaCode != null) {
                                    AlipayLauncher.launchPgaMiniProgram(context, pgaCode)
                                } else {
                                    AlipayLauncher.launchCloudoraMiniProgram(context)
                                }
                                actionFeedback = result.fold(
                                    onSuccess = { "已打开官方支付宝小程序，请在小程序内完成绑定/签约后返回刷新" },
                                    onFailure = { it.message ?: "打开支付宝小程序失败" },
                                )
                            },
                            enabled = !uiState.isLoading,
                            shape = LocalExpressiveShapes.current.buttonShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("通过支付宝小程序绑定 / 签约")
                        }

                        OutlinedButton(
                            onClick = { showUnsignDialog = true },
                            enabled = !uiState.isLoading,
                            shape = LocalExpressiveShapes.current.buttonShape,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Icon(
                                imageVector = Icons.Filled.LinkOff,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp),
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("解除代扣签约")
                        }
                    }
                }

                // Sign Result Card
                uiState.pgaSignResult?.let { signResult ->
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
                                text = "支付宝签约参数",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )

                            val code = signResult.code?.takeIf { it.isNotBlank() }
                            val sign = signResult.sign?.takeIf { it.isNotBlank() }

                            if (sign != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = sign,
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        maxLines = 4,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = { launchAlipayAuth(sign) },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("打开支付宝授权签约")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            AlipayLauncher.copyToClipboard(context, "PGA Sign", sign)
                                            actionFeedback = "已复制授权签约参数到剪贴板"
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "复制授权参数",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            if (code != null) {
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    contentColor = MaterialTheme.colorScheme.onSurface,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        text = "PGA Code: $code",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontFamily = FontFamily.Monospace,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Button(
                                        onClick = {
                                            val result = AlipayLauncher.launchPgaMiniProgram(context, code)
                                            actionFeedback = result.fold(
                                                onSuccess = { "已拉起支付宝小程序签约" },
                                                onFailure = { it.message ?: "拉起支付宝小程序失败" },
                                            )
                                        },
                                        modifier = Modifier.weight(1f),
                                    ) {
                                        Icon(
                                            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                            contentDescription = null,
                                            modifier = Modifier.size(16.dp),
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("打开支付宝小程序签约")
                                    }
                                    FilledTonalButton(
                                        onClick = {
                                            AlipayLauncher.copyToClipboard(context, "PGA Code", code)
                                            actionFeedback = "已复制签约码到剪贴板"
                                        },
                                    ) {
                                        Icon(
                                            imageVector = Icons.Filled.ContentCopy,
                                            contentDescription = "复制签约码",
                                            modifier = Modifier.size(16.dp),
                                        )
                                    }
                                }
                            }

                            if (code == null && sign == null) {
                                Text(
                                    text = "服务端未返回可跳转的签约码或授权参数。",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }

                            actionFeedback?.let { feedback ->
                                Text(
                                    text = feedback,
                                    style = MaterialTheme.typography.bodySmall,
                                    fontWeight = FontWeight.Medium,
                                )
                            }
                        }
                    }
                }

                // Material 3 Expressive Theme Customizer Card
                ExpressiveTonalCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    onClick = onOpenThemeCustomizer,
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            modifier = Modifier.weight(1f),
                        ) {
                            ExpressiveIconBadge(
                                icon = Icons.Rounded.Palette,
                                contentDescription = "主题外观",
                                size = 44.dp,
                                scalloped = true,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Material 3 Expressive 外观",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${if (themeConfig.dynamicColor) "壁纸取色" else themeConfig.palette.displayName} · ${themeConfig.shapeStyle.displayName} · ${themeConfig.darkMode.displayName}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        FilledTonalButton(
                            onClick = onOpenThemeCustomizer,
                            shape = LocalExpressiveShapes.current.buttonShape,
                        ) {
                            Text("切换")
                        }
                    }
                }

                // Open-source Repository & Disclaimer Card
                val repoUrl = "https://github.com/KazemiyaMione/cloudora-kmp"
                ExpressiveTonalCard(
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                        ) {
                            ExpressiveIconBadge(
                                icon = Icons.Rounded.Code,
                                contentDescription = "开源仓库",
                                size = 44.dp,
                                containerColor = MaterialTheme.colorScheme.tertiaryContainer,
                                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                                scalloped = true,
                            )
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "关于与开源仓库",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = repoUrl,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.primary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilledTonalButton(
                                onClick = {
                                    runCatching {
                                        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(repoUrl))
                                        context.startActivity(intent)
                                    }.onFailure {
                                        actionFeedback = "无法打开浏览器，请点击复制链接"
                                    }
                                },
                                shape = LocalExpressiveShapes.current.buttonShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("GitHub")
                            }

                            OutlinedButton(
                                onClick = {
                                    AlipayLauncher.copyToClipboard(context, "Cloudora KMP Repo", repoUrl)
                                    actionFeedback = "已复制仓库地址"
                                },
                                shape = LocalExpressiveShapes.current.buttonShape,
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(
                                    imageVector = Icons.Filled.ContentCopy,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("复制")
                            }

                            OutlinedButton(
                                onClick = { showDisclaimerDialog = true },
                                shape = LocalExpressiveShapes.current.buttonShape,
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Gavel,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("免责")
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PgaInfoRow(label: String, value: String) {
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
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private tailrec fun Context.findPgaActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findPgaActivity()
    else -> null
}

private fun formatAlipayBindSummary(cas: CollectingAccountSettingInfo?): String {
    val oid = cas?.oid?.trim().orEmpty()
    if (oid.isEmpty()) return "未绑定"
    val maskedOid = if (oid.length > 8) "${oid.take(4)}****${oid.takeLast(4)}" else oid
    val parts = mutableListOf(maskedOid)
    cas?.pkPn?.trim()?.takeIf { it.isNotEmpty() }?.let { parts.add(maskPgaPhone(it)) }
    cas?.status?.let { status ->
        parts.add(
            when (status) {
                1 -> "正常"
                0 -> "未生效"
                else -> "状态 $status"
            },
        )
    }
    return parts.joinToString(" · ")
}

private fun formatPgaAmount(value: Double): String = String.format(Locale.US, "%.2f", value)

private fun pgaStatusLabel(status: Int): String = when (status) {
    0 -> "未签约 (0)"
    1 -> "已签约 (1)"
    2 -> "签约处理中 (2)"
    else -> "状态 $status"
}

private fun maskPgaPhone(phone: String): String {
    val clean = phone.trim()
    return if (clean.length >= 7) "${clean.take(3)}****${clean.takeLast(4)}" else clean
}

private fun saveAvatarToInternalStorage(context: Context, uri: Uri): String? = runCatching {
    val original = context.contentResolver.openInputStream(uri)?.use { stream ->
        BitmapFactory.decodeStream(stream)
    } ?: return@runCatching null

    val maxSide = 512
    val scale = minOf(1f, maxSide.toFloat() / maxOf(original.width, original.height).coerceAtLeast(1))
    val target = if (scale < 1f) {
        Bitmap.createScaledBitmap(
            original,
            (original.width * scale).toInt().coerceAtLeast(1),
            (original.height * scale).toInt().coerceAtLeast(1),
            true,
        )
    } else {
        original
    }

    val outFile = File(context.filesDir, "custom_avatar_${System.currentTimeMillis()}.jpg")
    context.filesDir.listFiles { file ->
        file.name.startsWith("custom_avatar_") && file.name.endsWith(".jpg")
    }?.forEach { it.delete() }

    FileOutputStream(outFile).use { fos ->
        target.compress(Bitmap.CompressFormat.JPEG, 88, fos)
    }
    if (target !== original) original.recycle()
    outFile.absolutePath
}.getOrNull()
