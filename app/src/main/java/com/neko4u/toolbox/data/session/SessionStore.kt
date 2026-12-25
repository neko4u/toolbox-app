package com.neko4u.toolbox.data.session

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

data class SessionInfo(
    val loggedIn: Boolean = false,
    val account: String = "",
    val name: String = "",
    val uid: Int = 0,
    val lastRevision: Int = 0,
    val lastSyncAt: Long = 0L,
    /** 头像相对路径（/media/avatars/xxx.png），来自 /api/user_profile/；空串=用内置默认头像。 */
    val avatar: String = "",
)

/** 登录态与同步进度（SharedPreferences 持久化，StateFlow 供界面观察）。 */
class SessionStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("toolbox_session", Context.MODE_PRIVATE)

    private val _info = MutableStateFlow(load())
    val info: StateFlow<SessionInfo> = _info

    val token: String
        get() = prefs.getString("token", "") ?: ""

    private fun load(): SessionInfo = SessionInfo(
        loggedIn = token.isNotBlank(),
        account = prefs.getString("account", "") ?: "",
        name = prefs.getString("name", "") ?: "",
        uid = prefs.getInt("uid", 0),
        lastRevision = prefs.getInt("lastRevision", 0),
        lastSyncAt = prefs.getLong("lastSyncAt", 0L),
        avatar = prefs.getString("avatar", "") ?: "",
    )

    fun saveLogin(token: String, uid: Int, account: String, name: String) {
        prefs.edit()
            .putString("token", token)
            .putInt("uid", uid)
            .putString("account", account)
            .putString("name", name)
            .putInt("lastRevision", 0)
            .putLong("lastSyncAt", 0L)
            .remove("avatar")
            .apply()
        _info.value = load()
    }

    /** 资料刷新（/api/user_profile/）：只更新 uid/name/avatar，不动 token 与同步进度。 */
    fun saveProfile(uid: Int, name: String, avatar: String) {
        val cur = _info.value
        if ((uid <= 0 || uid == cur.uid) && (name.isBlank() || name == cur.name) && avatar == cur.avatar) return
        prefs.edit().apply {
            if (uid > 0) putInt("uid", uid)
            if (name.isNotBlank()) putString("name", name)
            putString("avatar", avatar)
        }.apply()
        _info.value = load()
    }

    fun setRevision(revision: Int, syncedAt: Long = System.currentTimeMillis()) {
        prefs.edit()
            .putInt("lastRevision", revision)
            .putLong("lastSyncAt", syncedAt)
            .apply()
        _info.value = load()
    }

    fun logout() {
        prefs.edit().clear().apply()
        _info.value = load()
    }
}
