package com.cloudora.app.ui.screens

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Stars
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.cloudora.app.pay.AlipayLauncher
import com.cloudora.app.viewmodel.CloudoraUiState
import com.cloudora.app.viewmodel.CloudoraViewModel
import com.cloudora.kmp.config.RemoteClaimConfig
import com.cloudora.kmp.model.AccScoreRspInfo
import com.cloudora.kmp.model.DailyConfigItem
import com.cloudora.kmp.model.DailyRspInfo
import com.cloudora.kmp.model.MissionInfo
import com.cloudora.kmp.model.PointsDetailInfo
import com.cloudora.kmp.model.TaskData
import com.cloudora.kmp.points.PointsDeduction
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PointsScreen(
    uiState: CloudoraUiState,
    viewModel: CloudoraViewModel,
) {
    LaunchedEffect(Unit) {
        viewModel.loadPoints()
        // 拉取最新云控（claim.buttonMode 等），失败则沿用本地缓存/默认值
        viewModel.refreshRemoteConfig(manual = false, currentVersionCode = 0)
    }

    val context = LocalContext.current
    val claimConfig: RemoteClaimConfig =
        uiState.remoteConfig?.claim ?: RemoteClaimConfig()

    val taskData = uiState.taskData
    val accScore = taskData?.accScoreRsp
    val dailyRsp = taskData?.dailyRSP
    val missions = taskData?.missions.orEmpty()
    val history = uiState.scoreHistory

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("积分与签到") },
                actions = {
                    IconButton(
                        onClick = { viewModel.loadPoints() },
                        enabled = !uiState.isLoading,
                    ) {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = "刷新积分信息",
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

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                item(key = "score_overview") {
                    ScoreOverviewCard(accScore = accScore)
                }

                item(key = "points_deduction") {
                    PointsDeductionCard(
                        points = accScore?.score?.toLongOrNull() ?: 0L,
                        uid = uiState.uid,
                        useScoreEnabled = uiState.useScoreEnabled,
                        onToggleUseScore = { enabled -> viewModel.setUseScore(enabled) },
                        onOpenVoucher = { uid ->
                            AlipayLauncher.launchPointsVoucher(context, uid).fold(
                                onSuccess = { viewModel.postStatus("已打开支付宝积分代金券页面") },
                                onFailure = { err ->
                                    viewModel.postError(err.message ?: "打开支付宝失败")
                                },
                            )
                        },
                    )
                }

                item(key = "daily_check_in") {
                    DailyCheckInCard(
                        dailyRsp = dailyRsp,
                        isLoading = uiState.isLoading,
                        onDailyCheckIn = { viewModel.submitDailyCheckIn() },
                    )
                }

                item(key = "missions_header") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "积分任务",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "${missions.size} 项",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        // 领取相关按钮由云控 claim.buttonMode 控制：
                        // enabled=正常 / disabled=置灰暂停 / hidden=隐藏
                        if (!claimConfig.isHidden) {
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Button(
                                    onClick = { viewModel.claimAllMissions() },
                                    enabled = claimConfig.isEnabled && claimConfig.oneTapEnabled &&
                                        !uiState.autoClaiming && !uiState.isLoading &&
                                        uiState.claimCooldownSeconds == 0 &&
                                        missions.any { !isMissionExhausted(taskData, it) },
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    val cooldown = uiState.claimCooldownSeconds
                                    Text(
                                        when {
                                            !claimConfig.isEnabled -> "领取已暂停（云控）"
                                            !claimConfig.oneTapEnabled -> "一键领取已关闭"
                                            uiState.autoClaiming -> "一键领取中…"
                                            cooldown > 0 -> "服务端限流冷却中 ${cooldown}s"
                                            else -> "一键领取全部任务"
                                        },
                                    )
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "任务间隔",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    listOf(0, 5, 8, 10, 15).forEach { seconds ->
                                        FilterChip(
                                            selected = uiState.claimDelaySeconds == seconds,
                                            onClick = { viewModel.updateClaimDelay(seconds) },
                                            enabled = claimConfig.isEnabled && claimConfig.oneTapEnabled,
                                            label = { Text("${seconds}s") },
                                        )
                                    }
                                }

                                if (uiState.claimCooldownSeconds > 0) {
                                    Text(
                                        text = "刚刚领取太快，服务端返回「请求过于频繁」(-98)。" +
                                            "已进入本地冷却，冷却结束前不会自动重试。",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.error,
                                    )
                                }
                            }
                        } else {
                            Text(
                                text = claimConfig.notice.ifBlank { "领取功能已关闭（仅展示任务）" },
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        if (claimConfig.isEnabled && claimConfig.notice.isNotBlank()) {
                            Text(
                                text = claimConfig.notice,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.secondary,
                            )
                        }
                    }
                }

                if (missions.isEmpty()) {
                    item(key = "empty_missions") {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "当前暂无积分任务信息",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = missions,
                        key = { it.id ?: it.name ?: it.hashCode().toString() },
                    ) { mission ->
                        MissionCard(
                            mission = mission,
                            claiming = uiState.claimingMissionId ==
                                (mission.id ?: mission.refId ?: mission.name),
                            exhausted = isMissionExhausted(taskData, mission),
                            autoClaiming = uiState.autoClaiming,
                            cooldownSeconds = uiState.claimCooldownSeconds,
                            claimVisible = !claimConfig.isHidden,
                            claimPaused = claimConfig.isDisabled,
                            claimNotice = claimConfig.notice,
                            onClaim = { viewModel.claimMissionScore(mission) },
                        )
                    }
                }

                item(key = "history_header") {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            imageVector = Icons.Filled.History,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(20.dp),
                        )
                        Text(
                            text = "积分明细 (${history.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                if (history.isEmpty()) {
                    item(key = "empty_history") {
                        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = "暂无积分变动记录",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(16.dp),
                            )
                        }
                    }
                } else {
                    items(
                        items = history,
                        key = { "${it.ctime}_${it.msg}_${it.hashCode()}" },
                    ) { item ->
                        ScoreHistoryCard(item = item)
                    }
                }
            }
        }
    }

}

