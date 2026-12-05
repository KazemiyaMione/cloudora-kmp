package com.cloudora.kmp.config

import com.cloudora.kmp.network.CloudoraConfig
import com.cloudora.kmp.network.createHttpClient
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.statement.bodyAsText
import io.ktor.http.HttpHeaders
import io.ktor.http.isSuccess
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

@Serializable
data class RemoteConfig(
    val schemaVersion: Int = 1,
    val minSupportedVersionCode: Int = 0,
    val latestVersionCode: Int = 0,
    val latestVersionName: String = "",
    val forceUpdate: Boolean = false,
    val downloadUrl: String = DEFAULT_RELEASE_URL,
    val changelog: String = "",
    val announcement: RemoteAnnouncement = RemoteAnnouncement(),
    val server: RemoteServerConfig = RemoteServerConfig(),
    val killSwitch: RemoteKillSwitch = RemoteKillSwitch(),
    val claim: RemoteClaimConfig = RemoteClaimConfig(),
) {
    fun hasUpdate(currentVersionCode: Int): Boolean =
        latestVersionCode > currentVersionCode && currentVersionCode > 0

    fun isBelowMinVersion(currentVersionCode: Int): Boolean =
        minSupportedVersionCode > 0 && currentVersionCode > 0 && currentVersionCode < minSupportedVersionCode

    fun isBlocked(currentVersionCode: Int): Boolean =
        killSwitch.enabled || isBelowMinVersion(currentVersionCode)

    companion object {
        const val DEFAULT_RELEASE_URL = "https://github.com/KazemiyaMione/cloudora-kmp/releases/latest"

        // 顺序很关键：优先低缓存直连/国内反代源（单源 4.5s 超时快速切换），
        // 最后用多个 jsDelivr CDN 节点兜底，兼顾实时性与国内网络连通率。
        val DEFAULT_CONFIG_URLS: List<String> = listOf(
            "https://raw.githubusercontent.com/KazemiyaMione/cloudora-kmp/main/remote-config.json",
            "https://ghfast.top/https://raw.githubusercontent.com/KazemiyaMione/cloudora-kmp/main/remote-config.json",
            "https://gh-proxy.com/https://raw.githubusercontent.com/KazemiyaMione/cloudora-kmp/main/remote-config.json",
            "https://mirror.ghproxy.com/https://raw.githubusercontent.com/KazemiyaMione/cloudora-kmp/main/remote-config.json",
            "https://fastly.jsdelivr.net/gh/KazemiyaMione/cloudora-kmp@main/remote-config.json",
            "https://cdn.jsdelivr.net/gh/KazemiyaMione/cloudora-kmp@main/remote-config.json",
            "https://gcore.jsdelivr.net/gh/KazemiyaMione/cloudora-kmp@main/remote-config.json",
        )

        val json: Json = Json {
            ignoreUnknownKeys = true
            isLenient = true
            coerceInputValues = true
        }

        fun parseOrNull(raw: String): RemoteConfig? = runCatching {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) return@runCatching null
            json.decodeFromString(serializer(), trimmed)
        }.getOrNull()
    }
}

@Serializable
data class RemoteAnnouncement(
    val id: String = "",
    val enabled: Boolean = false,
    val title: String = "",
    val message: String = "",
    val linkUrl: String = "",
)

@Serializable
data class RemoteServerConfig(
    val defaultBaseUrl: String = CloudoraConfig.DEFAULT_BASE_URL,
    val backupBaseUrls: List<String> = emptyList(),
)

/**
 * 积分任务「领取」相关的云控开关。
 *
 * 通过仓库根目录 `remote-config.json` 的 `claim` 段热更新，不需要发版：
 * ```json
 * "claim": {
 *   "buttonMode": "enabled",      // enabled=正常 / disabled=置灰暂停 / hidden=隐藏按钮
 *   "oneTapEnabled": true,        // 是否显示「一键领取」
 *   "cooldownSeconds": 300,       // 命中 -98 后的基础冷却秒数
 *   "notice": ""                  // 任务区顶部提示文案（空则不显示）
 * }
 * ```
 */
@Serializable
data class RemoteClaimConfig(
    val buttonMode: String = "hidden",
    val oneTapEnabled: Boolean = true,
    val cooldownSeconds: Int = 300,
    val notice: String = "",
) {
    private fun mode(): String = buttonMode.trim().lowercase()

    /** 隐藏领取按钮。 */
    val isHidden: Boolean get() = mode() == "hidden"

    /** 按钮置灰（可见但不可点）。 */
    val isDisabled: Boolean get() = mode() == "disabled"

    /** 正常可领取。 */
    val isEnabled: Boolean get() = !isHidden && !isDisabled

    /** 冷却秒数（做一层容错，避免云控配成 0/负数导致逻辑异常）。 */
    val safeCooldownSeconds: Int get() = cooldownSeconds.coerceIn(30, 7200)
}

@Serializable
data class RemoteKillSwitch(
    val enabled: Boolean = false,
    val title: String = "应用已停止服务",
    val message: String = "当前客户端已通过远程配置暂停使用，请前往仓库查看最新公告。",
    val linkUrl: String = "",
)

class RemoteConfigFetcher(
    private val httpClient: HttpClient = createHttpClient(),
    private val configUrls: List<String> = RemoteConfig.DEFAULT_CONFIG_URLS,
) {
    /**
     * Fetches `remote-config.json` across primary + mirror URLs with cache busting.
     * Returns pair of (parsed RemoteConfig, rawJson) on first success.
     */
    suspend fun fetch(): Result<Pair<RemoteConfig, String>> = runCatching {
        var lastError: Throwable? = null
        val bust = com.cloudora.kmp.network.currentTimeMillis()
        for (url in configUrls) {
            try {
                val sep = if (url.contains('?')) '&' else '?'
                val text = withTimeoutOrNull(PER_SOURCE_TIMEOUT_MS) {
                    val resp = httpClient.get("$url${sep}_t=$bust") {
                        header(HttpHeaders.CacheControl, "no-cache")
                    }
                    if (!resp.status.isSuccess()) {
                        lastError = IllegalStateException("HTTP ${resp.status.value} from $url")
                        null
                    } else {
                        resp.bodyAsText()
                    }
                }
                if (text == null) {
                    if (lastError == null) {
                        lastError = IllegalStateException("Timeout from $url")
                    }
                    continue
                }
                val parsed = RemoteConfig.parseOrNull(text)
                if (parsed != null) {
                    return@runCatching parsed to text
                } else {
                    lastError = IllegalStateException("云控 JSON 解析失败")
                }
            } catch (t: Throwable) {
                lastError = t
            }
        }
        throw lastError ?: IllegalStateException("无法获取云控配置")
    }

    fun close() {
        httpClient.close()
    }

    private companion object {
        const val PER_SOURCE_TIMEOUT_MS = 4_500L
    }
}
