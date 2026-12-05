package com.cloudora.kmp.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

@Serializable
data class BaseReq<T>(
    val code: Int = -1,
    val data: T? = null,
    val msg: String? = null,
    val size: Int? = null,
    val time: Long? = null,
)

@Serializable
data class LoginData(
    val adPlt: Int? = null,
    val al: LoginInfo? = null,
    val showAd: Int? = null,
)

@Serializable
data class LoginInfo(
    val oid: String? = null,
    val token: String? = null,
    val uid: String? = null,
    val eid: String? = null,
)

@Serializable
data class MasterData(
    val account: UserInfo? = null,
    val favos: List<DeviceInfo> = emptyList(),
    val pltTotalScore: String? = null,
)

@Serializable
data class UserInfo(
    val id: String? = null,
    val name: String? = null,
    @SerialName("pn") val phone: String? = null,
    val img: String? = null,
    val arrear: Double? = null,
    val useScore: Int? = null,
    @SerialName("cas") val accountSettingInfo: CollectingAccountSettingInfo? = null,
)

@Serializable
data class CollectingAccountSettingInfo(
    val oid: String? = null,
    val pkPn: String? = null,
    val status: Int? = null,
    val type: Int? = null,
)

object DeviceRunStatus {
    const val OFF = 0
    const val ON = 1
    const val ERR = 2
    const val WORK = 10
    const val FLUSH = 20
    const val PREPARE = 30
    const val FORCE_LOCKED = 98
    const val LOCKED = 99

    fun isRunning(status: Int?): Boolean =
        status == ON || status == WORK || status == FLUSH || status == PREPARE

    fun label(status: Int?): String = when (status) {
        OFF -> "已关闭"
        ON -> "已开启"
        ERR -> "设备异常"
        WORK -> "运行中"
        FLUSH -> "冲洗中"
        PREPARE -> "准备中"
        FORCE_LOCKED -> "强制禁用"
        LOCKED -> "待机"
        null -> "未知"
        else -> "状态($status)"
    }
}

@Serializable
data class DevicePropertyInfo(
    val status: Int? = null,
    val time: Long? = null,
    val mode: Int? = null,
    val out: JsonElement? = null,
    val expS: Long? = null,
    val expE: Long? = null,
    val err: Int? = null,
    val power: Int? = null,
    val pp: Int? = null,
    val etime: Long? = null,
)

@Serializable
data class DeviceInfo(
    val id: String? = null,
    val name: String? = null,
    val status: Int? = null,
    val btype: Int? = null,
    val gtype: Int? = null,
    val ntype: Int? = null,
    val prepay: Boolean? = null,
    val addr: AddressInfo? = null,
    val bm: DeviceModelInfo? = null,
    val ep: EnterpriseInfo? = null,
    val ext: DeviceExtInfo? = null,
    val gene: DevicePropertyInfo? = null,
    val subs: List<DeviceSubsInfo> = emptyList(),
)

@Serializable
data class AddressInfo(
    val prov: String? = null,
    val city: String? = null,
    val dist: String? = null,
    val detail: String? = null,
)

@Serializable
data class DeviceModelInfo(
    val brand: String? = null,
    val model: String? = null,
    val dtype: Int? = null,
    val unit: String? = null,
    val sensors: List<Int> = emptyList(),
)

@Serializable
data class EnterpriseInfo(
    val id: String? = null,
    val name: String? = null,
    val contact: EnterpriseContactInfo? = null,
    val setting: EnterpriseSettingInfo? = null,
)

@Serializable
data class EnterpriseContactInfo(
    val name: String? = null,
    val pn: String? = null,
)

@Serializable
data class EnterpriseSettingInfo(
    val olrefund: Int? = null,
    val dmode: Int? = null,
    val showAd: Int? = null,
)

@Serializable
data class DeviceExtInfo(
    val mac: String? = null,
)

@Serializable
data class DeviceSubsInfo(
    val out: Double? = null,
    val status: Int? = null,
)

@Serializable
data class PayItemInfo(
    val seq: Int? = null,
    val type: Int? = null,
)

@Serializable
data class DeviceDetailData(
    val accScore: String? = null,
    val device: DeviceInfo? = null,
    val wallet: WalletInfo? = null,
    val user: UserInfo? = null,
    val payItems: List<PayItemInfo> = emptyList(),
    val prepay: Boolean? = null,
)

@Serializable
data class QRCodeData(
    val dev: DeviceInfo? = null,
    val qr: QRCodeInfo? = null,
    val wallet: WalletInfo? = null,
)

@Serializable
data class QRCodeInfo(
    val id: String? = null,
    val no: String? = null,
    val type: Int? = null,
    val gtype: Int? = null,
)

@Serializable
data class WalletReq(
    val aw: WalletInfo? = null,
    val eps: List<WalletInfo> = emptyList(),
    val rfdProg: RefundInfo? = null,
    val vip: Int = 0,
)

@Serializable
data class WalletInfo(
    val id: String? = null,
    val ep: EnterpriseInfo? = null,
    val owner: UserInfo? = null,
    val ofCash: Double = 0.0,
    val ofGift: Double = 0.0,
    val olCash: Double = 0.0,
    val olGift: Double = 0.0,
    val total: Double = 0.0,
    val utime: Long = 0L,
)