@Composable
private fun ScoreOverviewCard(accScore: AccScoreRspInfo?) {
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
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Stars,
                    contentDescription = null,
                )
                Text(
                    text = "我的积分总览",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = accScore?.score?.takeIf { it.isNotBlank() } ?: "--",
                style = MaterialTheme.typography.headlineLarge,
                fontWeight = FontWeight.Bold,
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                ScoreMetric(label = "可用积分", value = accScore?.validScore ?: "--")
                ScoreMetric(label = "累计总积分", value = accScore?.totalScore ?: "--")
                ScoreMetric(label = "礼金/抵扣", value = accScore?.gift ?: "--")
            }
        }
    }
}

@Composable
private fun ScoreMetric(label: String, value: String) {
    Column {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.8f),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Composable
private fun DailyCheckInCard(
    dailyRsp: DailyRspInfo?,
    isLoading: Boolean,
    onDailyCheckIn: () -> Unit,
) {
    val baseScore = dailyRsp?.score
    val streakRules = dailyRsp?.config.orEmpty()

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                        imageVector = Icons.Filled.CalendarToday,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Text(
                        text = "每日签到",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                if (baseScore != null) {
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.secondaryContainer,
                    ) {
                        Text(
                            text = "基础 +$baseScore 积分",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSecondaryContainer,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        )
                    }
                }
            }

            if (streakRules.isNotEmpty()) {
                HorizontalDivider()
                Text(
                    text = "连签奖励规则",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    streakRules.forEach { rule ->
                        DailyRuleRow(rule = rule)
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            Button(
                onClick = onDailyCheckIn,
                enabled = !isLoading,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text("每日签到")
            }
        }
    }
}

@Composable
private fun DailyRuleRow(rule: DailyConfigItem) {
    val label = rule.title?.takeIf { it.isNotBlank() }
        ?: rule.msg?.takeIf { it.isNotBlank() }
        ?: rule.day?.let { "连续签到 ${it.toInt()} 天" }
        ?: "连签规则"
    val bonus = rule.score?.let { "+${it.toInt()} 积分" }
        ?: rule.rule?.let { "规则 ${it.toInt()}" }
        ?: ""

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        if (bonus.isNotBlank()) {
            Text(
                text = bonus,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
            )
        }
    }
}

