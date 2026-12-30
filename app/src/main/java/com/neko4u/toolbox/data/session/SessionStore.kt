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
    /** 头像刷新时间戳：每次强制刷新资料（如进入「我的」）都会更新，值变化时头像会重新校验/下载。 */
    val avatarStamp: Long = 0L,
    /** 是否有尚未成功上传到云端的本地改动（失败时持久化，供备忘列表顶部提示 + 重试）。 */
    val pendingPush: Boolean = false,
    /** 最近一次上传失败的原因；空串表示没有失败（或仍在同步中）。 */
    val pendingError: String = "",
)

/**
 * 登录态与同步进度（SharedPreferences 持久化，StateFlow 供界面观察）。
 *
 * 两个文件：
 *  - toolbox_session：当前登录态 + 同步进度（退出登录时整体清除）；
 *  - toolbox_sync_rev：按账号记住上次同步成功的 revision 与时间（退出登录不清除），
 *    同一账号重新登录后若云端没变就直接判定为已同步，不再误弹「本地与云端不一致」。
 */
class SessionStore(context: Context) {
    private val app = context.applicationContext
    private val prefs = app.getSharedPreferences("toolbox_session", Context.MODE_PRIVATE)
    private val revPrefs = app.getSharedPreferences("toolbox_sync_rev", Context.MODE_PRIVATE)

    private val _info = MutableStateFlow(load())
    val info: StateFlow<SessionInfo> = _info

    val token: String
        get() = prefs.getString("token", "") ?: ""

    private fun revKey(account: String) = "rev:$account"
    private fun syncKey(account: String) = "syncAt:$account"

    private fun load(): SessionInfo {
        val account = prefs.getString("account", "") ?: ""
        return SessionInfo(
            loggedIn = token.isNotBlank(),
            account = account,
            name = prefs.getString("name", "") ?: "",
            uid = prefs.getInt("uid", 0),
            lastRevision = prefs.getInt("lastRevision", 0),
            lastSyncAt = prefs.getLong("lastSyncAt", 0L),
            avatar = prefs.getString("avatar", "") ?: "",
            avatarStamp = prefs.getLong("avatarStamp", 0L),
            pendingPush = prefs.getBoolean("pendingPush", false),
            pendingError = prefs.getString("pendingError", "") ?: "",
        )
    }

    fun saveLogin(token: String, uid: Int, account: String, name: String) {
        // 同一账号上次同步成功过的 revision / 时间从 toolbox_sync_rev 恢复
        val rememberedRev = revPrefs.getInt(revKey(account), 0)
        val rememberedSync = revPrefs.getLong(syncKey(account), 0L)
        prefs.edit()
            .putString("token", token)
            .putInt("uid", uid)
            .putString("account", account)
            .putString("name", name)
            .putInt("lastRevision", rememberedRev)
            .putLong("lastSyncAt", rememberedSync)
            .putLong("avatarStamp", 0L)
            .putBoolean("pendingPush", false)
            .putString("pendingError", "")
            .remove("avatar")
            .apply()
        _info.value = load()
    }

    /**
     * 资料刷新（/api/user_profile/）：只更新 uid/name/avatar，不动 token 与同步进度。
     * forceAvatar=true（进入「我的」时）会让 avatarStamp 前进，触发头像重新校验。
     */
    fun saveProfile(uid: Int, name: String, avatar: String, forceAvatar: Boolean = false) {
        val cur = _info.value
        val avatarChanged = avatar != cur.avatar
        if (uid > 0 && uid != cur.uid || name.isNotBlank() && name != cur.name || avatarChanged || forceAvatar) {
            prefs.edit().apply {
                if (uid > 0) putInt("uid", uid)
                if (name.isNotBlank()) putString("name", name)
                putString("avatar", avatar)
                if (forceAvatar || avatarChanged) putLong("avatarStamp", System.currentTimeMillis())
            }.apply()
            _info.value = load()
        }
    }

    fun setRevision(revision: Int, syncedAt: Long = System.currentTimeMillis()) {
        val account = _info.value.account
        prefs.edit()
            .putInt("lastRevision", revision)
            .putLong("lastSyncAt", syncedAt)
            .apply()
        if (account.isNotEmpty()) {
            revPrefs.edit()
                .putInt(revKey(account), revision)
                .putLong(syncKey(account), syncedAt)
                .apply()
        }
        _info.value = load()
    }

    /** 标记「有改动待上传」；error 为空表示正在上传，非空表示上次上传失败及原因。 */
    fun setPendingPush(error: String = "") {
        prefs.edit()
            .putBoolean("pendingPush", true)
            .putString("pendingError", error)
            .apply()
        _info.value = load()
    }

    fun clearPendingPush() {
        val cur = _info.value
        if (!cur.pendingPush && cur.pendingError.isEmpty()) return
        prefs.edit()
            .putBoolean("pendingPush", false)
            .putString("pendingError", "")
            .apply()
        _info.value = load()
    }

    fun logout() {
        prefs.edit().clear().apply()
        _info.value = load()
    }
}
