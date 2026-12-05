package com.cloudora.kmp.points

import kotlin.test.Test
import kotlin.test.assertEquals

class PointsDeductionTest {

    @Test
    fun pointsToCentsRoundsDownToCent() {
        // 1000 积分 = 1 元 = 100 分
        assertEquals(100L, PointsDeduction.pointsToCents(1_000L))
        // 1234 积分 = 1.234 元 -> 向下取整 1.23
        assertEquals(123L, PointsDeduction.pointsToCents(1_234L))
        // 1005 积分 = 1.005 元 -> 1.00
        assertEquals(100L, PointsDeduction.pointsToCents(1_005L))
        // 999 积分 = 0.999 元 -> 0.99
        assertEquals(99L, PointsDeduction.pointsToCents(999L))
        assertEquals(0L, PointsDeduction.pointsToCents(0L))
        assertEquals(0L, PointsDeduction.pointsToCents(-5L))
    }

    @Test
    fun formatCentsUsesTwoDecimals() {
        assertEquals("1.23", PointsDeduction.formatCents(123L))
        assertEquals("1.00", PointsDeduction.formatCents(100L))
        assertEquals("0.05", PointsDeduction.formatCents(5L))
        assertEquals("0.00", PointsDeduction.formatCents(0L))
        assertEquals("12.30", PointsDeduction.formatCents(1_230L))
    }

    @Test
    fun pointsToYuanMatchesLegacyAmountUtil() {
        assertEquals("1.23", PointsDeduction.pointsToYuan(1_234L))
        assertEquals("1.00", PointsDeduction.pointsToYuan(1_005L))
        assertEquals("0.00", PointsDeduction.pointsToYuan(0L))
    }

    @Test
    fun describeShowsGuideWhenNoPoints() {
        assertEquals("完成任务获取积分兑换代金券", PointsDeduction.describe(0L))
        assertEquals("当前500积分，可抵0.50元代金券", PointsDeduction.describe(500L))
        // 不足 1 分（<10 积分）时提示不足 1 分钱
        assertEquals(
            "当前5积分，暂不足 1 分钱代金券（1000 积分 = 1 元）",
            PointsDeduction.describe(5L),
        )
        assertEquals("当前1500积分，可抵1.50元代金券", PointsDeduction.describe(1_500L))
    }

    @Test
    fun voucherUrlPointsToAlipayMiniProgram() {
        val url = PointsDeduction.voucherUrl("11ddb6d023c06000")
        assertEquals(
            "alipays://platformapi/startapp?appId=2019061465519660" +
                "&page=/task/receive&query=uid%3D11ddb6d023c06000",
            url,
        )
    }
}
