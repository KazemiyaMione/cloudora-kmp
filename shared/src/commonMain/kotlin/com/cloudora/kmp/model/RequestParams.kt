package com.cloudora.kmp.model

import kotlinx.serialization.Serializable

@Serializable
data class SmsParm(
    val un: String,
    val authCode: String? = null,
    val s: Long? = null,
)

@Serializable
data class LoginParm(
    val un: String,
    val authCode: String,
    val openCode: String? = null,
)

@Serializable
data class RechargeEnterpriseParm(
    val id: String,
)

@Serializable
data class RechargeProdParm(
    val id: String,
    val count: Int = 1,
)

@Serializable
data class RechargeUserParm(
    val id: String,
)

@Serializable
data class RechargeBillParm(
    val ep: RechargeEnterpriseParm,
    val prds: List<RechargeProdParm>,
    val owner: RechargeUserParm,
    val contact: RechargeUserParm? = null,
    val cata: Int = 3,
    val note: String? = null,
    val payment: Double,
)

@Serializable
data class RefundParm(
    val eid: String,
    val type: Int = 23,
)

@Serializable
data class AddScoreParm(
    val adId: String,
    val addScore: Int? = null,
    val addScoreType: Int? = null,
    /**
     * 广告类任务固定 101；签到类任务为 null（不序列化）。
     * 原 App 的构造顺序为 `AddScoreParm(adId, type, weekday, addScoreType, addScore)`。
     */
    val type: Int? = null,
    val weekday: Int? = null,
)

/** `POST /api/v1/acc/upt`：积分抵扣开关。 */
@Serializable
data class UseScoreParm(
    val useScore: Int,
)

object PaymentType {
    const val WECHAT_APP = 11
    const val ALIPAY_APP = 21
    const val ALIPAY_APPLET = 23
    const val UNIONPAY_APP = 41
    const val BANKABC_APP = 52
    const val WALLET = 91
    const val THIRD = 93
}

@Serializable
data class ModifyNicknameParm(
    val name: String,
)

object PGAgreementType {
    const val WECHAT = 10
    const val ALIPAY = 20
    const val UNIONPAY = 40
}
