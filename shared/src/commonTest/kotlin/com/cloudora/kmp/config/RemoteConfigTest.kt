package com.cloudora.kmp.config

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class RemoteConfigTest {

    @Test
    fun parsesFullRemoteConfigJson() {
        val raw = """
            {
              "schemaVersion": 1,
              "minSupportedVersionCode": 10002,
              "latestVersionCode": 10003,
              "latestVersionName": "1.0.3",
              "forceUpdate": true,
              "downloadUrl": "https://github.com/KazemiyaMione/cloudora-kmp/releases/latest",
              "changelog": "test changelog",
              "announcement": {
                "id": "n-1",
                "enabled": true,
                "title": "公告",
                "message": "测试公告内容",
                "linkUrl": "https://github.com/KazemiyaMione/cloudora-kmp"
              },
              "server": {
                "defaultBaseUrl": "https://i.ilife798.com",
                "backupBaseUrls": ["https://i.ilife798.com", "https://i.hnkzy.com"]
              },
              "killSwitch": {
                "enabled": true,
                "title": "已停服",
                "message": "停止服务测试",
                "linkUrl": "https://github.com/KazemiyaMione/cloudora-kmp"
              }
            }
        """.trimIndent()

        val cfg = RemoteConfig.parseOrNull(raw)
        assertNotNull(cfg)
        assertEquals(10003, cfg.latestVersionCode)
        assertEquals("1.0.3", cfg.latestVersionName)
        assertTrue(cfg.forceUpdate)
        assertTrue(cfg.hasUpdate(10002))
        assertFalse(cfg.hasUpdate(10003))
        assertTrue(cfg.isBelowMinVersion(10001))
        assertFalse(cfg.isBelowMinVersion(10002))
        assertTrue(cfg.isBlocked(10003))
        assertTrue(cfg.announcement.enabled)
        assertEquals("n-1", cfg.announcement.id)
        assertEquals(2, cfg.server.backupBaseUrls.size)
    }

    @Test
    fun claimConfigDefaultsToHiddenWhenMissing() {
        val cfg = RemoteConfig.parseOrNull("{\"schemaVersion\":1}")
        assertNotNull(cfg)
        // 缺省 fail-closed：没配置 claim 时不开放领取
        assertTrue(cfg.claim.isHidden)
        assertFalse(cfg.claim.isEnabled)
        assertTrue(cfg.claim.oneTapEnabled)
        assertEquals(300, cfg.claim.safeCooldownSeconds)
    }

    @Test
    fun claimConfigParsesThreeButtonModes() {
        fun parse(mode: String): RemoteClaimConfig {
            val cfg = RemoteConfig.parseOrNull(
                "{\"claim\":{\"buttonMode\":\"$mode\",\"oneTapEnabled\":false," +
                    "\"cooldownSeconds\":120,\"notice\":\"维护中\"}}",
            )
            assertNotNull(cfg)
            return cfg.claim
        }

        parse("enabled").let {
            assertTrue(it.isEnabled)
            assertFalse(it.isHidden)
            assertFalse(it.isDisabled)
            assertEquals(120, it.safeCooldownSeconds)
            assertEquals("维护中", it.notice)
            assertFalse(it.oneTapEnabled)
        }
        parse("disabled").let {
            assertTrue(it.isDisabled)
            assertFalse(it.isEnabled)
        }
        parse("hidden").let {
            assertTrue(it.isHidden)
            assertFalse(it.isEnabled)
        }
        // 大小写/空格容错
        parse(" ENABLED ").let { assertTrue(it.isEnabled) }
    }

    @Test
    fun claimCooldownIsClampedToSafeRange() {
        val tooSmall = RemoteConfig.parseOrNull("{\"claim\":{\"cooldownSeconds\":0}}")!!.claim
        assertEquals(30, tooSmall.safeCooldownSeconds)
        val tooBig = RemoteConfig.parseOrNull("{\"claim\":{\"cooldownSeconds\":999999}}")!!.claim
        assertEquals(7200, tooBig.safeCooldownSeconds)
    }
}
