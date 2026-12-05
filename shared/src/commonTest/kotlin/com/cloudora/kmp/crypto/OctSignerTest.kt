package com.cloudora.kmp.crypto

import kotlin.test.Test
import kotlin.test.assertEquals

class OctSignerTest {

    private fun syntheticMessage(length: Int): ByteArray =
        ByteArray(length) { i -> ((i * 37 + 11) % 95 + 32).toByte() }

    @Test
    fun oracleVectorHello() {
        val actual = OctSigner.signRaw(
            msg = "hello".encodeToByteArray(),
            x = "aaaaaaaa",
            y = "bbbbbbbb",
            z = "cccccccc",
        )
        assertEquals("ed1d762187ef2c2a9b0261650a27fa9d", actual)
    }

    @Test
    fun oracleVectorsMultiBlockAndMultiChunk() {
        val expectedByLength = listOf(
            0 to "45977ca41ded62811cbc8b3614ad5797",
            1 to "61c27318b84a68fedf6aca247ab2c847",
            5 to "4a04454caeeffa5b2713109da837c2c1",
            63 to "c5cad7379300356c46a551ec124e9580",
            64 to "03fd54ab11a5fc6cbe37d8fe822bf500",
            65 to "6a037d8e719a0cbbd1b7245aa4cbe62d",
            128 to "82b27ad2ee6602294c30852b47710284",
            1023 to "f4b0708c8e86ca02afc29caa777072e1",
            1024 to "ca34e6bb7dae3eb1c82a85566a20d1cf",
            1025 to "e00407fc7143494122702e5331737b91",
            2500 to "3dab5881fa30ce397b9938041417e02a",
        )

        for ((length, expectedHex) in expectedByLength) {
            val actual = OctSigner.signRaw(
                msg = syntheticMessage(length),
                x = "12345678",
                y = "abcdefgh",
                z = "99887766",
            )
            assertEquals(expectedHex, actual, "Mismatch for synthetic message length=$length")
        }
    }

    @Test
    fun tslotAppliesClockSkewCorrectly() {
        // Formula: ((nowMs - localTime) + serveTime) / 30000L * 30L
        assertEquals(1_700_000_010L, OctSigner.tslot(nowMs = 1_700_000_029_999L, localTime = 0L, serveTime = 0L))
        // When serveTime is +60s ahead of localTime, adjusted time advances by +60s (+60s in ts)
        assertEquals(
            1_700_000_070L,
            OctSigner.tslot(
                nowMs = 1_700_000_015_000L,
                localTime = 1_700_000_000_000L,
                serveTime = 1_700_000_060_000L,
            ),
        )
        // When serveTime is -60s behind localTime, adjusted time moves back by -60s
        assertEquals(
            1_699_999_950L,
            OctSigner.tslot(
                nowMs = 1_700_000_015_000L,
                localTime = 1_700_000_000_000L,
                serveTime = 1_699_999_940_000L,
            ),
        )
    }

    @Test
    fun sortQuerySortsByParameterKey() {
        assertEquals("", OctSigner.sortQuery(null))
        assertEquals("", OctSigner.sortQuery(""))
        assertEquals(
            "cnt=1&did=10001&ptype=91&rcp=false&upgrade=false",
            OctSigner.sortQuery("did=10001&upgrade=false&ptype=91&rcp=false&cnt=1"),
        )
        assertEquals(
            "a=2&b=1",
            OctSigner.sortQuery("b=1&a=2"),
        )
    }

    @Test
    fun mid8ExtractsCenterEightCharsOrPads() {
        assertEquals("00000000", OctSigner.mid8(null))
        assertEquals("00000000", OctSigner.mid8("   "))
        assertEquals("0000abcd", OctSigner.mid8("abcd"))
        assertEquals("12345678", OctSigner.mid8("12345678"))
        // length=12 -> start=(12-8)/2=2 -> indices [2..9]
        assertEquals("23456789", OctSigner.mid8("0123456789ab"))
        // length=13 -> start=(13-8)/2=2 -> indices [2..9]
        assertEquals("23456789", OctSigner.mid8("0123456789abc"))
    }

    @Test
    fun alnum8NormalizesAndTakesLastEight() {
        assertEquals("00000000", OctSigner.alnum8(null))
        assertEquals("1accstat", OctSigner.alnum8("/api/v1/acc/stat"))
        assertEquals("devstart", OctSigner.alnum8("/api/v1/dev/start"))
        assertEquals("oresend", OctSigner.alnum8("/api/v1/acc/score/score-send").takeLast(7))
        assertEquals("coresend", OctSigner.alnum8("/api/v1/acc/score/score-send"))
        assertEquals("0000ab12", OctSigner.alnum8("  AB-12! "))
    }

