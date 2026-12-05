package com.cloudora.kmp.crypto

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * `score-send` 签名回归（OctSigner / native BLAKE3）。
 *
 * 期望值由 native `liboct.so` 的 oracle（Unicorn 直跑真实机器码）用固定时间片算出；
 * 输入为合成 token/uid，不含真实凭据。
 *
 * 注意：`score-send` 的签名与 `/acc/stat` 同族：
 * `sign = s(ctx, f(query)+ts+token[-8:]+uid[-8:], b(token), c(path), a(ts))`，
 * 其中 `query = mission.refId`，`s3 = null`。
 */
class ScoreSendSignTest {

    private val token = "0123456789abcdef"
    private val uid = "fedcba9876543210"

    // ts = ((1796381233064 - 0) + 0) / 30000 * 30 = 1796381220
    private val nowMs = 1796381233064L

    @Test
    fun signScoreSendMatchesNativeOracle() {
        val sign = OctSigner.sign(
            token = token,
            uid = uid,
            path = "/api/v1/acc/score/score-send",
            query = "popsreen",
            s3 = null,
            nowMs = nowMs,
        )
        assertEquals("046b73402804854bf84dffd6b8cda91a", sign)
    }

    @Test
    fun signDailyCheckInMatchesNativeOracle() {
        val sign = OctSigner.sign(
            token = token,
            uid = uid,
            path = "/api/v1/acc/score/score-send",
            query = "DAILY_CHECK_IN",
            s3 = null,
            nowMs = nowMs,
        )
        assertEquals("80bf7675597bb08c95752828e342cf3d", sign)
    }

    @Test
    fun signIsStableWithinSameTimeSlice() {
        // 同一 30s 时间片内不同毫秒数应得到相同签名（nowMs 在片内偏移 13064ms，+10s 不跨片）
        val a = OctSigner.sign(token, uid, "/api/v1/acc/score/score-send", "popsreen", null, nowMs)
        val b = OctSigner.sign(token, uid, "/api/v1/acc/score/score-send", "popsreen", null, nowMs + 10_000L)
        assertEquals(a, b)
    }
}
