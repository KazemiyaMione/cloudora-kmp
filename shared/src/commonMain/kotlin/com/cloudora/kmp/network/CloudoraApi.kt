package com.cloudora.kmp.network

import com.cloudora.kmp.model.AccountSignData
import com.cloudora.kmp.model.AddScoreParm
import com.cloudora.kmp.model.UseScoreParm
import com.cloudora.kmp.model.BaseReq
import com.cloudora.kmp.model.BillData
import com.cloudora.kmp.model.DeviceDetailData
import com.cloudora.kmp.model.LoginData
import com.cloudora.kmp.model.LoginParm
import com.cloudora.kmp.model.MasterData
import com.cloudora.kmp.model.ModifyNicknameParm
import com.cloudora.kmp.model.PayChannelData
import com.cloudora.kmp.model.PointsDetailInfo
import com.cloudora.kmp.model.ProductInfo
import com.cloudora.kmp.model.QRCodeData
import com.cloudora.kmp.model.RechargeBillParm
import com.cloudora.kmp.model.RefundParm
import com.cloudora.kmp.model.SignData
import com.cloudora.kmp.model.SmsParm
import com.cloudora.kmp.model.TaskData
import com.cloudora.kmp.model.WalletInfo
import com.cloudora.kmp.model.WalletReq
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.HttpRequestBuilder
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.parameter
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.request
import io.ktor.http.ContentType
import io.ktor.http.HttpHeaders
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.serialization.json.JsonElement

class CloudoraApiException(
    val code: Int,
    override val message: String,
) : Exception(message)

