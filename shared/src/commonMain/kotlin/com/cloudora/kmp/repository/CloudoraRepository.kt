package com.cloudora.kmp.repository

import com.cloudora.kmp.crypto.OctSigner
import com.cloudora.kmp.model.AccountSignData
import com.cloudora.kmp.model.AddScoreParm
import com.cloudora.kmp.model.BaseReq
import com.cloudora.kmp.model.BillData
import com.cloudora.kmp.model.DeviceDetailData
import com.cloudora.kmp.model.LoginData
import com.cloudora.kmp.model.LoginParm
import com.cloudora.kmp.model.MasterData
import com.cloudora.kmp.model.PGAgreementType
import com.cloudora.kmp.model.PayChannelData
import com.cloudora.kmp.model.PaymentType
import com.cloudora.kmp.model.PointsDetailInfo
import com.cloudora.kmp.model.ProductInfo
import com.cloudora.kmp.model.QRCodeData
import com.cloudora.kmp.model.RechargeBillParm
import com.cloudora.kmp.model.RechargeEnterpriseParm
import com.cloudora.kmp.model.RechargeProdParm
import com.cloudora.kmp.model.RechargeUserParm
import com.cloudora.kmp.model.RefundParm
import com.cloudora.kmp.model.SignData
import com.cloudora.kmp.model.SmsParm
import com.cloudora.kmp.model.MissionInfo
import com.cloudora.kmp.model.TaskData
import com.cloudora.kmp.model.TaskType
import com.cloudora.kmp.model.WalletInfo
import com.cloudora.kmp.model.WalletReq
import com.cloudora.kmp.network.CloudoraApi
import com.cloudora.kmp.network.CloudoraApiException
import com.cloudora.kmp.network.SessionStore
import com.cloudora.kmp.network.currentTimeMillis
import com.cloudora.kmp.qr.QrCodeParser
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

