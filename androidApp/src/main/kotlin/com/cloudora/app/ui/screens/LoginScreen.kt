package com.cloudora.app.ui.screens

import android.graphics.BitmapFactory
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.PhoneAndroid
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.WaterDrop
import androidx.compose.material3.Button
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.network.CloudoraConfig
import kotlinx.coroutines.delay

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun LoginScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
) {
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    // Tab 0: SMS login
    var phone by rememberSaveable { mutableStateOf("") }
    var captchaCode by rememberSaveable { mutableStateOf("") }
    var smsCode by rememberSaveable { mutableStateOf("") }
    var smsCooldown by remember { mutableIntStateOf(0) }

    // Tab 1: Token login
    var token by rememberSaveable { mutableStateOf("") }
    var uid by rememberSaveable { mutableStateOf("") }

    // Server environment
    var customUrl by rememberSaveable(uiState.baseUrl) { mutableStateOf(uiState.baseUrl) }
    var showCustomUrlInput by rememberSaveable {
        mutableStateOf(
            uiState.baseUrl != CloudoraConfig.DEFAULT_BASE_URL &&
                uiState.baseUrl != CloudoraConfig.BACKUP_BASE_URL,
        )
    }

    val captchaBitmap = remember(uiState.captchaImage) {
        uiState.captchaImage?.bytes?.let { bytes ->
            runCatching {
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size)?.asImageBitmap()
            }.getOrNull()
        }
    }

    LaunchedEffect(uiState.baseUrl) {
        viewModel.refreshCaptcha()
    }

    LaunchedEffect(uiState.captchaImage?.nonce) {
        if (uiState.captchaImage != null) {
            captchaCode = ""
        }
    }

    LaunchedEffect(uiState.statusMessage) {
        if (uiState.statusMessage?.contains("验证码已发送") == true) {
            smsCooldown = 60
        }
    }

    LaunchedEffect(smsCooldown) {
        if (smsCooldown > 0) {
            delay(1000L)
            smsCooldown -= 1
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 20.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(
                    imageVector = Icons.Rounded.WaterDrop,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(40.dp),
                )
                Column {
                    Text(
                        text = "Cloudora",
                        style = MaterialTheme.typography.headlineMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        text = "选择登录方式并连接您的个人账户",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (uiState.errorMessage != null) {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.errorContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = uiState.errorMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.clearMessages() }) {
                            Text("关闭")
                        }
                    }
                }
            }

            if (uiState.statusMessage != null) {
                ElevatedCard(
                    colors = CardDefaults.elevatedCardColors(
                        containerColor = MaterialTheme.colorScheme.secondaryContainer,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Text(
                            text = uiState.statusMessage,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = { viewModel.clearMessages() }) {
                            Text("知道了")
                        }
                    }
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    PrimaryTabRow(selectedTabIndex = selectedTab) {
                        Tab(
                            selected = selectedTab == 0,
                            onClick = { selectedTab = 0 },
                            text = { Text("验证码登录/注册") },
                            icon = { Icon(Icons.Rounded.PhoneAndroid, contentDescription = null) },
                        )
                        Tab(
                            selected = selectedTab == 1,
                            onClick = { selectedTab = 1 },
                            text = { Text("Token 直连") },
                            icon = { Icon(Icons.Rounded.Key, contentDescription = null) },
                        )
                    }

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        if (selectedTab == 0) {
                            OutlinedTextField(
                                value = phone,
                                onValueChange = { phone = it },
                                label = { Text("手机号") },
                                placeholder = { Text("请输入 11 位手机号") },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = captchaCode,
                                    onValueChange = { captchaCode = it },
                                    label = { Text("图形验证码") },
                                    placeholder = { Text("输入右侧字符") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1f),
                                )

                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.surfaceContainerHighest,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier
                                        .width(128.dp)
                                        .height(52.dp)
                                        .clip(RoundedCornerShape(8.dp))
                                        .clickable(enabled = !uiState.isCaptchaLoading) {
                                            viewModel.refreshCaptcha()
                                        },
                                ) {
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        when {
                                            uiState.isCaptchaLoading -> {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(22.dp),
                                                    strokeWidth = 2.dp,
                                                )
                                            }
                                            captchaBitmap != null -> {
                                                Image(
                                                    bitmap = captchaBitmap,
                                                    contentDescription = "点击刷新图形验证码",
                                                    contentScale = ContentScale.Fit,
                                                    modifier = Modifier
                                                        .fillMaxSize()
                                                        .padding(4.dp),
                                                )
                                            }
                                            else -> {
                                                Text(
                                                    text = if (uiState.captchaImage == null) "点击获取" else "刷新",
                                                    style = MaterialTheme.typography.labelMedium,
                                                    color = MaterialTheme.colorScheme.primary,
                                                )
                                            }
                                        }
                                    }
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                OutlinedTextField(
                                    value = smsCode,
                                    onValueChange = { smsCode = it },
                                    label = { Text("短信验证码") },
                                    placeholder = { Text("输入验证码") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                )

                                OutlinedButton(
                                    onClick = {
                                        if (phone.isNotBlank() && captchaCode.isNotBlank()) {
                                            viewModel.sendSmsCode(phone, captchaCode)
                                        }
                                    },
                                    enabled = !uiState.isLoading &&
                                        !uiState.isCaptchaLoading &&
                                        smsCooldown == 0 &&
                                        phone.isNotBlank() &&
                                        captchaCode.isNotBlank() &&
                                        uiState.captchaImage != null,
                                    modifier = Modifier.height(54.dp),
                                ) {
                                    Text(
                                        text = if (smsCooldown > 0) "${smsCooldown}s" else "获取验证码",
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = { viewModel.loginWithCode(phone, smsCode) },
                                enabled = !uiState.isLoading && phone.isNotBlank() && smsCode.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text("登录 / 注册")
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = token,
                                onValueChange = { token = it },
                                label = { Text("Authorization Token") },
                                placeholder = { Text("输入现有会话 Token") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            OutlinedTextField(
                                value = uid,
                                onValueChange = { uid = it },
                                label = { Text("用户 UID") },
                                placeholder = { Text("输入对应用户 ID") },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                            )

                            Spacer(modifier = Modifier.height(4.dp))

                            Button(
                                onClick = { viewModel.loginWithToken(token, uid) },
                                enabled = !uiState.isLoading && token.isNotBlank() && uid.isNotBlank(),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(48.dp),
                            ) {
                                if (uiState.isLoading) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Text("验证并登录")
                                }
                            }
                        }
                    }
                }
            }

            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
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
                            imageVector = Icons.Rounded.Public,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "服务器环境",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }

                    Text(
                        text = "当前地址：${uiState.baseUrl}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )

                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        FilterChip(
                            selected = !showCustomUrlInput && uiState.baseUrl == CloudoraConfig.DEFAULT_BASE_URL,
                            onClick = {
                                showCustomUrlInput = false
                                customUrl = CloudoraConfig.DEFAULT_BASE_URL
                                viewModel.setBaseUrl(CloudoraConfig.DEFAULT_BASE_URL)
                            },
                            label = { Text("i.ilife798.com") },
                        )
                        FilterChip(
                            selected = !showCustomUrlInput && uiState.baseUrl == CloudoraConfig.BACKUP_BASE_URL,
                            onClick = {
                                showCustomUrlInput = false
                                customUrl = CloudoraConfig.BACKUP_BASE_URL
                                viewModel.setBaseUrl(CloudoraConfig.BACKUP_BASE_URL)
                            },
                            label = { Text("i.hnkzy.com") },
                        )
                        FilterChip(
                            selected = showCustomUrlInput,
                            onClick = { showCustomUrlInput = true },
                            label = { Text("自定义地址") },
                        )
                    }

                    if (showCustomUrlInput) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = customUrl,
                                onValueChange = { customUrl = it },
                                label = { Text("自定义 Base URL") },
                                placeholder = { Text("https://example.com") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedButton(
                                onClick = { viewModel.setBaseUrl(customUrl) },
                                enabled = customUrl.isNotBlank(),
                                modifier = Modifier.height(54.dp),
                            ) {
                                Text("应用")
                            }
                        }
                    }
                }
            }
        }
    }
}
