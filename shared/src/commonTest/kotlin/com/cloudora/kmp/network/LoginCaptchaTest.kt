package com.cloudora.kmp.network

import com.cloudora.kmp.model.SmsParm
import com.cloudora.kmp.repository.CloudoraRepository
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.long
import kotlin.test.Test
import kotlin.test.assertEquals

class LoginCaptchaTest {

    private class FakeSessionStore(
        override var baseUrl: String = CloudoraConfig.DEFAULT_BASE_URL,
    ) : SessionStore {
        override var disclaimerAccepted: Boolean = false
        override var token: String = ""
        override var uid: String = ""
        override var eid: String = ""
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

    @Test
    fun smsParmSerializesUnAuthCodeAndLongSeed() {
        val parm = SmsParm(
            un = "13800000000",
            authCode = "ab12",
            s = 987_654_321L,
        )
        val rawJson = CloudoraJson.encodeToString(parm)
        val obj = CloudoraJson.parseToJsonElement(rawJson).jsonObject

        assertEquals("13800000000", obj["un"]?.jsonPrimitive?.content)
        assertEquals("ab12", obj["authCode"]?.jsonPrimitive?.content)
        assertEquals(987_654_321L, obj["s"]?.jsonPrimitive?.long)

        val decoded = CloudoraJson.decodeFromString<SmsParm>(rawJson)
        assertEquals(parm, decoded)
    }

    @Test
    fun captchaUrlFormatsSeedAndNonceAgainstNormalizedBaseUrl() {
        val store = FakeSessionStore(baseUrl = "https://example.invalid///")
        val api = CloudoraApi(store)
        val repo = CloudoraRepository(store, api)
        try {
            val expected = "https://example.invalid/api/v1/captcha/?s=123456789&r=1700000000123"
            assertEquals(expected, api.captchaUrl(seed = 123_456_789L, nonce = 1_700_000_000_123L))
            assertEquals(expected, repo.captchaUrl(seed = 123_456_789L, nonce = 1_700_000_000_123L))
        } finally {
            repo.close()
        }
    }
}
