package com.cloudora.app.data

import android.content.Context
import android.content.SharedPreferences
import com.cloudora.app.ui.theme.CloudoraThemeConfig
import com.cloudora.app.ui.theme.ExpressiveShapeStyle
import com.cloudora.app.ui.theme.ThemeDarkMode
import com.cloudora.app.ui.theme.ThemePalette
import com.cloudora.kmp.network.CloudoraConfig
import com.cloudora.kmp.network.SessionStore

class AndroidSessionStore(context: Context) : SessionStore {

    private val prefs: SharedPreferences = context.applicationContext.getSharedPreferences(
        PREFS_NAME,
        Context.MODE_PRIVATE,
    )

    override var disclaimerAccepted: Boolean
        get() = prefs.getBoolean(KEY_DISCLAIMER_ACCEPTED, false)
        set(value) {
            prefs.edit().putBoolean(KEY_DISCLAIMER_ACCEPTED, value).apply()
        }

    override var token: String
        get() = prefs.getString(KEY_TOKEN, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_TOKEN, value.trim()).apply()
        }

    override var uid: String
        get() = prefs.getString(KEY_UID, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_UID, value.trim()).apply()
        }

    override var eid: String
        get() = prefs.getString(KEY_EID, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_EID, value.trim()).apply()
        }

    override var phone: String
        get() = prefs.getString(KEY_PHONE, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_PHONE, value.trim()).apply()
        }

    override var baseUrl: String
        get() = prefs.getString(KEY_BASE_URL, null)
            ?.takeIf { it.isNotBlank() }
            ?: CloudoraConfig.DEFAULT_BASE_URL
        set(value) {
            val normalized = value.trim().trimEnd('/').ifBlank { CloudoraConfig.DEFAULT_BASE_URL }
            prefs.edit().putString(KEY_BASE_URL, normalized).apply()
        }

    override var serveTime: Long
        get() = prefs.getLong(KEY_SERVE_TIME, 0L)
        set(value) {
            prefs.edit().putLong(KEY_SERVE_TIME, value).apply()
        }

    override var localTime: Long
        get() = prefs.getLong(KEY_LOCAL_TIME, 0L)
        set(value) {
            prefs.edit().putLong(KEY_LOCAL_TIME, value).apply()
        }

    var themeConfig: CloudoraThemeConfig
        get() = CloudoraThemeConfig(
            palette = ThemePalette.fromKey(prefs.getString(KEY_THEME_PALETTE, null)),
            darkMode = ThemeDarkMode.fromKey(prefs.getString(KEY_THEME_DARK_MODE, null)),
            dynamicColor = prefs.getBoolean(KEY_THEME_DYNAMIC, false),
            shapeStyle = ExpressiveShapeStyle.fromKey(prefs.getString(KEY_THEME_SHAPE, null)),
        )
        set(value) {
            prefs.edit()
                .putString(KEY_THEME_PALETTE, value.palette.key)
                .putString(KEY_THEME_DARK_MODE, value.darkMode.key)
                .putBoolean(KEY_THEME_DYNAMIC, value.dynamicColor)
                .putString(KEY_THEME_SHAPE, value.shapeStyle.key)
                .apply()
        }

    var localAvatarPath: String
        get() = prefs.getString(KEY_LOCAL_AVATAR_PATH, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_LOCAL_AVATAR_PATH, value.trim()).apply()
        }

    var cachedRemoteConfigJson: String
        get() = prefs.getString(KEY_REMOTE_CONFIG_JSON, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_REMOTE_CONFIG_JSON, value).apply()
        }

    var dismissedAnnouncementId: String
        get() = prefs.getString(KEY_DISMISSED_ANNOUNCEMENT_ID, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_DISMISSED_ANNOUNCEMENT_ID, value.trim()).apply()
        }

    override fun clearAuth() {
        prefs.edit()
            .remove(KEY_TOKEN)
            .remove(KEY_UID)
            .remove(KEY_EID)
            .remove(KEY_PHONE)
            .remove(KEY_SERVE_TIME)
            .remove(KEY_LOCAL_TIME)
            .apply()
    }

    private companion object {
        const val PREFS_NAME = "cloudora_kmp_prefs"
        const val KEY_DISCLAIMER_ACCEPTED = "disclaimer_accepted"
        const val KEY_TOKEN = "auth_token"
        const val KEY_UID = "auth_uid"
        const val KEY_EID = "auth_eid"
        const val KEY_PHONE = "auth_phone"
        const val KEY_BASE_URL = "server_base_url"
        const val KEY_SERVE_TIME = "clock_serve_time"
        const val KEY_LOCAL_TIME = "clock_local_time"
        const val KEY_THEME_PALETTE = "theme_palette"
        const val KEY_THEME_DARK_MODE = "theme_dark_mode"
        const val KEY_THEME_DYNAMIC = "theme_dynamic"
        const val KEY_THEME_SHAPE = "theme_shape"
        const val KEY_LOCAL_AVATAR_PATH = "local_avatar_path"
        const val KEY_REMOTE_CONFIG_JSON = "remote_config_json"
        const val KEY_DISMISSED_ANNOUNCEMENT_ID = "dismissed_announcement_id"
    }
}