class CloudoraRepository(
    private val sessionStore: SessionStore,
    private val api: CloudoraApi = CloudoraApi(sessionStore),
) {

    private fun <T> requireSuccess(resp: BaseReq<T>, defaultError: String = "请求失败"): BaseReq<T> {
        if (resp.code != 0) {
            val detail = resp.msg?.takeIf { it.isNotBlank() } ?: defaultError
            val message = if (resp.code == -99) {
                "登录态已失效，请重新登录 ($detail)"
            } else {
                "$detail (code=${resp.code})"
            }
            throw CloudoraApiException(resp.code, message)
        }
        return resp
    }

    private fun <T> requireData(resp: BaseReq<T>, defaultError: String = "响应数据为空"): T {
        val checked = requireSuccess(resp, defaultError)
        return checked.data ?: throw CloudoraApiException(checked.code, checked.msg ?: defaultError)
    }

    private fun extractString(element: JsonElement?, fallback: String = "操作成功"): String =
        when (element) {
            null, is JsonNull -> fallback
            is JsonPrimitive -> element.contentOrNull?.takeIf { it.isNotBlank() } ?: fallback
            else -> element.toString()
        }

    private fun signPath(path: String, query: String = "", s3: String? = null): String =
        OctSigner.sign(
            token = sessionStore.token,
            uid = sessionStore.uid,
            path = path,
            query = query,
            s3 = s3,
            nowMs = currentTimeMillis(),
            localTime = sessionStore.localTime,
            serveTime = sessionStore.serveTime,
        )

    private fun persistLoginData(data: LoginData, phone: String? = null) {
        val info = data.al
        if (info != null) {
            info.token?.takeIf { it.isNotBlank() }?.let { sessionStore.token = it }
            info.uid?.takeIf { it.isNotBlank() }?.let { sessionStore.uid = it }
            info.eid?.takeIf { it.isNotBlank() }?.let { sessionStore.eid = it }
        }
        phone?.takeIf { it.isNotBlank() }?.let { sessionStore.phone = it }
    }

    fun captchaUrl(seed: Long, nonce: Long): String =
        api.captchaUrl(seed, nonce)

    suspend fun fetchCaptchaImage(seed: Long, nonce: Long): Result<ByteArray> = runCatching {
        api.fetchCaptchaImage(seed = seed, nonce = nonce)
    }

    suspend fun sendLoginCode(
        phone: String,
        captchaCode: String,
        captchaSeed: Long,
    ): Result<Unit> = runCatching {
        val trimmedPhone = phone.trim()
        val trimmedCaptcha = captchaCode.trim()
        require(trimmedPhone.isNotEmpty()) { "手机号不能为空" }
        require(trimmedCaptcha.isNotEmpty()) { "图形验证码不能为空" }
        requireSuccess(
            api.sendLoginCode(
                SmsParm(
                    un = trimmedPhone,
                    authCode = trimmedCaptcha,
                    s = captchaSeed,
                ),
            ),
            "发送验证码失败",
        )
    }

    suspend fun loginWithCode(phone: String, code: String): Result<LoginData> = runCatching {
        val trimmedPhone = phone.trim()
        val trimmedCode = code.trim()
        require(trimmedPhone.isNotEmpty()) { "手机号不能为空" }
        require(trimmedCode.isNotEmpty()) { "验证码不能为空" }
        val sign = OctSigner.sign(
            token = "",
            uid = "",
            path = "/api/v1/acc/login",
            query = OctSigner.buildLoginQuery(trimmedPhone, trimmedCode),
            s3 = trimmedPhone,
            nowMs = currentTimeMillis(),
            localTime = sessionStore.localTime,
            serveTime = sessionStore.serveTime,
        )
        val data = requireData(
            api.login(LoginParm(un = trimmedPhone, authCode = trimmedCode), sign = sign),
            "登录失败",
        )
        persistLoginData(data, phone = trimmedPhone)
        data
    }

    suspend fun verifySession(): Result<LoginData> = runCatching {
        val sign = signPath(path = "/api/v1/acc/stat", query = "")
        val data = requireData(api.accStat(sign = sign), "校验登录态失败")
        persistLoginData(data)
        data
    }

    suspend fun loginWithToken(token: String, uid: String): Result<LoginData> = runCatching {
        val trimmedToken = token.trim()
        val trimmedUid = uid.trim()
        require(trimmedToken.isNotEmpty()) { "Token 不能为空" }
        require(trimmedUid.isNotEmpty()) { "UID 不能为空" }

        val prevToken = sessionStore.token
        val prevUid = sessionStore.uid
        sessionStore.token = trimmedToken
        sessionStore.uid = trimmedUid
        try {
            verifySession().getOrThrow()
        } catch (t: Throwable) {
            sessionStore.token = prevToken
            sessionStore.uid = prevUid
            throw t
        }
    }

    suspend fun logout(): Result<Unit> = runCatching {
        try {
            if (sessionStore.token.isNotBlank()) {
                api.logout()
            }
        } finally {
            sessionStore.clearAuth()
        }
    }

    suspend fun getMaster(): Result<MasterData> = runCatching {
        val data = requireData(api.getMaster(ad = false), "获取首页数据失败")
        data.account?.phone?.takeIf { it.isNotBlank() }?.let { sessionStore.phone = it }
        if (sessionStore.eid.isBlank()) {
            data.favos.firstOrNull()?.ep?.id?.takeIf { it.isNotBlank() }?.let { sessionStore.eid = it }
        }
        data
    }

    suspend fun setFavorite(did: String, remove: Boolean): Result<Unit> = runCatching {
        val trimmed = did.trim()
        require(trimmed.isNotEmpty()) { "设备 ID 不能为空" }
        requireSuccess(api.setFavorite(did = trimmed, remove = if (remove) 1 else 0), "更新收藏状态失败")
    }

    suspend fun getDeviceHome(did: String, apply: Int = 6): Result<DeviceDetailData> = runCatching {
        val trimmed = did.trim()
        require(trimmed.isNotEmpty()) { "设备 ID 不能为空" }
        requireData(api.getDeviceHome(did = trimmed, apply = apply), "获取设备详情失败")
    }

    suspend fun resolveQr(rawQr: String): Result<QRCodeData> = runCatching {
        val cleaned = QrCodeParser.sanitize(rawQr)
        require(cleaned.isNotEmpty()) { "二维码内容不能为空" }

        val triedIds = LinkedHashSet<String>()
        var lastError: Throwable? = null

        suspend fun tryCandidates(candidates: List<String>): QRCodeData? {
            for (candidate in candidates) {
                if (!triedIds.add(candidate)) continue
                try {
                    return requireData(api.resolveQr(id = candidate), "二维码解析失败")
                } catch (e: Throwable) {
                    lastError = e
                }
            }
            return null
        }

        // 1. Try candidates extracted directly from the scanned/input string
        val directCandidates = QrCodeParser.extractQrCandidates(cleaned)
        tryCandidates(directCandidates)?.let { return@runCatching it }

        // 2. If it's an HTTP(S) URL (e.g. short-link redirect like WeChat follows),
        //    follow redirects and retry parsing the final URL
        if (QrCodeParser.isHttpUrl(cleaned)) {
            val redirected = api.resolveRedirectUrl(cleaned)
            if (!redirected.isNullOrBlank() && redirected != cleaned) {
                val redirectCandidates = QrCodeParser.extractQrCandidates(redirected)
                tryCandidates(redirectCandidates)?.let { return@runCatching it }
            }
        }

        throw lastError ?: CloudoraApiException(-1, "二维码解析失败")
    }

    fun extractDeviceIdFromQr(rawQr: String): String? =
        QrCodeParser.extractDirectDeviceId(rawQr)

    suspend fun startDevice(
        did: String,
        ptype: Int = PaymentType.WALLET,
        upgrade: Boolean = false,
        args: String? = null,
        rcp: Boolean = false,
        cnt: Int = 1,
    ): Result<String> = runCatching {
        val trimmed = did.trim()
        require(trimmed.isNotEmpty()) { "设备 ID 不能为空" }
        val query = OctSigner.buildDevStartQuery(
            did = trimmed,
            upgrade = upgrade,
            ptype = ptype,
            args = args,
            rcp = rcp,
            cnt = cnt,
        )
        val sign = signPath(path = "/api/v1/dev/start", query = query)
        val resp = requireSuccess(
            api.startDevice(
                did = trimmed,
                upgrade = upgrade,
                ptype = ptype,
                args = args,
                rcp = rcp,
                cnt = cnt,
                sign = sign,
            ),
            "启动设备失败",
        )
        extractString(resp.data, resp.msg?.takeIf { it.isNotBlank() } ?: "设备启动指令已发送")
    }

    suspend fun endDevice(did: String, rcp: Boolean = false): Result<String> = runCatching {
        val trimmed = did.trim()
        require(trimmed.isNotEmpty()) { "设备 ID 不能为空" }
        val query = OctSigner.buildDevEndQuery(did = trimmed, rcp = rcp)
        val sign = signPath(path = "/api/v1/dev/end", query = query)
        val resp = requireSuccess(
            api.endDevice(did = trimmed, rcp = rcp, sign = sign),
            "结束使用失败",
        )
        extractString(resp.data, resp.msg?.takeIf { it.isNotBlank() } ?: "设备已停止")
    }

    suspend fun checkPga(
        eid: String? = null,
        cardNo: String? = null,
        isCombine: Boolean = false,
    ): Result<AccountSignData> = runCatching {
        val normalizedEid = eid?.trim()?.takeIf { it.isNotEmpty() }
        val resp = api.checkPga(eid = normalizedEid, cardNo = cardNo, isCombine = isCombine)
        // Official app (BasePayActivity.X): code 5, -88, -87 mean "not signed yet", not a fatal error.
        if (resp.code == 5 || resp.code == -88 || resp.code == -87) {
            return@runCatching resp.data?.copy(status = 0) ?: AccountSignData(status = 0)
        }
        requireSuccess(resp, "查询签约状态失败")
        resp.data ?: AccountSignData()
    }

    suspend fun getPgaChannels(eid: String? = null): Result<SignData> = runCatching {
        val normalizedEid = eid?.trim()?.takeIf { it.isNotEmpty() }
        val resp = requireSuccess(api.getPgaChannels(eid = normalizedEid), "获取签约渠道失败")
        resp.data ?: SignData()
    }

    suspend fun signAlipayPga(type: Int = PGAgreementType.ALIPAY): Result<AccountSignData> = runCatching {
        requireData(api.signPga(type = type), "获取支付宝代付签约信息失败")
    }

    suspend fun unsignPga(): Result<Unit> = runCatching {
        requireSuccess(api.unsignPga(), "解除代扣签约失败")
    }

    suspend fun getWallets(eid: String? = null, all: Boolean = true): Result<WalletReq> = runCatching {
        val resp = requireSuccess(api.getWallets(eid = eid, all = all), "获取钱包列表失败")
        resp.data ?: WalletReq()
    }

    suspend fun getWalletDetail(eid: String, pn: String? = null): Result<WalletInfo> = runCatching {
        val trimmedEid = eid.trim()
        require(trimmedEid.isNotEmpty()) { "企业 ID 不能为空" }
        val walletId = sessionStore.uid.trim() + trimmedEid
        requireData(api.getWalletDetail(id = walletId, eid = trimmedEid, pn = pn), "获取钱包详情失败")
    }

    suspend fun requestRefund(eid: String): Result<String> = runCatching {
        val trimmedEid = eid.trim()
        require(trimmedEid.isNotEmpty()) { "企业 ID 不能为空" }
        val resp = requireSuccess(
            api.requestRefund(RefundParm(eid = trimmedEid, type = PaymentType.ALIPAY_APPLET)),
            "申请退款失败",
        )
        extractString(resp.data, resp.msg?.takeIf { it.isNotBlank() } ?: "退款申请已提交")
    }

    suspend fun getProducts(
        eid: String,
        type: Int? = 1,
        page: Int = 0,
        size: Int = 50,
    ): Result<List<ProductInfo>> = runCatching {
        val trimmedEid = eid.trim()
        require(trimmedEid.isNotEmpty()) { "企业 ID 不能为空" }

        val firstResp = requireSuccess(
            api.getProducts(
                eid = trimmedEid,
                type = type,
                status = 1,
                all = true,
                page = page,
                size = size,
                hasCount = true,
            ),
            "获取充值商品失败",
        )
        var list = firstResp.data.orEmpty()
        if (list.isEmpty() && page == 0) {
            val secondResp = requireSuccess(
                api.getProducts(
                    eid = trimmedEid,
                    type = type,
                    status = null,
                    all = true,
                    page = 0,
                    size = size,
                    hasCount = true,
                ),
                "获取充值商品失败",
            )
            list = secondResp.data.orEmpty()
        }
        if (list.isEmpty() && page == 0 && type != null) {
            val thirdResp = requireSuccess(
                api.getProducts(
                    eid = trimmedEid,
                    type = null,
                    status = null,
                    all = true,
                    page = 0,
                    size = size,
                    hasCount = true,
                ),
                "获取充值商品失败",
            )
            list = thirdResp.data.orEmpty()
        }
        list
    }

    suspend fun createRechargeBill(
        eid: String,
        product: ProductInfo,
        customPayment: Double? = null,
    ): Result<Long> = runCatching {
        val trimmedEid = eid.trim()
        val productId = product.id?.trim().orEmpty()
        val uid = sessionStore.uid.trim()
        require(trimmedEid.isNotEmpty()) { "企业 ID 不能为空" }
        require(productId.isNotEmpty()) { "商品 ID 不能为空" }
        require(uid.isNotEmpty()) { "当前用户 UID 不能为空" }

        val basePrice = product.curPrice ?: 0.0
        val payment = if (basePrice < 0.0) {
            customPayment ?: 0.0
        } else {
            customPayment ?: basePrice
        }
        require(payment > 0.0) { "充值金额必须大于 0" }

        val parm = RechargeBillParm(
            ep = RechargeEnterpriseParm(id = trimmedEid),
            prds = listOf(RechargeProdParm(id = productId, count = 1)),
            owner = RechargeUserParm(id = uid),
            contact = RechargeUserParm(id = uid),
            cata = RECHARGE_BILL_CATA,
            payment = payment,
        )
        val resp = requireSuccess(api.saveRechargeBill(parm), "创建充值账单失败")
        val prim = resp.data as? JsonPrimitive
        val billId = prim?.longOrNull ?: prim?.contentOrNull?.toLongOrNull()
        billId ?: throw CloudoraApiException(resp.code, "无法解析账单 ID")
    }

    suspend fun getPayChannels(billId: String): Result<PayChannelData> = runCatching {
        val trimmed = billId.trim()
        require(trimmed.isNotEmpty()) { "账单 ID 不能为空" }
        val resp = requireSuccess(api.getPayChannels(billId = trimmed), "获取支付渠道失败")
        resp.data ?: PayChannelData()
    }

    suspend fun prepayAlipay(billId: String): Result<String> = runCatching {
        val trimmed = billId.trim()
        require(trimmed.isNotEmpty()) { "账单 ID 不能为空" }
        val resp = requireSuccess(api.prepay(type = PaymentType.ALIPAY_APP, billId = trimmed), "支付宝预支付失败")
        val orderInfo = extractString(resp.data, "")
        require(orderInfo.isNotBlank()) { "未获取到支付宝支付参数" }
        orderInfo
    }

    suspend fun getBills(
        page: Int = 0,
        size: Int = 20,
        status: Int? = 0,
    ): Result<List<BillData>> = runCatching {
        val firstResp = requireSuccess(
            api.getBills(page = page, size = size, hasCount = (page == 0), status = status),
            "获取账单列表失败",
        )
        val list = firstResp.data.orEmpty()
        if (list.isEmpty() && page == 0 && status == 0) {
            val retryResp = requireSuccess(
                api.getBills(page = 0, size = size, hasCount = true, status = null),
                "获取账单列表失败",
            )
            retryResp.data.orEmpty()
        } else {
            list
        }
    }

    suspend fun getMissionList(): Result<TaskData> = runCatching {
        val resp = requireSuccess(api.getMissionList(), "获取积分任务失败")
        resp.data ?: TaskData()
    }

    suspend fun getScoreList(
        page: Int = 0,
        size: Int = 20,
        src: Int? = null,
    ): Result<List<PointsDetailInfo>> = runCatching {
        val resp = requireSuccess(
            api.getScoreList(page = page, size = size, hasCount = (page == 0), src = src),
            "获取积分明细失败",
        )
        resp.data ?: emptyList()
    }

    /**
     * 通用积分上报（`/api/v1/acc/score/score-send`）。
     *
     * 签名使用 native [OctSigner]（BLAKE3），与原 App 调用点一致：
     * `OctUtil.e(ctx, adId, "/api/v1/acc/score/score-send", null)`
     * → `query = adId`、`s3 = null`。
     *
     * @param type 原 App 语义：广告任务 101；签到/补签传 null
     * @param addScoreType 1=签到，3=补签，4=激励视频
     */
    suspend fun sendScore(
        adId: String,
        score: Int?,
        addScoreType: Int,
        type: Int? = null,
        weekday: Int? = null,
    ): Result<String> = runCatching {
        val trimmedAdId = adId.trim()
        require(trimmedAdId.isNotEmpty()) { "缺少积分活动标识 (adId)" }
        require(sessionStore.token.isNotBlank() && sessionStore.uid.isNotBlank()) {
            "登录态已失效，请重新登录"
        }
        val sign = signPath(path = SCORE_SEND_PATH, query = trimmedAdId)
        val parm = AddScoreParm(
            adId = trimmedAdId,
            addScore = score,
            addScoreType = addScoreType,
            type = type,
            weekday = weekday,
        )
        val resp = requireSuccess(
            api.sendScore(parm = parm, sign = sign, s = 1),
            "积分领取失败",
        )
        extractString(resp.data, resp.msg?.takeIf { it.isNotBlank() } ?: "领取成功")
    }

    /**
     * 领取广告任务积分（按任务 `refId` 上报，`type=101`、`addScoreType=4`）。
     *
     * 说明：服务端以客户端上报为准，本客户端不内置广告 SDK；
     * 如需严格合规，请在接入真实激励视频后再上报。
     */
    suspend fun claimMissionScore(mission: MissionInfo): Result<String> = runCatching {
        val adId = mission.refId?.takeIf { it.isNotBlank() }
            ?: mission.id?.takeIf { it.isNotBlank() }
            ?: throw IllegalArgumentException("该任务缺少 refId，无法领取")
        sendScore(
            adId = adId,
            score = mission.score,
            addScoreType = TaskType.FULL_AD,
            type = TaskType.AD_TASK_TYPE,
        ).getOrThrow()
    }

    /** 每日签到（`type=null`、`addScoreType=1`、带 weekday，按原 App 语义）。 */
    suspend fun submitDailyCheckIn(
        adId: String,
        points: Int?,
        weekday: Int?,
    ): Result<String> = sendScore(
        adId = adId,
        score = points,
        addScoreType = TaskType.CHECK_IN,
        type = null,
        weekday = weekday,
    )

    /** 看广告补签（`addScoreType=3`）。 */
    suspend fun claimRetroactiveCheckIn(
        adId: String,
        points: Int?,
        weekday: Int?,
    ): Result<String> = sendScore(
        adId = adId,
        score = points,
        addScoreType = TaskType.RETROACTIVE_CHECK_IN,
        type = null,
        weekday = weekday,
    )

    /** 积分抵扣开关（`/api/v1/acc/upt`，对应账号 `useScore` 设置）。 */
    suspend fun setUseScore(enabled: Boolean): Result<Unit> = runCatching {
        requireSuccess(api.setUseScore(enabled), "设置积分抵扣失败")
    }

    /** 修改账号昵称（`/api/v1/acc/upt`，对应原 App `ModifyNameActivity` / `ModifyUserInfoParm.name`）。 */
    suspend fun updateNickname(name: String): Result<Unit> = runCatching {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "昵称不能为空" }
        require(trimmed.length <= 24) { "昵称长度不能超过 24 个字符" }
        requireSuccess(api.updateNickname(trimmed), "修改昵称失败")
    }

    fun close() {
        api.close()
    }

    private companion object {
        const val SCORE_SEND_PATH = "/api/v1/acc/score/score-send"
        const val RECHARGE_BILL_CATA = 1
    }
}
