package com.cloudora.app.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.alipay.sdk.app.OpenAuthTask
import com.cloudora.app.pay.AlipayLauncher
import com.cloudora.kmp.config.RemoteConfig
import com.cloudora.kmp.config.RemoteConfigFetcher
import com.cloudora.kmp.model.AccountSignData
import com.cloudora.kmp.model.BillData
import com.cloudora.kmp.model.DeviceDetailData
import com.cloudora.kmp.model.DeviceRunStatus
import com.cloudora.kmp.config.RemoteClaimConfig
import com.cloudora.kmp.model.MasterData
import com.cloudora.kmp.model.MissionInfo
import com.cloudora.kmp.model.PGAgreementType
import com.cloudora.kmp.model.PayChannelInfo
import com.cloudora.kmp.model.PaymentType
import com.cloudora.kmp.model.PointsDetailInfo
import com.cloudora.kmp.model.ProductInfo
import com.cloudora.kmp.model.QRCodeData
import com.cloudora.kmp.model.SignInfo
import com.cloudora.kmp.model.TaskData
import com.cloudora.kmp.model.WalletReq
import com.cloudora.kmp.network.CloudoraApiException
import com.cloudora.kmp.network.CloudoraConfig
import com.cloudora.kmp.network.SessionStore
import com.cloudora.kmp.network.currentTimeMillis
import com.cloudora.kmp.repository.CloudoraRepository
import java.util.Calendar
import java.util.concurrent.atomic.AtomicInteger
import kotlin.coroutines.coroutineContext
import kotlin.random.Random
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

class CaptchaImage(
    val seed: Long,
    val nonce: Long,
    val bytes: ByteArray,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is CaptchaImage) return false
        return seed == other.seed && nonce == other.nonce && bytes.contentEquals(other.bytes)
    }

    override fun hashCode(): Int {
        var result = seed.hashCode()
        result = 31 * result + nonce.hashCode()
        result = 31 * result + bytes.contentHashCode()
        return result
    }
}

data class CloudoraUiState(
    val disclaimerAccepted: Boolean = false,
    val isLoggedIn: Boolean = false,
    val baseUrl: String = CloudoraConfig.DEFAULT_BASE_URL,
    val isLoading: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val captchaImage: CaptchaImage? = null,
    val isCaptchaLoading: Boolean = false,
    val masterData: MasterData? = null,
    val currentDeviceDetail: DeviceDetailData? = null,
    val isDevicePolling: Boolean = false,
    val deviceActionState: String? = null,
    val lastQrResult: QRCodeData? = null,
    val walletReq: WalletReq? = null,
    val bills: List<BillData> = emptyList(),
    val billFilterStatus: Int? = 0,
    val billsError: String? = null,
    val products: List<ProductInfo> = emptyList(),
    val productsError: String? = null,
    val payChannels: List<PayChannelInfo> = emptyList(),
    val createdBillId: String? = null,
    val prepayOrderInfo: String? = null,
    val pgaStatus: AccountSignData? = null,
    val pgaChannels: List<SignInfo> = emptyList(),
    val pgaSignResult: AccountSignData? = null,
    val pgaError: String? = null,
    val taskData: TaskData? = null,
    val scoreHistory: List<PointsDetailInfo> = emptyList(),
    /** 当前登录用户 uid（积分代金券跳转需要）。 */
    val uid: String = "",
    /** 正在领取积分的任务 id（用于按钮 loading/防重复点击）。 */
    val claimingMissionId: String? = null,
    /** 是否正在一键领取。 */
    val autoClaiming: Boolean = false,
    /** 一键领取的任务间隔（秒）。 */
    val claimDelaySeconds: Int = 8,
    /** 消费时是否自动使用积分抵扣（账号 useScore 设置）；null 表示未知。 */
    val useScoreEnabled: Boolean? = null,
    /** `-98 请求过于频繁` 之后的本地冷却剩余秒数（>0 时禁止再次领取）。 */
    val claimCooldownSeconds: Int = 0,
    /** 本机自定义头像文件路径（为空则使用账号服务端头像）。 */
    val localAvatarPath: String = "",
    /** 云控配置（版本更新 / 公告 / 域名热更新 / 紧急熔断）。 */
    val remoteConfig: RemoteConfig? = null,
    val dismissedAnnouncementId: String = "",
    val isCheckingUpdate: Boolean = false,
    val showUpdateDialog: Boolean = false,
)