open class CloudoraApi(
    private val sessionStore: SessionStore,
    private val httpClient: HttpClient = createHttpClient(),
) {

    private fun baseUrl(): String =
        sessionStore.baseUrl.trim().trimEnd('/').ifBlank { CloudoraConfig.DEFAULT_BASE_URL }

    private fun HttpRequestBuilder.applyCommonHeaders() {
        val token = sessionStore.token.trim()
        if (token.isNotEmpty()) {
            header(HttpHeaders.Authorization, token)
        }
        header("VersionCode", CloudoraConfig.VERSION_NAME)
        header(HttpHeaders.UserAgent, CloudoraConfig.USER_AGENT)
        header("ApplicationType", CloudoraConfig.APPLICATION_TYPE)
    }

    private fun <T> syncClockAndReturn(resp: BaseReq<T>): BaseReq<T> {
        val serverTime = resp.time
        if (serverTime != null && serverTime > 0L) {
            sessionStore.serveTime = serverTime
            sessionStore.localTime = currentTimeMillis()
        }
        return resp
    }

    private suspend inline fun <reified T> getApi(
        path: String,
        crossinline block: HttpRequestBuilder.() -> Unit = {},
    ): BaseReq<T> {
        val resp: BaseReq<T> = httpClient.get("${baseUrl()}$path") {
            applyCommonHeaders()
            block()
        }.body()
        return syncClockAndReturn(resp)
    }

    private suspend inline fun <reified Req, reified Resp> postApi(
        path: String,
        body: Req,
        crossinline block: HttpRequestBuilder.() -> Unit = {},
    ): BaseReq<Resp> {
        val resp: BaseReq<Resp> = httpClient.post("${baseUrl()}$path") {
            applyCommonHeaders()
            contentType(ContentType.Application.Json)
            setBody(body)
            block()
        }.body()
        return syncClockAndReturn(resp)
    }

    fun captchaUrl(seed: Long, nonce: Long): String =
        "${baseUrl()}/api/v1/captcha/?s=$seed&r=$nonce"

    suspend fun fetchCaptchaImage(seed: Long, nonce: Long): ByteArray {
        val response = httpClient.get(captchaUrl(seed, nonce)) {
            applyCommonHeaders()
        }
        if (!response.status.isSuccess()) {
            throw CloudoraApiException(
                code = response.status.value,
                message = "获取图形验证码失败 (HTTP ${response.status.value})",
            )
        }
        val bytes = response.body<ByteArray>()
        if (bytes.isEmpty()) {
            throw CloudoraApiException(
                code = -1,
                message = "图形验证码响应为空",
            )
        }
        return bytes
    }

    suspend fun sendLoginCode(parm: SmsParm): BaseReq<JsonElement> =
        postApi("/api/v1/acc/login/code", parm)

    suspend fun login(parm: LoginParm, sign: String): BaseReq<LoginData> =
        postApi("/api/v1/acc/login", parm) {
            parameter("sign", sign)
        }

    suspend fun accStat(sign: String): BaseReq<LoginData> =
        getApi("/api/v1/acc/stat") {
            parameter("sign", sign)
        }

    suspend fun logout(): BaseReq<JsonElement> =
        getApi("/api/v1/acc/logout")

    suspend fun getMaster(ad: Boolean = false): BaseReq<MasterData> =
        getApi("/api/v1/ui/app/master") {
            parameter("ad", ad)
        }

    suspend fun setFavorite(did: String, remove: Int): BaseReq<JsonElement> =
        getApi("/api/v1/dev/favo") {
            parameter("did", did)
            parameter("remove", remove)
        }

    suspend fun getDeviceHome(did: String, apply: Int = 6): BaseReq<DeviceDetailData> =
        getApi("/api/v1/ui/app/dev/home/1") {
            parameter("did", did)
            parameter("apply", apply)
        }

    suspend fun resolveQr(id: String): BaseReq<QRCodeData> =
        getApi("/api/v1/qr/use") {
            parameter("id", id)
        }

    /**
     * Follows HTTP redirects for a scanned QR URL without sending Cloudora auth headers,
     * returning the final resolved URL (or null on failure). Useful when a physical QR code
     * is a short link that redirects to a `?id=...` landing page.
     */
    suspend fun resolveRedirectUrl(url: String): String? = runCatching {
        val response = httpClient.get(url) {
            header(HttpHeaders.UserAgent, "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36")
        }
        val locationHeader = response.headers[HttpHeaders.Location]?.trim()?.takeIf { it.isNotEmpty() }
        locationHeader ?: response.request.url.toString()
    }.getOrNull()

    suspend fun startDevice(
        did: String,
        upgrade: Boolean,
        ptype: Int,
        args: String?,
        rcp: Boolean,
        cnt: Int,
        sign: String,
    ): BaseReq<JsonElement> =
        getApi("/api/v1/dev/start") {
            parameter("did", did)
            parameter("upgrade", upgrade)
            parameter("ptype", ptype)
            if (!args.isNullOrBlank()) {
                parameter("args", args)
            }
            parameter("rcp", rcp)
            parameter("cnt", cnt)
            parameter("sign", sign)
        }

    suspend fun endDevice(
        did: String,
        rcp: Boolean,
        sign: String,
    ): BaseReq<JsonElement> =
        getApi("/api/v1/dev/end") {
            parameter("did", did)
            parameter("rcp", rcp)
            parameter("sign", sign)
        }

    suspend fun checkPga(
        eid: String? = null,
        cardNo: String? = null,
        isCombine: Boolean = false,
    ): BaseReq<AccountSignData> =
        getApi("/api/v1/ui/app/pga-check") {
            if (!eid.isNullOrBlank()) {
                parameter("eid", eid.trim())
            }
            if (!cardNo.isNullOrBlank()) {
                parameter("cardNo", cardNo.trim())
            }
            parameter("isCombine", isCombine)
        }

    suspend fun getPgaChannels(eid: String? = null): BaseReq<SignData> =
        getApi("/api/v1/ui/app/acc-pgas") {
            if (!eid.isNullOrBlank()) {
                parameter("eid", eid.trim())
            }
        }

    suspend fun signPga(type: Int): BaseReq<AccountSignData> =
        getApi("/api/v1/ui/app/sign-pga") {
            parameter("type", type)
        }

    suspend fun unsignPga(): BaseReq<JsonElement> =
        getApi("/api/v1/pga/unsign-owner")

    suspend fun getWallets(eid: String? = null, all: Boolean = true): BaseReq<WalletReq> =
        getApi("/api/v1/acc/wallet/owner") {
            if (!eid.isNullOrBlank()) {
                parameter("eid", eid)
            }
            parameter("all", all)
        }

    suspend fun getWalletDetail(
        id: String,
        eid: String,
        pn: String? = null,
    ): BaseReq<WalletInfo> =
        getApi("/api/v1/acc/wallet/detail") {
            parameter("id", id)
            parameter("eid", eid)
            if (!pn.isNullOrBlank()) {
                parameter("pn", pn)
            }
        }

    suspend fun requestRefund(parm: RefundParm): BaseReq<JsonElement> =
        postApi("/api/v1/acc/wallet/refund", parm)

    open suspend fun getProducts(
        eid: String,
        type: Int? = 1,
        status: Int? = 1,
        all: Boolean? = true,
        page: Int = 0,
        size: Int = 50,
        hasCount: Boolean = true,
    ): BaseReq<List<ProductInfo>> =
        getApi("/api/v1/prd/lst") {
            parameter("eid", eid)
            if (type != null) {
                parameter("type", type)
            }
            if (status != null) {
                parameter("status", status)
            }
            if (all != null) {
                parameter("all", all)
            }
            parameter("page", page)
            parameter("size", size)
            parameter("hasCount", hasCount)
        }

    open suspend fun saveRechargeBill(parm: RechargeBillParm): BaseReq<JsonElement> =
        postApi("/api/v1/bill/save", parm)

    suspend fun getPayChannels(billId: String): BaseReq<PayChannelData> =
        getApi("/api/v1/bill/pay/channels") {
            parameter("id", billId)
        }

    suspend fun prepay(type: Int, billId: String): BaseReq<JsonElement> =
        getApi("/api/v1/trans/prepay/$type") {
            parameter("id", billId)
        }

    open suspend fun getBills(
        page: Int = 0,
        size: Int = 20,
        hasCount: Boolean = (page == 0),
        status: Int? = 0,
    ): BaseReq<List<BillData>> =
        getApi("/api/v1/bill/lst-owner") {
            parameter("page", page)
            parameter("size", size)
            parameter("hasCount", hasCount)
            if (status != null) {
                parameter("status", status)
            }
        }

    suspend fun getMissionList(): BaseReq<TaskData> =
        getApi("/api/v1/acc/score/mission-lst")

    open suspend fun getScoreList(
        page: Int = 0,
        size: Int = 20,
        hasCount: Boolean = (page == 0),
        src: Int? = null,
    ): BaseReq<List<PointsDetailInfo>> =
        getApi("/api/v1/acc/score/score-lst") {
            parameter("page", page)
            parameter("size", size)
            parameter("hasCount", hasCount)
            if (src != null) parameter("src", src)
        }

    /** 开启/关闭"消费时自动使用积分抵扣"（对应原 App 的 `useScore` 账号设置）。 */
    suspend fun setUseScore(enabled: Boolean): BaseReq<JsonElement> =
        postApi("/api/v1/acc/upt", UseScoreParm(useScore = if (enabled) 1 else 0))

    suspend fun updateNickname(name: String): BaseReq<JsonElement> =
        postApi("/api/v1/acc/upt", ModifyNicknameParm(name = name))

    suspend fun sendScore(
        parm: AddScoreParm,
        sign: String,
        s: Int = 1,
    ): BaseReq<JsonElement> =
        postApi("/api/v1/acc/score/score-send", parm) {
            parameter("sign", sign)
            parameter("s", s)
        }

    fun close() {
        httpClient.close()
    }
}
