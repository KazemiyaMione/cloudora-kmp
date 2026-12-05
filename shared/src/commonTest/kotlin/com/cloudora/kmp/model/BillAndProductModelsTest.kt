package com.cloudora.kmp.model

import com.cloudora.kmp.network.CloudoraApi
import com.cloudora.kmp.network.CloudoraConfig
import com.cloudora.kmp.network.CloudoraJson
import com.cloudora.kmp.network.SessionStore
import com.cloudora.kmp.repository.CloudoraRepository
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BillAndProductModelsTest {

    private class FakeSessionStore(
        override var baseUrl: String = CloudoraConfig.DEFAULT_BASE_URL,
    ) : SessionStore {
        override var disclaimerAccepted: Boolean = true
        override var token: String = "synthetic-token"
        override var uid: String = "synthetic-uid"
        override var eid: String = "synthetic-eid"
        override var phone: String = ""
        override var serveTime: Long = 0L
        override var localTime: Long = 0L

        override fun clearAuth() {
            token = ""
            uid = ""
            eid = ""
            phone = ""
            serveTime = 0L
            localTime = 0L
        }
    }

    private data class BillCall(
        val page: Int,
        val size: Int,
        val hasCount: Boolean,
        val status: Int?,
    )

    private data class ProductCall(
        val eid: String,
        val type: Int?,
        val status: Int?,
        val all: Boolean?,
        val page: Int,
        val size: Int,
        val hasCount: Boolean,
    )

    private data class ScoreCall(
        val page: Int,
        val size: Int,
        val hasCount: Boolean,
    )

    private class FakeCloudoraApi(store: SessionStore) : CloudoraApi(store) {
        val billCalls = mutableListOf<BillCall>()
        val productCalls = mutableListOf<ProductCall>()
        val scoreCalls = mutableListOf<ScoreCall>()
        val savedBills = mutableListOf<RechargeBillParm>()

        override suspend fun saveRechargeBill(parm: RechargeBillParm): BaseReq<JsonElement> {
            savedBills.add(parm)
            return BaseReq(code = 0, data = JsonPrimitive(90001L))
        }

        override suspend fun getBills(
            page: Int,
            size: Int,
            hasCount: Boolean,
            status: Int?,
        ): BaseReq<List<BillData>> {
            billCalls.add(BillCall(page, size, hasCount, status))
            return if (status == null) {
                BaseReq(code = 0, data = listOf(BillData(id = "b1", dir = 1, payment = 12.5)))
            } else {
                BaseReq(code = 0, data = emptyList())
            }
        }

        override suspend fun getProducts(
            eid: String,
            type: Int?,
            status: Int?,
            all: Boolean?,
            page: Int,
            size: Int,
            hasCount: Boolean,
        ): BaseReq<List<ProductInfo>> {
            productCalls.add(ProductCall(eid, type, status, all, page, size, hasCount))
            return if (type == null && status == null) {
                BaseReq(code = 0, data = listOf(ProductInfo(id = "prd-1", name = "充值套餐", curPrice = 20.0)))
            } else {
                BaseReq(code = 0, data = emptyList())
            }
        }

        override suspend fun getScoreList(
            page: Int,
            size: Int,
            hasCount: Boolean,
            src: Int?,
        ): BaseReq<List<PointsDetailInfo>> {
            scoreCalls.add(ScoreCall(page, size, hasCount))
            return BaseReq(code = 0, data = emptyList())
        }
    }

    @Test
    fun billDataAndProductInfoTolerateNullAndMissingNumericFields() {
        val billJson = """
            {
              "id": "bill-1",
              "cata": null,
              "ctime": null,
              "utime": null,
              "status": null,
              "type": null,
              "dir": null,
              "payment": null,
              "discount": null,
              "msg": "ok"
            }
        """.trimIndent()
        val bill = CloudoraJson.decodeFromString<BillData>(billJson)
        assertEquals("bill-1", bill.id)
        assertNull(bill.cata)
        assertNull(bill.ctime)
        assertNull(bill.utime)
        assertNull(bill.status)
        assertNull(bill.type)
        assertNull(bill.dir)
        assertNull(bill.payment)
        assertNull(bill.discount)

        val emptyBill = CloudoraJson.decodeFromString<BillData>("{}")
        assertEquals(0, emptyBill.cata)
        assertEquals(0L, emptyBill.ctime)
        assertEquals(0, emptyBill.status)
        assertEquals(0, emptyBill.type)
        assertEquals(0.0, emptyBill.discount)

        val productJson = """{"id":"p-1","name":"10元充值","curPrice":null,"ogiPrice":null}"""
        val product = CloudoraJson.decodeFromString<ProductInfo>(productJson)
        assertEquals("p-1", product.id)
        assertNull(product.curPrice)
        assertNull(product.ogiPrice)

        val emptyProduct = CloudoraJson.decodeFromString<ProductInfo>("{}")
        assertEquals(0.0, emptyProduct.curPrice)
        assertEquals(0.0, emptyProduct.ogiPrice)
    }

    @Test
    fun getBillsDefaultsToZeroBasedPageAndRetriesWithoutStatusWhenEmpty() = runBlocking {
        val store = FakeSessionStore()
        val fakeApi = FakeCloudoraApi(store)
        val repo = CloudoraRepository(store, fakeApi)
        try {
            val result = repo.getBills()
            assertTrue(result.isSuccess)
            assertEquals(1, result.getOrThrow().size)
            assertEquals("b1", result.getOrThrow().first().id)

            assertEquals(
                listOf(
                    BillCall(page = 0, size = 20, hasCount = true, status = 0),
                    BillCall(page = 0, size = 20, hasCount = true, status = null),
                ),
                fakeApi.billCalls,
            )

            // Also verify 0-based default for getScoreList
            val scoreResult = repo.getScoreList()
            assertTrue(scoreResult.isSuccess)
            assertEquals(
                listOf(ScoreCall(page = 0, size = 20, hasCount = true)),
                fakeApi.scoreCalls,
            )
        } finally {
            repo.close()
        }
    }

    @Test
    fun getProductsDefaultsToZeroBasedPageWithFallbackChain() = runBlocking {
        val store = FakeSessionStore()
        val fakeApi = FakeCloudoraApi(store)
        val repo = CloudoraRepository(store, fakeApi)
        try {
            val result = repo.getProducts(eid = "E100")
            assertTrue(result.isSuccess)
            assertEquals(1, result.getOrThrow().size)
            assertEquals("prd-1", result.getOrThrow().first().id)

            assertEquals(
                listOf(
                    ProductCall(eid = "E100", type = 1, status = 1, all = true, page = 0, size = 50, hasCount = true),
                    ProductCall(eid = "E100", type = 1, status = null, all = true, page = 0, size = 50, hasCount = true),
                    ProductCall(eid = "E100", type = null, status = null, all = true, page = 0, size = 50, hasCount = true),
                ),
                fakeApi.productCalls,
            )
        } finally {
            repo.close()
        }
    }

    @Test
    fun createRechargeBillAlwaysUsesCountOneAndCataOne() = runBlocking {
        val store = FakeSessionStore()
        val fakeApi = FakeCloudoraApi(store)
        val repo = CloudoraRepository(store, fakeApi)
        try {
            // Even when ProductInfo.count is 10 (stock/quota), purchase count must be 1
            val fixedProduct = ProductInfo(
                id = "prd-100",
                name = "100元充值",
                curPrice = 100.0,
                ogiPrice = 110.0,
                count = 10,
                type = 1,
            )
            val fixedRes = repo.createRechargeBill(eid = "E100", product = fixedProduct)
            assertTrue(fixedRes.isSuccess)
            assertEquals(90001L, fixedRes.getOrThrow())

            val sentFixed = fakeApi.savedBills[0]
            assertEquals(1, sentFixed.cata)
            assertEquals(100.0, sentFixed.payment)
            assertEquals(listOf(RechargeProdParm(id = "prd-100", count = 1)), sentFixed.prds)

            // Custom-amount package (curPrice = -1.0) with explicit customPayment
            val customProduct = ProductInfo(
                id = "prd-custom",
                name = "自定义金额",
                curPrice = -1.0,
                count = 100,
                type = 1,
            )
            val customRes = repo.createRechargeBill(eid = "E100", product = customProduct, customPayment = 35.5)
            assertTrue(customRes.isSuccess)
            val sentCustom = fakeApi.savedBills[1]
            assertEquals(1, sentCustom.cata)
            assertEquals(35.5, sentCustom.payment)
            assertEquals(listOf(RechargeProdParm(id = "prd-custom", count = 1)), sentCustom.prds)

            // Reject non-positive payment when customPayment is not provided for curPrice = -1.0
            val invalidRes = repo.createRechargeBill(eid = "E100", product = customProduct)
            assertTrue(invalidRes.isFailure)
        } finally {
            repo.close()
        }
    }

    @Test
    fun deviceRunningStateModelsAndRunStatusHelpersWork() {
        val numericOutJson = """
            {
              "device": {
                "id": "dev-1",
                "name": "测试饮水机",
                "status": 1,
                "gene": {
                  "status": 10,
                  "time": 42,
                  "mode": 1,
                  "out": 1.25,
                  "expS": 1700000000000,
                  "expE": 1700000300000,
                  "err": 0,
                  "power": 1,
                  "pp": 50,
                  "etime": 1700000042000
                }
              },
              "user": {
                "id": "uid-1",
                "name": "测试用户"
              }
            }
        """.trimIndent()
        val detailNumeric = CloudoraJson.decodeFromString<DeviceDetailData>(numericOutJson)
        val geneNumeric = detailNumeric.device?.gene
        assertEquals(DeviceRunStatus.WORK, geneNumeric?.status)
        assertEquals(42L, geneNumeric?.time)
        assertEquals(1, geneNumeric?.mode)
        assertEquals(1.25, (geneNumeric?.out as? JsonPrimitive)?.doubleOrNull)
        assertEquals(1_700_000_000_000L, geneNumeric?.expS)
        assertEquals(1_700_000_300_000L, geneNumeric?.expE)
        assertEquals("uid-1", detailNumeric.user?.id)

        val stringOutJson = """
            {
              "id": "dev-2",
              "gene": {
                "status": 20,
                "out": "3.50"
              }
            }
        """.trimIndent()
        val devStringOut = CloudoraJson.decodeFromString<DeviceInfo>(stringOutJson)
        assertEquals(DeviceRunStatus.FLUSH, devStringOut.gene?.status)
        assertEquals("3.50", (devStringOut.gene?.out as? JsonPrimitive)?.contentOrNull)

        assertTrue(DeviceRunStatus.isRunning(DeviceRunStatus.ON))
        assertTrue(DeviceRunStatus.isRunning(DeviceRunStatus.WORK))
        assertTrue(DeviceRunStatus.isRunning(DeviceRunStatus.FLUSH))
        assertTrue(DeviceRunStatus.isRunning(DeviceRunStatus.PREPARE))
        assertFalse(DeviceRunStatus.isRunning(DeviceRunStatus.OFF))
        assertFalse(DeviceRunStatus.isRunning(DeviceRunStatus.ERR))
        assertFalse(DeviceRunStatus.isRunning(DeviceRunStatus.FORCE_LOCKED))
        assertFalse(DeviceRunStatus.isRunning(DeviceRunStatus.LOCKED))
        assertFalse(DeviceRunStatus.isRunning(null))

        assertEquals("已关闭", DeviceRunStatus.label(DeviceRunStatus.OFF))
        assertEquals("已开启", DeviceRunStatus.label(DeviceRunStatus.ON))
        assertEquals("设备异常", DeviceRunStatus.label(DeviceRunStatus.ERR))
        assertEquals("运行中", DeviceRunStatus.label(DeviceRunStatus.WORK))
        assertEquals("冲洗中", DeviceRunStatus.label(DeviceRunStatus.FLUSH))
        assertEquals("准备中", DeviceRunStatus.label(DeviceRunStatus.PREPARE))
        assertEquals("强制禁用", DeviceRunStatus.label(DeviceRunStatus.FORCE_LOCKED))
        assertEquals("待机", DeviceRunStatus.label(DeviceRunStatus.LOCKED))
        assertEquals("未知", DeviceRunStatus.label(null))
        assertEquals("状态(77)", DeviceRunStatus.label(77))
    }
}