    @Test
    fun last8PadPadsAndTruncatesFromRight() {
        assertEquals("00000000", OctSigner.last8Pad(null))
        assertEquals("00012345", OctSigner.last8Pad("12345"))
        assertEquals("23456789", OctSigner.last8Pad("0123456789"))
    }

    @Test
    fun signHandlesStandardAndNonBlankS3Branch() {
        val nowMs = 1_700_000_010_000L
        val tsStr = OctSigner.tslot(nowMs).toString()

        // Standard branch (s3 = null): msg = sortQuery(query) + ts + token.takeLast(8) + uid.takeLast(8)
        val token = "tok_0123456789abcdef"
        val uid = "uid_9876543210fedcba"
        val path = "/api/v1/acc/stat"
        val expectedStandard = OctSigner.signRaw(
            msg = (tsStr + token.takeLast(8) + uid.takeLast(8)).encodeToByteArray(),
            x = OctSigner.mid8(token),
            y = OctSigner.alnum8(path),
            z = OctSigner.last8Pad(tsStr),
        )
        assertEquals(
            expectedStandard,
            OctSigner.sign(
                token = token,
                uid = uid,
                path = path,
                query = "",
                s3 = null,
                nowMs = nowMs,
            ),
        )

        // Non-blank s3 branch with blank token: msg = sortQuery(query), keyToken = s3
        val s3Fallback = "alt_secret_token_99"
        val query = "b=2&a=1"
        val expectedS3 = OctSigner.signRaw(
            msg = "a=1&b=2".encodeToByteArray(),
            x = OctSigner.mid8(s3Fallback),
            y = OctSigner.alnum8(path),
            z = OctSigner.last8Pad(tsStr),
        )
        assertEquals(
            expectedS3,
            OctSigner.sign(
                token = "",
                uid = uid,
                path = path,
                query = query,
                s3 = s3Fallback,
                nowMs = nowMs,
            ),
        )

        // Non-blank s3 branch with non-blank token: msg = sortQuery(query), keyToken = token
        val expectedS3WithToken = OctSigner.signRaw(
            msg = "a=1&b=2".encodeToByteArray(),
            x = OctSigner.mid8(token),
            y = OctSigner.alnum8(path),
            z = OctSigner.last8Pad(tsStr),
        )
        assertEquals(
            expectedS3WithToken,
            OctSigner.sign(
                token = token,
                uid = uid,
                path = path,
                query = query,
                s3 = s3Fallback,
                nowMs = nowMs,
            ),
        )
    }

    @Test
    fun devQueryBuildersFormatParametersAsExpected() {
        assertEquals(
            "did=12345&upgrade=false&ptype=91&rcp=false&cnt=1",
            OctSigner.buildDevStartQuery(
                did = "12345",
                upgrade = false,
                ptype = 91,
                args = null,
                rcp = false,
                cnt = 1,
            ),
        )
        assertEquals(
            "did=12345&upgrade=false&ptype=91&args=a+b%3Dc&rcp=false&cnt=1",
            OctSigner.buildDevStartQuery(
                did = "12345",
                upgrade = false,
                ptype = 91,
                args = "a b=c",
                rcp = false,
                cnt = 1,
            ),
        )
        assertEquals(
            "did=12345&rcp=false",
            OctSigner.buildDevEndQuery(did = "12345", rcp = false),
        )
    }

    @Test
    fun loginSignUsesSortedLoginQueryAndPhoneAsS3KeyToken() {
        val phone = "13800138000"
        val code = "123456"
        val nowMs = 1_700_000_000_000L
        val path = "/api/v1/acc/login"

        val loginQuery = OctSigner.buildLoginQuery(phone, code)
        assertEquals("un=13800138000&authCode=123456", loginQuery)

        val expected = OctSigner.signRaw(
            msg = "authCode=123456&un=13800138000".encodeToByteArray(),
            x = OctSigner.mid8(phone),
            y = OctSigner.alnum8(path),
            z = OctSigner.last8Pad(OctSigner.tslot(nowMs).toString()),
        )
        val actual = OctSigner.sign(
            token = "",
            uid = "",
            path = path,
            query = loginQuery,
            s3 = phone,
            nowMs = nowMs,
        )
        assertEquals(expected, actual)
    }
}