@Composable
private fun PointsDeductionCard(
    points: Long,
    uid: String,
    useScoreEnabled: Boolean?,
    onToggleUseScore: (Boolean) -> Unit,
    onOpenVoucher: (String) -> Unit,
) {
    val cents = PointsDeduction.pointsToCents(points)
    val canRedeem = points > 0L && uid.isNotBlank()

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Icons.Filled.Stars,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(20.dp),
                )
                Text(
                    text = "积分抵扣",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
            }

            Text(
                text = PointsDeduction.describe(points),
                style = MaterialTheme.typography.bodyMedium,
            )

            Text(
                text = "兑换比例：${PointsDeduction.POINTS_PER_YUAN} 积分 = 1 元，" +
                    "兑换后为支付宝代金券，可在支付时抵扣（向下取整到分）。",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Button(
                onClick = { onOpenVoucher(uid) },
                enabled = canRedeem,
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

            HorizontalDivider()

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "消费时自动使用积分抵扣",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = when (useScoreEnabled) {
                            true -> "已开启（useScore=1）"
                            false -> "已关闭（useScore=0）"
                            null -> "状态未知，刷新后可读取"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Switch(
                    checked = useScoreEnabled == true,
                    onCheckedChange = onToggleUseScore,
                )
            }
        }
    }
}

@Composable
private fun MissionCard(
    mission: MissionInfo,
    claiming: Boolean,
    exhausted: Boolean,
    autoClaiming: Boolean,
    cooldownSeconds: Int,
    claimVisible: Boolean,
    claimPaused: Boolean,
    claimNotice: String,
    onClaim: () -> Unit,
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = mission.name?.takeIf { it.isNotBlank() } ?: "平台任务",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    mission.desc?.takeIf { it.isNotBlank() }?.let { desc ->
                        Text(
                            text = desc,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(horizontalAlignment = Alignment.End) {
                    mission.score?.let { score ->
                        Text(
                            text = "+$score 积分",
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                    mission.limit?.let { limit ->
                        Text(
                            text = "上限 $limit 次",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            when {
                !claimVisible -> {
                    androidx.compose.foundation.layout.Box(modifier = Modifier.fillMaxWidth()) {
                        FilledTonalButton(
                            onClick = {},
                            enabled = false,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text("领取 +${mission.score ?: 0} 积分")
                        }
                        Surface(
                            shape = RoundedCornerShape(20.dp),
                            color = MaterialTheme.colorScheme.surface.copy(alpha = 0.78f),
                            modifier = Modifier.matchParentSize(),
                        ) {
                            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = claimNotice.ifBlank { "暂未开放领取（仅展示任务）" },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                else -> {
                    FilledTonalButton(
                        onClick = onClaim,
                        enabled = !claimPaused && !claiming && !autoClaiming && !exhausted &&
                            cooldownSeconds == 0,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        when {
                            claimPaused -> Text("领取已暂停（云控）")
                            claiming -> Text("领取中…")
                            exhausted -> Text("已领完（次数上限）")
                            cooldownSeconds > 0 -> Text("限流冷却中 ${cooldownSeconds}s")
                            else -> Text("领取 +${mission.score ?: 0} 积分")
                        }
                    }
                }
            }
        }
    }
}

private fun android.content.Context.findActivity(): android.app.Activity? {
    var ctx: android.content.Context? = this
    while (ctx is android.content.ContextWrapper) {
        if (ctx is android.app.Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}


@Composable
private fun ScoreHistoryCard(item: PointsDetailInfo) {
    val title = item.msg?.takeIf { it.isNotBlank() }
        ?: item.data?.adName?.takeIf { it.isNotBlank() }
        ?: "积分变动"
    val scoreValue = item.data?.score

    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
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
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = formatPointsTimestamp(item.ctime),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Spacer(modifier = Modifier.width(12.dp))

            if (scoreValue != null) {
                val sign = if (scoreValue > 0) "+" else ""
                Text(
                    text = "$sign$scoreValue",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = if (scoreValue >= 0) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.error
                    },
                )
            }
        }
    }
}

private fun formatPointsTimestamp(timestamp: Long): String {
    if (timestamp <= 0L) return "--"
    val millis = if (timestamp < 10_000_000_000L) timestamp * 1000L else timestamp
    return SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))
}

/** 服务端 limits（limit <= 0）表示该任务已领完。 */
private fun isMissionExhausted(taskData: TaskData?, mission: MissionInfo): Boolean {
    val refId = mission.refId ?: return false
    return taskData?.accScoreRsp?.limits.orEmpty().any {
        it.refId == refId && (it.limit ?: 0) <= 0
    }
}