class CloudoraViewModel(
    val sessionStore: SessionStore,
    val repository: CloudoraRepository,
) : ViewModel() {

    private val activeLoads = AtomicInteger(0)
    private var captchaJob: Job? = null
    private var devicePollJob: Job? = null
    private var claimCooldownJob: Job? = null
    /** 连续被限流的次数：1→300s，2→900s，之后 1800s。 */
    private var consecutiveRateLimits: Int = 0
    private val remoteConfigFetcher = RemoteConfigFetcher()

    private val _uiState = MutableStateFlow(
        CloudoraUiState(
            disclaimerAccepted = sessionStore.disclaimerAccepted,
            isLoggedIn = sessionStore.token.isNotBlank() && sessionStore.uid.isNotBlank(),
            baseUrl = sessionStore.baseUrl.ifBlank { CloudoraConfig.DEFAULT_BASE_URL },
            uid = sessionStore.uid,
            localAvatarPath = (sessionStore as? com.cloudora.app.data.AndroidSessionStore)?.localAvatarPath.orEmpty(),
            remoteConfig = (sessionStore as? com.cloudora.app.data.AndroidSessionStore)
                ?.cachedRemoteConfigJson
                ?.let { RemoteConfig.parseOrNull(it) },
            dismissedAnnouncementId = (sessionStore as? com.cloudora.app.data.AndroidSessionStore)
                ?.dismissedAnnouncementId
                .orEmpty(),
        ),
    )
    val uiState: StateFlow<CloudoraUiState> = _uiState.asStateFlow()

    fun acceptDisclaimer() {
        sessionStore.disclaimerAccepted = true
        _uiState.update { it.copy(disclaimerAccepted = true) }
    }

    fun refreshRemoteConfig(
        manual: Boolean = false,
        currentVersionCode: Int = 0,
    ) {
        viewModelScope.launch {
            if (manual) {
                _uiState.update { it.copy(isCheckingUpdate = true) }
            }
            remoteConfigFetcher.fetch().fold(
                onSuccess = { (cfg, rawJson) ->
                    (sessionStore as? com.cloudora.app.data.AndroidSessionStore)?.cachedRemoteConfigJson = rawJson

                    // Server domain hot-update: only auto-switch if user is on a known default domain
                    val remoteDefault = cfg.server.defaultBaseUrl.trim().trimEnd('/')
                    val currentUrl = sessionStore.baseUrl.trim().trimEnd('/')
                    val isKnownDefault = currentUrl.isEmpty() ||
                        currentUrl.equals(CloudoraConfig.DEFAULT_BASE_URL, ignoreCase = true) ||
                        currentUrl.equals(CloudoraConfig.BACKUP_BASE_URL, ignoreCase = true)
                    if (remoteDefault.isNotEmpty() && isKnownDefault && !remoteDefault.equals(currentUrl, ignoreCase = true)) {
                        sessionStore.baseUrl = remoteDefault
                    }

                    val hasUpdate = cfg.hasUpdate(currentVersionCode)
                    _uiState.update { current ->
                        current.copy(
                            remoteConfig = cfg,
                            baseUrl = sessionStore.baseUrl.ifBlank { CloudoraConfig.DEFAULT_BASE_URL },
                            isCheckingUpdate = false,
                            showUpdateDialog = hasUpdate || current.showUpdateDialog,
                            statusMessage = when {
                                manual && !hasUpdate -> "当前已是最新版本"
                                else -> current.statusMessage
                            },
                        )
                    }
                },
                onFailure = {
                    _uiState.update { current ->
                        current.copy(
                            isCheckingUpdate = false,
                            errorMessage = if (manual) "检查更新失败，请检查网络后重试" else current.errorMessage,
                        )
                    }
                },
            )
        }
    }

    fun dismissUpdateDialog() {
        _uiState.update { it.copy(showUpdateDialog = false) }
    }

    fun dismissAnnouncement(id: String) {
        val trimmed = id.trim()
        if (trimmed.isEmpty()) return
        (sessionStore as? com.cloudora.app.data.AndroidSessionStore)?.dismissedAnnouncementId = trimmed
        _uiState.update { it.copy(dismissedAnnouncementId = trimmed) }
    }

    fun setBaseUrl(url: String) {
        val raw = url.trim().trimEnd('/')
        if (raw.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "服务器地址不能为空") }
            return
        }
        val normalized = if (raw.startsWith("http://", ignoreCase = true) ||
            raw.startsWith("https://", ignoreCase = true)
        ) {
            raw
        } else {
            "https://$raw"
        }
        sessionStore.baseUrl = normalized
        _uiState.update {
            it.copy(
                baseUrl = normalized,
                captchaImage = if (it.isLoggedIn) it.captchaImage else null,
                statusMessage = "已切换服务器：$normalized",
                errorMessage = null,
            )
        }
        if (!_uiState.value.isLoggedIn) {
            refreshCaptcha()
        }
    }

    /** 供界面层回传一次性提示（会走全局 Snackbar）。 */
    fun postStatus(message: String) {
        _uiState.update { it.copy(statusMessage = message) }
    }

    fun postError(message: String) {
        _uiState.update { it.copy(errorMessage = message) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    fun refreshCaptcha() {
        captchaJob?.cancel()
        val seed = Random.nextLong(100_000_000L, 999_999_999L)
        val nonce = currentTimeMillis()
        captchaJob = viewModelScope.launch {
            _uiState.update { it.copy(isCaptchaLoading = true) }
            repository.fetchCaptchaImage(seed = seed, nonce = nonce).fold(
                onSuccess = { bytes ->
                    _uiState.update {
                        it.copy(
                            captchaImage = CaptchaImage(seed = seed, nonce = nonce, bytes = bytes),
                            isCaptchaLoading = false,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            isCaptchaLoading = false,
                            errorMessage = err.message ?: "获取图形验证码失败",
                        )
                    }
                },
            )
        }
    }

    fun sendSmsCode(phone: String, captchaCode: String) {
        val trimmedPhone = phone.trim()
        val trimmedCaptcha = captchaCode.trim()
        if (trimmedPhone.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入手机号") }
            return
        }
        if (trimmedCaptcha.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入图形验证码") }
            return
        }
        val seed = _uiState.value.captchaImage?.seed
        if (seed == null) {
            _uiState.update { it.copy(errorMessage = "请先获取图形验证码") }
            refreshCaptcha()
            return
        }
        launchWithLoading {
            repository.sendLoginCode(
                phone = trimmedPhone,
                captchaCode = trimmedCaptcha,
                captchaSeed = seed,
            ).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(statusMessage = "验证码已发送，请注意查收", errorMessage = null)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "发送验证码失败") }
                    refreshCaptcha()
                },
            )
        }
    }

    fun loginWithCode(phone: String, code: String) {
        val trimmedPhone = phone.trim()
        val trimmedCode = code.trim()
        if (trimmedPhone.isEmpty() || trimmedCode.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入手机号和短信验证码") }
            return
        }
        launchWithLoading {
            repository.loginWithCode(trimmedPhone, trimmedCode).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoggedIn = true,
                            statusMessage = "登录成功",
                            errorMessage = null,
                            uid = sessionStore.uid,
                        )
                    }
                    loadMaster()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "登录失败") }
                },
            )
        }
    }

    fun loginWithToken(token: String, uid: String) {
        val trimmedToken = token.trim()
        val trimmedUid = uid.trim()
        if (trimmedToken.isEmpty() || trimmedUid.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入 Token 和 UID") }
            return
        }
        launchWithLoading {
            repository.loginWithToken(trimmedToken, trimmedUid).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            isLoggedIn = true,
                            statusMessage = "Token 验证成功",
                            errorMessage = null,
                            uid = sessionStore.uid,
                        )
                    }
                    loadMaster()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "Token 验证失败") }
                },
            )
        }
    }

    fun logout() {
        stopDevicePolling()
        launchWithLoading {
            runCatching { repository.logout() }
            sessionStore.clearAuth()
            _uiState.value = CloudoraUiState(
                disclaimerAccepted = sessionStore.disclaimerAccepted,
                isLoggedIn = false,
                baseUrl = sessionStore.baseUrl.ifBlank { CloudoraConfig.DEFAULT_BASE_URL },
                statusMessage = "已退出登录",
            )
        }
    }

    fun updateNickname(name: String, onSuccess: () -> Unit = {}) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "昵称不能为空") }
            return
        }
        launchWithLoading {
            repository.updateNickname(trimmed).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            statusMessage = "昵称已更新为「$trimmed」",
                            errorMessage = null,
                        )
                    }
                    loadMaster()
                    onSuccess()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "修改昵称失败") }
                },
            )
        }
    }

    fun setLocalAvatarPath(path: String?) {
        val normalized = path?.trim().orEmpty()
        (sessionStore as? com.cloudora.app.data.AndroidSessionStore)?.localAvatarPath = normalized
        _uiState.update {
            it.copy(
                localAvatarPath = normalized,
                statusMessage = if (normalized.isNotEmpty()) "已更新本地自定义头像" else "已恢复账号原头像",
                errorMessage = null,
            )
        }
    }

    fun loadMaster() {
        launchWithLoading {
            repository.getMaster().fold(
                onSuccess = { data ->
                    _uiState.update {
                        it.copy(masterData = data, uid = sessionStore.uid)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "获取首页数据失败") }
                },
            )
        }
    }

    fun toggleFavorite(did: String, remove: Boolean) {
        val trimmed = did.trim()
        if (trimmed.isEmpty()) return
        launchWithLoading {
            repository.setFavorite(trimmed, remove).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            statusMessage = if (remove) "已取消收藏设备" else "已收藏设备",
                            errorMessage = null,
                        )
                    }
                    loadMaster()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "更新收藏状态失败") }
                },
            )
        }
    }

    fun loadDeviceDetail(did: String) {
        val trimmed = did.trim()
        if (trimmed.isEmpty()) return
        launchWithLoading {
            repository.getDeviceHome(trimmed).fold(
                onSuccess = { data ->
                    _uiState.update { it.copy(currentDeviceDetail = data) }
                    if (isDeviceRunning(data) && devicePollJob?.isActive != true) {
                        startDevicePolling(
                            did = trimmed,
                            intervalMs = 5000L,
                            maxRounds = 120,
                            expectRunning = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "获取设备详情失败") }
                },
            )
        }
    }

    fun startDevicePolling(
        did: String,
        intervalMs: Long = 3000L,
        maxRounds: Int = 60,
        expectRunning: Boolean? = null,
    ) {
        val trimmed = did.trim()
        if (trimmed.isEmpty()) return
        devicePollJob?.cancel()
        _uiState.update { it.copy(isDevicePolling = true) }
        devicePollJob = viewModelScope.launch {
            var currentInterval = intervalMs
            var currentExpect = expectRunning
            var remainingRounds = maxRounds
            try {
                while (remainingRounds > 0) {
                    delay(currentInterval)
                    remainingRounds -= 1
                    val result = repository.getDeviceHome(trimmed)
                    val data = result.getOrNull() ?: continue
                    _uiState.update { it.copy(currentDeviceDetail = data) }
                    val running = isDeviceRunning(data)
                    when {
                        currentExpect == true && running -> {
                            _uiState.update {
                                it.copy(
                                    deviceActionState = null,
                                    statusMessage = "设备已启动，正在运行中",
                                    errorMessage = null,
                                )
                            }
                            currentExpect = null
                            currentInterval = 5000L
                            remainingRounds = 120
                        }
                        currentExpect == false && !running -> {
                            _uiState.update {
                                it.copy(
                                    deviceActionState = null,
                                    statusMessage = "设备已停止并结算",
                                    errorMessage = null,
                                    isDevicePolling = false,
                                )
                            }
                            loadWallets()
                            loadBills(page = 0)
                            break
                        }
                        currentExpect == null && !running -> {
                            _uiState.update {
                                it.copy(
                                    deviceActionState = null,
                                    isDevicePolling = false,
                                )
                            }
                            loadWallets()
                            break
                        }
                    }
                }
            } finally {
                if (devicePollJob === coroutineContext[Job]) {
                    devicePollJob = null
                    _uiState.update {
                        it.copy(
                            isDevicePolling = false,
                            deviceActionState = null,
                        )
                    }
                }
            }
        }
    }

    fun stopDevicePolling() {
        devicePollJob?.cancel()
        devicePollJob = null
        _uiState.update {
            it.copy(
                isDevicePolling = false,
                deviceActionState = null,
            )
        }
    }

    private fun isDeviceRunning(detail: DeviceDetailData): Boolean {
        val geneRunning = DeviceRunStatus.isRunning(detail.device?.gene?.status)
        val subRunning = detail.device?.subs.orEmpty().any { it.status == 1 }
        return geneRunning || subRunning
    }

    fun resolveQrCode(rawQr: String, onDeviceReady: (String) -> Unit) {
        val trimmed = rawQr.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "请输入或扫描有效的二维码 / 设备号") }
            return
        }
        launchWithLoading {
            repository.resolveQr(trimmed).fold(
                onSuccess = { qrData ->
                    _uiState.update { it.copy(lastQrResult = qrData) }
                    val did = qrData.dev?.id?.takeIf { it.isNotBlank() }
                        ?: repository.extractDeviceIdFromQr(trimmed)
                    if (!did.isNullOrBlank()) {
                        onDeviceReady(did)
                    } else {
                        _uiState.update { it.copy(errorMessage = "未能从二维码解析出设备编号") }
                    }
                },
                onFailure = { err ->
                    val fallbackDid = repository.extractDeviceIdFromQr(trimmed)
                    if (!fallbackDid.isNullOrBlank()) {
                        _uiState.update {
                            it.copy(
                                statusMessage = "已识别设备号：$fallbackDid",
                                errorMessage = null,
                            )
                        }
                        onDeviceReady(fallbackDid)
                    } else {
                        _uiState.update { it.copy(errorMessage = err.message ?: "二维码解析失败") }
                    }
                },
            )
        }
    }

    fun startDevice(did: String, ptype: Int = PaymentType.WALLET, cnt: Int = 1) {
        val trimmed = did.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(deviceActionState = "正在发送启动指令...", errorMessage = null) }
        launchWithLoading {
            repository.startDevice(did = trimmed, ptype = ptype, cnt = cnt).fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(
                            deviceActionState = "设备启动中，等待状态同步...",
                            statusMessage = msg.ifBlank { "设备启动指令已发送" },
                            errorMessage = null,
                        )
                    }
                    startDevicePolling(
                        did = trimmed,
                        intervalMs = 2000L,
                        maxRounds = 20,
                        expectRunning = true,
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            deviceActionState = null,
                            errorMessage = err.message ?: "启动设备失败",
                        )
                    }
                },
            )
        }
    }

    fun endDevice(did: String) {
        val trimmed = did.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(deviceActionState = "正在停止并结算...", errorMessage = null) }
        launchWithLoading {
            repository.endDevice(did = trimmed).fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(
                            statusMessage = msg.ifBlank { "已发送结束使用指令" },
                            errorMessage = null,
                        )
                    }
                    startDevicePolling(
                        did = trimmed,
                        intervalMs = 2000L,
                        maxRounds = 20,
                        expectRunning = false,
                    )
                },
                onFailure = { err ->
                    _uiState.update {
                        it.copy(
                            deviceActionState = null,
                            errorMessage = err.message ?: "结束使用失败",
                        )
                    }
                },
            )
        }
    }

    fun loadWallets() {
        launchWithLoading {
            repository.getWallets(all = true).fold(
                onSuccess = { data ->
                    _uiState.update { it.copy(walletReq = data) }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "获取钱包信息失败") }
                },
            )
        }
    }

    fun loadBills(page: Int = 0, status: Int? = _uiState.value.billFilterStatus) {
        _uiState.update { it.copy(billFilterStatus = status, billsError = null) }
        launchWithLoading {
            repository.getBills(page = page, status = status).fold(
                onSuccess = { data ->
                    _uiState.update { it.copy(bills = data, billsError = null) }
                },
                onFailure = { err ->
                    val msg = err.message ?: "获取账单列表失败"
                    _uiState.update { it.copy(billsError = msg, errorMessage = msg) }
                },
            )
        }
    }

    fun requestRefund(eid: String) {
        val trimmed = eid.trim()
        if (trimmed.isEmpty()) return
        launchWithLoading {
            repository.requestRefund(trimmed).fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(
                            statusMessage = msg.ifBlank { "退款申请已提交" },
                            errorMessage = null,
                        )
                    }
                    loadWallets()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "退款申请失败") }
                },
            )
        }
    }

    fun loadProducts(eid: String) {
        val trimmed = eid.trim()
        if (trimmed.isEmpty()) return
        _uiState.update { it.copy(productsError = null) }
        launchWithLoading {
            repository.getProducts(trimmed).fold(
                onSuccess = { data ->
                    _uiState.update { it.copy(products = data, productsError = null) }
                },
                onFailure = { err ->
                    val msg = err.message ?: "获取充值套餐失败"
                    _uiState.update { it.copy(productsError = msg, errorMessage = msg) }
                },
            )
        }
    }

    fun rechargeAndPayWithAlipay(
        eid: String,
        product: ProductInfo,
        onOrderInfoReady: (String) -> Unit,
    ) = rechargeAndPay(eid, product, customPayment = null, onOrderInfoReady = onOrderInfoReady)

    /**
     * 小额自定义充值：套餐只作为账单里的商品引用，实际支付金额用 [amount] 覆盖
     * （`bill/save` 的 `payment` 字段，原 App 支持）。
     */
    fun rechargeCustomAmount(
        eid: String,
        product: ProductInfo,
        amount: Double,
        onOrderInfoReady: (String) -> Unit,
    ) = rechargeAndPay(eid, product, customPayment = amount, onOrderInfoReady = onOrderInfoReady)

    private fun rechargeAndPay(
        eid: String,
        product: ProductInfo,
        customPayment: Double?,
        onOrderInfoReady: (String) -> Unit,
    ) {
        val trimmed = eid.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "缺少机构编号") }
            return
        }
        launchWithLoading {
            val billIdResult = repository.createRechargeBill(trimmed, product, customPayment = customPayment)
            if (billIdResult.isFailure) {
                _uiState.update {
                    it.copy(errorMessage = billIdResult.exceptionOrNull()?.message ?: "创建充值账单失败")
                }
                return@launchWithLoading
            }
            val billId = billIdResult.getOrThrow().toString()
            _uiState.update {
                it.copy(
                    createdBillId = billId,
                    payChannels = emptyList(),
                    prepayOrderInfo = null,
                    errorMessage = null,
                )
            }
            repository.getPayChannels(billId).onSuccess { chData ->
                _uiState.update { it.copy(payChannels = chData.channels) }
            }
            repository.prepayAlipay(billId).fold(
                onSuccess = { orderInfo ->
                    _uiState.update {
                        it.copy(
                            prepayOrderInfo = orderInfo,
                            statusMessage = "已获取支付宝支付参数，正在调起支付",
                            errorMessage = null,
                        )
                    }
                    onOrderInfoReady(orderInfo)
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "支付宝预支付失败") }
                },
            )
        }
    }

    fun onAlipayPayFinished(result: AlipayLauncher.AlipayPayResult) {
        when {
            result.isSuccess -> {
                _uiState.update {
                    it.copy(
                        statusMessage = "支付宝支付成功",
                        errorMessage = null,
                    )
                }
                loadWallets()
                loadBills(page = 0)
            }
            result.resultStatus == "6001" -> {
                _uiState.update {
                    it.copy(
                        statusMessage = "已取消支付",
                        errorMessage = null,
                    )
                }
            }
            else -> {
                val detail = result.memo.ifBlank { "请稍后刷新账单确认" }
                _uiState.update {
                    it.copy(errorMessage = "支付未完成 (${result.resultStatus})：$detail")
                }
            }
        }
    }

    fun createBillAndLoadChannels(
        eid: String,
        product: ProductInfo,
        customPayment: Double? = null,
    ) {
        val trimmed = eid.trim()
        if (trimmed.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "缺少机构编号") }
            return
        }
        launchWithLoading {
            repository.createRechargeBill(trimmed, product, customPayment = customPayment).fold(
                onSuccess = { billIdLong ->
                    val billId = billIdLong.toString()
                    _uiState.update {
                        it.copy(
                            createdBillId = billId,
                            payChannels = emptyList(),
                            prepayOrderInfo = null,
                        )
                    }
                    repository.getPayChannels(billId).fold(
                        onSuccess = { chData ->
                            _uiState.update {
                                it.copy(
                                    payChannels = chData.channels,
                                    statusMessage = "充值账单已创建（$billId）",
                                    errorMessage = null,
                                )
                            }
                        },
                        onFailure = { err ->
                            _uiState.update {
                                it.copy(
                                    statusMessage = "账单已创建（$billId），但获取支付渠道失败",
                                    errorMessage = err.message,
                                )
                            }
                        },
                    )
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "创建充值账单失败") }
                },
            )
        }
    }

    fun prepayAlipay(billId: String) {
        val trimmed = billId.trim()
        if (trimmed.isEmpty()) return
        launchWithLoading {
            repository.prepayAlipay(trimmed).fold(
                onSuccess = { orderInfo ->
                    _uiState.update {
                        it.copy(
                            prepayOrderInfo = orderInfo,
                            statusMessage = "已获取支付宝预支付参数",
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "支付宝预支付失败") }
                },
            )
        }
    }

    fun clearRechargeDraft() {
        _uiState.update {
            it.copy(
                createdBillId = null,
                payChannels = emptyList(),
                prepayOrderInfo = null,
            )
        }
    }

    fun loadPgaInfo(eid: String? = null) {
        val normalizedEid = eid?.trim()?.takeIf { it.isNotEmpty() }
        _uiState.update { it.copy(pgaError = null) }
        launchWithLoading {
            val statusResult = repository.checkPga(normalizedEid)
            val channelsResult = repository.getPgaChannels(normalizedEid)
            val statusErrMsg = statusResult.exceptionOrNull()?.message
            _uiState.update { current ->
                current.copy(
                    pgaStatus = statusResult.getOrNull() ?: current.pgaStatus,
                    pgaChannels = channelsResult.getOrNull()?.channels ?: current.pgaChannels,
                    pgaError = if (statusResult.isFailure) {
                        statusErrMsg ?: "查询代付签约状态失败"
                    } else {
                        null
                    },
                    errorMessage = when {
                        statusResult.isFailure && channelsResult.isFailure -> {
                            statusErrMsg ?: "查询代付信息失败"
                        }
                        else -> current.errorMessage
                    },
                )
            }
        }
    }

    fun signAlipayPga(type: Int = PGAgreementType.ALIPAY) {
        _uiState.update { it.copy(pgaError = null) }
        launchWithLoading {
            repository.signAlipayPga(type = type).fold(
                onSuccess = { data ->
                    _uiState.update {
                        it.copy(
                            pgaSignResult = data,
                            pgaError = null,
                            statusMessage = "已获取支付宝代付签约参数",
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { err ->
                    val msg = formatPgaSignError(err)
                    _uiState.update { it.copy(pgaError = msg, errorMessage = msg) }
                },
            )
        }
    }

    fun signAlipayPgaAndLaunch(
        type: Int = PGAgreementType.ALIPAY,
        onSignDataReady: (AccountSignData) -> Unit,
    ) {
        _uiState.update { it.copy(pgaError = null) }
        launchWithLoading {
            repository.signAlipayPga(type = type).fold(
                onSuccess = { data ->
                    _uiState.update {
                        it.copy(
                            pgaSignResult = data,
                            pgaError = null,
                            statusMessage = "已获取支付宝代付签约参数",
                            errorMessage = null,
                        )
                    }
                    onSignDataReady(data)
                },
                onFailure = { err ->
                    val msg = formatPgaSignError(err)
                    _uiState.update { it.copy(pgaError = msg, errorMessage = msg) }
                },
            )
        }
    }

    private fun formatPgaSignError(err: Throwable): String {
        val raw = err.message ?: "获取支付宝代付签约失败"
        return if (raw.contains("-100")) {
            "$raw\n提示：新账号尚未关联机构/设备或未在支付宝小程序完成首次授权时，服务端会返回 -100。可先扫码进入任意设备，或点击下方「通过支付宝小程序绑定/签约」完成绑定后再重试。"
        } else {
            raw
        }
    }

    fun onAlipayPgaAuthFinished(
        result: AlipayLauncher.AlipayAuthResult,
        activeEid: String,
    ) {
        when {
            result.isSuccess -> {
                _uiState.update {
                    it.copy(
                        statusMessage = "支付宝代付签约成功",
                        pgaError = null,
                        errorMessage = null,
                    )
                }
                loadMaster()
                loadPgaInfo(activeEid.ifBlank { null })
            }
            result.resultCode == 6001 || result.resultCode == OpenAuthTask.Duplex -> {
                _uiState.update {
                    it.copy(
                        statusMessage = result.memo.ifBlank { "已取消签约" },
                        errorMessage = null,
                    )
                }
            }
            else -> {
                val detail = result.memo.ifBlank { "请确认已安装支付宝并重试" }
                val msg = "支付宝签约未完成 (${result.resultCode})：$detail"
                _uiState.update {
                    it.copy(
                        pgaError = msg,
                        errorMessage = msg,
                    )
                }
            }
        }
    }

    fun unsignPga(eid: String) {
        launchWithLoading {
            repository.unsignPga().fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            pgaSignResult = null,
                            statusMessage = "已解除支付宝代扣签约",
                            errorMessage = null,
                        )
                    }
                    if (eid.isNotBlank()) {
                        loadPgaInfo(eid)
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "解除代扣签约失败") }
                },
            )
        }
    }

    fun loadPoints() {
        launchWithLoading {
            val taskResult = repository.getMissionList()
            val historyResult = repository.getScoreList()
            _uiState.update { current ->
                current.copy(
                    taskData = taskResult.getOrNull() ?: current.taskData,
                    scoreHistory = historyResult.getOrNull() ?: current.scoreHistory,
                    useScoreEnabled = current.masterData?.account?.useScore?.let { it == 1 }
                        ?: current.useScoreEnabled,
                    errorMessage = when {
                        taskResult.isFailure -> taskResult.exceptionOrNull()?.message ?: "获取积分任务失败"
                        historyResult.isFailure -> historyResult.exceptionOrNull()?.message ?: "获取积分明细失败"
                        else -> current.errorMessage
                    },
                )
            }
        }
    }

    /**
     * 领取广告任务积分。
     *
     * 调用前提：广告 SDK 的奖励回调已经触发（由界面层的 [com.cloudora.app.ad.RewardedAdGate] 保证）。
     * 本方法不做任何广告结果伪造，只按原 App 语义上报奖励。
     */
    /** 当前云控的领取配置（拉取失败时用本地默认值）。 */
    private fun claimConfig(): RemoteClaimConfig =
        _uiState.value.remoteConfig?.claim ?: RemoteClaimConfig()

    fun claimMissionScore(mission: MissionInfo) {
        if (_uiState.value.claimingMissionId != null) return
        val cfg = claimConfig()
        if (!cfg.isEnabled) {
            _uiState.update {
                it.copy(
                    errorMessage = if (cfg.isHidden) {
                        "领取功能已通过云控关闭"
                    } else {
                        "领取功能已通过云控暂停，请稍后再试"
                    },
                )
            }
            return
        }
        if (_uiState.value.claimCooldownSeconds > 0) {
            _uiState.update {
                it.copy(errorMessage = "服务端限流冷却中，请 ${it.claimCooldownSeconds} 秒后再试")
            }
            return
        }
        val missionKey = mission.id ?: mission.refId ?: mission.name
        if (missionKey.isNullOrBlank()) {
            _uiState.update { it.copy(errorMessage = "该任务缺少标识，无法领取") }
            return
        }
        if ((mission.refId.isNullOrBlank() && mission.id.isNullOrBlank()) ||
            (mission.score ?: 0) <= 0
        ) {
            _uiState.update { it.copy(errorMessage = "该任务不可领取（缺少 refId 或积分为 0）") }
            return
        }
        _uiState.update { it.copy(claimingMissionId = missionKey) }
        launchWithLoading {
            val result = claimWithRetry(mission)
            if (result.isSuccess) consecutiveRateLimits = 0
            _uiState.update {
                it.copy(
                    claimingMissionId = null,
                    statusMessage = result.getOrNull()
                        ?: it.statusMessage,
                    errorMessage = result.exceptionOrNull()?.message,
                )
            }
            if (result.isSuccess) loadPoints()
        }
    }

    /**
     * 领取一个任务。
     *
     * 服务端对 `score-send` 有频率限制，超过后返回 `-98 请求过于频繁`；
     * 实测继续重试只会一直失败（且很慢），所以这里**不做自动重试**，
     * 而是立即进入本地冷却（默认 180 秒），把原因和倒计时反馈到界面。
     */
    private suspend fun claimWithRetry(mission: MissionInfo): Result<String> {
        val result = repository.claimMissionScore(mission)
        if (result.isFailure) {
            val err = result.exceptionOrNull()
            if ((err as? CloudoraApiException)?.code == -98) {
                enterClaimCooldown()
            }
        }
        return result
    }

    /** 进入领取冷却并每秒刷新剩余时间（按连续限流次数递增，避免越试越久）。 */
    private fun enterClaimCooldown() {
        consecutiveRateLimits = (consecutiveRateLimits + 1).coerceAtMost(4)
        val base = claimConfig().safeCooldownSeconds
        val seconds = when (consecutiveRateLimits) {
            1 -> base
            2 -> base * 3
            else -> base * 6
        }.coerceAtMost(21_600)
        claimCooldownJob?.cancel()
        _uiState.update { it.copy(claimCooldownSeconds = seconds) }
        claimCooldownJob = viewModelScope.launch {
            var remaining = seconds
            while (remaining > 0) {
                delay(1_000L)
                remaining--
                _uiState.update { it.copy(claimCooldownSeconds = remaining) }
            }
        }
    }

    /**
     * 一键领取：按任务列表顺序逐个领取，任务间隔 [CloudoraUiState.claimDelaySeconds] 秒，
     * 每次领取后刷新任务列表（limits 会变化），最后用积分变化做校验。
     */
    fun claimAllMissions() {
        if (_uiState.value.autoClaiming || _uiState.value.claimingMissionId != null) return
        val cfg = claimConfig()
        if (!cfg.isEnabled) {
            _uiState.update { it.copy(errorMessage = "领取功能已通过云控暂停") }
            return
        }
        if (!cfg.oneTapEnabled) {
            _uiState.update { it.copy(errorMessage = "一键领取已关闭，请逐个领取") }
            return
        }
        if (_uiState.value.claimCooldownSeconds > 0) {
            _uiState.update {
                it.copy(errorMessage = "服务端限流冷却中，请 ${it.claimCooldownSeconds} 秒后再试")
            }
            return
        }
        val before = _uiState.value.taskData?.accScoreRsp?.score
        _uiState.update { it.copy(autoClaiming = true) }
        launchWithLoading {
            var claimed = 0
            var lastError: String? = null
            try {
                var rounds = 0
                while (rounds < 50) {
                    rounds++
                    val current = _uiState.value.taskData
                    val exhausted = exhaustedRefIds(current)
                    val next = current?.missions.orEmpty().firstOrNull { m ->
                        val refId = m.refId
                        (m.score ?: 0) > 0 &&
                            !refId.isNullOrBlank() &&
                            !exhausted.contains(refId)
                    } ?: break

                    val result = claimWithRetry(next)
                    if (result.isFailure) {
                        lastError = result.exceptionOrNull()?.message
                        break
                    }
                    claimed++
                    refreshMissionSilently()
                    val delaySeconds = _uiState.value.claimDelaySeconds
                    if (delaySeconds > 0) delay(delaySeconds * 1000L)
                }
                refreshMissionSilently()
            } finally {
                val after = _uiState.value.taskData?.accScoreRsp?.score
                _uiState.update {
                    it.copy(
                        autoClaiming = false,
                        statusMessage = if (claimed > 0) {
                            "本次领取 $claimed 个任务，积分 ${before ?: "-"} → ${after ?: "-"}"
                        } else {
                            lastError ?: "没有可领取的任务"
                        },
                        errorMessage = if (claimed == 0) lastError else null,
                    )
                }
            }
        }
    }

    /** 服务端权威的"已领完"任务集合（limits 里 limit <= 0）。 */
    private fun exhaustedRefIds(taskData: TaskData?): Set<String> =
        taskData?.accScoreRsp?.limits.orEmpty()
            .filter { (it.limit ?: 0) <= 0 }
            .mapNotNull { it.refId }
            .toSet()

    private suspend fun refreshMissionSilently() {
        val data = repository.getMissionList().getOrNull() ?: return
        _uiState.update { it.copy(taskData = data) }
    }

    fun setUseScore(enabled: Boolean) {
        launchWithLoading {
            repository.setUseScore(enabled).fold(
                onSuccess = {
                    _uiState.update {
                        it.copy(
                            useScoreEnabled = enabled,
                            statusMessage = if (enabled) "积分抵扣已开启" else "积分抵扣已关闭",
                            errorMessage = null,
                        )
                    }
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "设置积分抵扣失败") }
                },
            )
        }
    }

    fun updateClaimDelay(seconds: Int) {
        _uiState.update { it.copy(claimDelaySeconds = seconds.coerceIn(0, 30)) }
    }

    fun submitDailyCheckIn() {
        val daily = _uiState.value.taskData?.dailyRSP
        val adId = daily?.adId?.trim().orEmpty()
        if (adId.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "未获取到每日签到配置，请先刷新积分页面") }
            return
        }
        val weekday = _uiState.value.taskData?.accScoreRsp?.daily?.week
            ?.takeIf { it in 1..7 }
            ?: currentIsoWeekday()

        launchWithLoading {
            var result = repository.submitDailyCheckIn(
                adId = adId,
                points = daily?.score,
                weekday = weekday,
            )
            // 原 App 语义失败时，回退成任务领取同款 body（type=101），提高兼容性
            if (result.isFailure) {
                val fallback = repository.sendScore(
                    adId = adId,
                    score = daily?.score,
                    addScoreType = com.cloudora.kmp.model.TaskType.CHECK_IN,
                    type = com.cloudora.kmp.model.TaskType.AD_TASK_TYPE,
                    weekday = weekday,
                )
                if (fallback.isSuccess) result = fallback
            }
            result.fold(
                onSuccess = { msg ->
                    _uiState.update {
                        it.copy(
                            statusMessage = msg.ifBlank { "每日签到成功" },
                            errorMessage = null,
                        )
                    }
                    loadPoints()
                },
                onFailure = { err ->
                    _uiState.update { it.copy(errorMessage = err.message ?: "每日签到失败") }
                },
            )
        }
    }
    override fun onCleared() {
        devicePollJob?.cancel()
        devicePollJob = null
        captchaJob?.cancel()
        captchaJob = null
        claimCooldownJob?.cancel()
        claimCooldownJob = null
        repository.close()
        super.onCleared()
    }

    private fun launchWithLoading(block: suspend () -> Unit) {
        viewModelScope.launch {
            activeLoads.incrementAndGet()
            _uiState.update { it.copy(isLoading = true) }
            try {
                block()
            } finally {
                val remaining = activeLoads.updateAndGet { current -> (current - 1).coerceAtLeast(0) }
                if (remaining == 0) {
                    _uiState.update { it.copy(isLoading = false) }
                }
            }
        }
    }

    private fun currentIsoWeekday(): Int {
        val dayOfWeek = Calendar.getInstance().get(Calendar.DAY_OF_WEEK)
        return when (dayOfWeek) {
            Calendar.MONDAY -> 1
            Calendar.TUESDAY -> 2
            Calendar.WEDNESDAY -> 3
            Calendar.THURSDAY -> 4
            Calendar.FRIDAY -> 5
            Calendar.SATURDAY -> 6
            Calendar.SUNDAY -> 7
            else -> 1
        }
    }

    class Factory(
        private val sessionStore: SessionStore,
        private val repositoryProvider: () -> CloudoraRepository = { CloudoraRepository(sessionStore) },
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(CloudoraViewModel::class.java)) {
                return CloudoraViewModel(sessionStore, repositoryProvider()) as T
            }
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }
}