@Serializable
data class RefundInfo(
    val count: Int? = null,
    val fail: Int? = null,
    val total: Double? = null,
    val ctime: Long? = null,
)

@Serializable
data class ProductInfo(
    val id: String? = null,
    val name: String? = null,
    val desc: String? = null,
    val curPrice: Double? = 0.0,
    val ogiPrice: Double? = 0.0,
    val count: Int? = null,
    val type: Int? = null,
    val cata: String? = null,
)

@Serializable
data class BillData(
    val id: String? = null,
    val cata: Int? = 0,
    val ctime: Long? = 0L,
    val utime: Long? = null,
    val status: Int? = 0,
    val type: Int? = 0,
    val dir: Int? = null,
    val payment: Double? = null,
    val discount: Double? = 0.0,
    val msg: String? = null,
    val note: String? = null,
    val ep: EnterpriseInfo? = null,
    val dev: DeviceInfo? = null,
)

@Serializable
data class PayChannelData(
    val channels: List<PayChannelInfo> = emptyList(),
)

@Serializable
data class PayChannelInfo(
    val id: String? = null,
    val name: String? = null,
    val desc: String? = null,
    val type: Int = 0,
    val seq: Int = 0,
)

@Serializable
data class AccountSignData(
    val id: String? = null,
    val appId: String? = null,
    val code: String? = null,
    val sign: String? = null,
    val status: Int = 0,
    val type: Int = 0,
    val uid: String? = null,
    val oId: String? = null,
)

@Serializable
data class SignData(
    val channels: List<SignInfo> = emptyList(),
)

@Serializable
data class SignInfo(
    val id: String? = null,
    val name: String? = null,
    val desc: String? = null,
    val type: Int? = null,
    val seq: Int = 0,
    val isSelected: Boolean? = null,
)

@Serializable
data class TaskData(
    val accScoreRsp: AccScoreRspInfo? = null,
    val dailyRSP: DailyRspInfo? = null,
    val lotteryEnable: Boolean? = null,
    val missions: List<MissionInfo> = emptyList(),
)

@Serializable
data class AccScoreRspInfo(
    val score: String? = null,
    val totalScore: String? = null,
    val validScore: String? = null,
    val gift: String? = null,
    val daily: AccScoreRspDailyInfo? = null,
    val limits: List<AccScoreLimitInfo> = emptyList(),
)

@Serializable
data class AccScoreLimitInfo(
    val limit: Int? = null,
    val refId: String? = null,
)

@Serializable
data class AccScoreRspDailyInfo(
    val ltime: Long? = null,
    val reword: Int? = null,
    val week: Int? = null,
)

@Serializable
data class DailyRspInfo(
    val adId: String? = null,
    val score: Int? = null,
    val config: List<DailyConfigItem> = emptyList(),
)

@Serializable
data class DailyConfigItem(
    val day: Double? = null,
    val rule: Double? = null,
    val score: Double? = null,
    val type: Int? = null,
    val msg: String? = null,
    val title: String? = null,
)

@Serializable
data class MissionInfo(
    val id: String? = null,
    val name: String? = null,
    val desc: String? = null,
    val refId: String? = null,
    val score: Int? = null,
    val limit: Int? = null,
    val type: Int? = null,
    val url: String? = null,
    val atype: Int? = null,
    val mtype: Int? = null,
    // 服务端可能下发 null，这里保持可空以免反序列化失败
    val stype: List<Int>? = null,
    val apply: List<Int>? = null,
    val range: List<Int>? = null,
    val begin: Long? = null,
    val end: Long? = null,
    val cnt: Int? = null,
    val validTime: Int? = null,
    val imgs: List<String>? = null,
)

/**
 * 积分任务类型（对应原 App 的 `com.ilife.lib.coremodel.data.enums.TaskType`）。
 *
 * `score-send` 的 `addScoreType` 传这里的 code，`type` 字段单独用于广告任务（101）。
 */
object TaskType {
    /** 正常每日签到 */
    const val CHECK_IN = 1

    /** 观看广告任务 */
    const val WATCH_AD = 2

    /** 看广告补签 */
    const val RETROACTIVE_CHECK_IN = 3

    /** 全屏激励视频任务（积分任务卡片） */
    const val FULL_AD = 4

    const val HZML_NOV = 5
    const val TAOBAO_SHANGOU = 6

    /** 广告类任务提交 `score-send` 时 `type` 固定为 101（原 App `BaseTaskFragment` 硬编码）。 */
    const val AD_TASK_TYPE = 101
}

@Serializable
data class PointsDetailInfo(
    val ctime: Long = 0L,
    val eid: String? = null,
    val msg: String? = null,
    val src: Int? = null,
    val type: Int? = null,
    val data: PointsAdInfo? = null,
)

@Serializable
data class PointsAdInfo(
    val adId: String? = null,
    val adName: String? = null,
    val score: Int? = null,
    val type: Int? = null,
)
