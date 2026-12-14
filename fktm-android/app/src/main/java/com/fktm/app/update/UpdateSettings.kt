package com.fktm.app.update

import android.content.Context

/**
 * 更新相关的偏好设置。
 *
 * 与 [com.fktm.app.credential.CredentialStore] 一样落在 SharedPreferences，
 * 但这里存的都是**非敏感**状态（镜像索引、下载方式），不需要 Keystore 加密。
 */
class UpdateSettings(context: Context) {

    private val prefs =
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /**
     * 上次成功拿到清单的源下标。
     * 下次检查从这个源开始（轮转到队首），避免每次都从已经挂掉的镜像开始试。
     */
    var preferredSourceIndex: Int
        get() = prefs.getInt(KEY_PREFERRED_SOURCE_INDEX, 0)
        set(value) = prefs.edit().putInt(KEY_PREFERRED_SOURCE_INDEX, value).apply()

    var downloadMode: DownloadMode
        get() = enumOrDefault(prefs.getString(KEY_DOWNLOAD_MODE, null), DownloadMode.PROXY)
        set(value) = prefs.edit().putString(KEY_DOWNLOAD_MODE, value.name).apply()

    private inline fun <reified T : Enum<T>> enumOrDefault(raw: String?, fallback: T): T =
        if (raw.isNullOrEmpty()) fallback
        else runCatching { enumValueOf<T>(raw) }.getOrDefault(fallback)

    companion object {
        private const val PREFS = "fktm_update"
        private const val KEY_PREFERRED_SOURCE_INDEX = "preferred_source_index"
        private const val KEY_DOWNLOAD_MODE = "download_mode"
    }
}
