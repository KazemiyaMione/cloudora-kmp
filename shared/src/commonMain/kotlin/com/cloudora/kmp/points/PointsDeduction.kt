package com.cloudora.kmp.points

/**
 * 积分抵扣（积分兑代金券）换算与入口。
 *
 * 原 App 的实现（`com.ilife.lib.common.util.b#a(int)` + `com.ilife.lib.common.util.n0#c(int)`）：
 * ```
 * 元 = floor(积分 / 1000 * 100) / 100      // 1000 积分 = 1 元，向下取整到分
 * 文案 = "当前{积分}积分，可抵{元}元代金券"
 * 入口 = alipays://platformapi/startapp?appId=2019061465519660&page=/task/receive&query=uid%3D{uid}
 * ```
 * 也就是说**抵扣不是直接在本 App 内减免订单**，而是先在支付宝小程序里把积分兑成代金券，
 * 支付时再由服务端/收银台使用该代金券。本类负责换算与链接生成，拉起动作在 Android 层完成。
 */
object PointsDeduction {

    /** 兑换比例：1000 积分 = 1 元（与原 App `AmountUtil` 一致）。 */
    const val POINTS_PER_YUAN: Long = 1000L

    /** 原 App 积分代金券所在的支付宝小程序 appId。 */
    const val ALIPAY_VOUCHER_APP_ID: String = "2019061465519660"

    /** 支付宝小程序内领取/兑换代金券的页面路径。 */
    const val ALIPAY_VOUCHER_PAGE: String = "/task/receive"

    /**
     * 积分可抵的分（向下取整到分）。
     *
     * 等价于 `floor(points / 1000.0 * 100)`，用整数运算避免浮点误差：
     * `points / 10` 即 `floor(points / 1000 * 100)`。
     */
    fun pointsToCents(points: Long): Long {
        if (points <= 0L) return 0L
        return points / 10L
    }

    /** 积分可抵的元（向下取整到分，保留 2 位小数）。 */
    fun pointsToYuan(points: Long): String = formatCents(pointsToCents(points))

    /** 分 -> "1.23" 形式字符串。 */
    fun formatCents(cents: Long): String {
        val safe = if (cents < 0L) 0L else cents
        val yuan = safe / 100L
        val fraction = (safe % 100L).toString().padStart(2, '0')
        return "$yuan.$fraction"
    }

    /** "当前 N 积分，可抵 X 元代金券"；积分为 0 时给出引导文案（同原 App）。 */
    fun describe(points: Long): String {
        if (points <= 0L) return "完成任务获取积分兑换代金券"
        val cents = pointsToCents(points)
        if (cents <= 0L) {
            return "当前${points}积分，暂不足 1 分钱代金券（1000 积分 = 1 元）"
        }
        return "当前${points}积分，可抵${formatCents(cents)}元代金券"
    }

    /** 支付宝小程序领取代金券的 scheme。 */
    fun voucherUrl(uid: String): String {
        val query = urlEncode("uid=${uid.trim()}")
        return "alipays://platformapi/startapp?appId=$ALIPAY_VOUCHER_APP_ID" +
            "&page=$ALIPAY_VOUCHER_PAGE&query=$query"
    }

    private fun urlEncode(value: String): String {
        val bytes = value.encodeToByteArray()
        val hex = "0123456789ABCDEF"
        val sb = StringBuilder(bytes.size)
        for (raw in bytes) {
            val b = raw.toInt() and 0xFF
            val isUnreserved = b in 'a'.code..'z'.code ||
                b in 'A'.code..'Z'.code ||
                b in '0'.code..'9'.code ||
                b == '-'.code || b == '_'.code || b == '.'.code || b == '*'.code
            if (isUnreserved) {
                sb.append(b.toChar())
            } else if (b == ' '.code) {
                sb.append('+')
            } else {
                sb.append('%')
                sb.append(hex[b ushr 4])
                sb.append(hex[b and 0x0F])
            }
        }
        return sb.toString()
    }
}
