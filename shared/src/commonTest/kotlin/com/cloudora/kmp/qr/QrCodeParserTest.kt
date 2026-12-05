package com.cloudora.kmp.qr

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class QrCodeParserTest {

    @Test
    fun parsesHnkzyUrlWithHashFragment() {
        val url = "https://cloud.hnkzy.com/h5/?atype=1&id=860000000000001#/pages/app/index"
        val candidates = QrCodeParser.extractQrCandidates(url)
        assertEquals("860000000000001", candidates.firstOrNull())
        assertEquals("860000000000001", QrCodeParser.extractDirectDeviceId(url))
    }

    @Test
    fun parsesQueryInsideHashFragmentEvenWhenMainQueryExists() {
        val url = "https://cloud.hnkzy.com/h5/?from=qr#/pages/app/index?atype=1&id=860000000000001"
        val candidates = QrCodeParser.extractQrCandidates(url)
        assertEquals("860000000000001", candidates.firstOrNull())
        assertEquals("860000000000001", QrCodeParser.extractDirectDeviceId(url))
    }

    @Test
    fun parsesNestedEncodedUrl() {
        val url = "https://example.com/jump?url=https%3A%2F%2Fcloud.hnkzy.com%2Fh5%2F%3Fatype%3D1%26id%3D860000000000001"
        val candidates = QrCodeParser.extractQrCandidates(url)
        assertTrue(candidates.contains("860000000000001"))
        assertEquals("860000000000001", QrCodeParser.extractDirectDeviceId(url))
    }

    @Test
    fun parsesPathBasedQrUrl() {
        val url = "https://i.ilife798.com/q/860000000000001"
        val candidates = QrCodeParser.extractQrCandidates(url)
        assertEquals("860000000000001", candidates.firstOrNull())
        assertEquals("860000000000001", QrCodeParser.extractDirectDeviceId(url))
    }

    @Test
    fun sanitizesBomAndNewlines() {
        val raw = "\uFEFF  https://cloud.hnkzy.com/h5/?atype=1&id=860000000000001#/pages/app/index \r\n"
        assertEquals("860000000000001", QrCodeParser.extractQrCandidates(raw).firstOrNull())
    }
}
