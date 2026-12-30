package com.neko4u.toolbox.data.sync

import android.content.Context
import com.neko4u.toolbox.data.CloudMemo
import com.neko4u.toolbox.data.ToolboxRepository
import com.neko4u.toolbox.data.db.CategoryEntity
import com.neko4u.toolbox.data.db.MemoEntity
import com.neko4u.toolbox.data.remote.ApiException
import com.neko4u.toolbox.data.remote.ToolboxApi
import com.neko4u.toolbox.data.session.SessionStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/**
 * 云同步：登录态 + 同步决策。
 * 云端 revision 每次写入 +1；本地记住上次同步成功的 revision（lastRevision）。
 *  - 云端 revision == 0：云端为空，把本地推上去；
 *  - 云端 revision == lastRevision：无变化；
 *  - 本地无数据、lastRevision == 0：首次接管，直接拉取；
 *  - 其余情况（两端都有数据且都对不上）：置 conflict，由用户在「我的」页三选一。
 */
class SyncManager(context: Context, private val repository: ToolboxRepository) {
    val session = SessionStore(context)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    data class Conflict(val cloudRevision: Int, val localCount: Int, val cloudCount: Int)
    data class SyncMessage(val text: String, val isError: Boolean = false)

    private val _conflict = MutableStateFlow<Conflict?>(null)
    val conflict: StateFlow<Conflict?> = _conflict

    private val _messages = MutableSharedFlow<SyncMessage>(extraBufferCapacity = 8)
    val messages: SharedFlow<SyncMessage> = _messages

    private val remindFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")

    fun dismissConflict() {
        _conflict.value = null
    }

    private fun message(text: String, isError: Boolean = false) {
        _messages.tryEmit(SyncMessage(text, isError))
    }

    suspend fun register(account: String, name: String, email: String, phone: String, pwd: String, pwdConfirm: String) =
        withContext(Dispatchers.IO) { ToolboxApi.register(account, name, email, phone, pwd, pwdConfirm) }

    suspend fun login(account: String, pwd: String) = withContext(Dispatchers.IO) {
        val result = ToolboxApi.login(account, pwd)
        session.saveLogin(result.token, result.uid, account, result.name.ifBlank { account })
        refreshProfile()
    }

    /** 刷新用户资料（头像/昵称/uid），复用服务端 /api/user_profile/；失败静默，不影响使用。
     *  forceAvatar=true（进入「我的」时）会推进 avatarStamp，让头像重新校验/下载。 */
    suspend fun refreshProfile(forceAvatar: Boolean = false): Unit = withContext(Dispatchers.IO) {
        val token = session.token
        if (token.isEmpty()) return@withContext
        try {
            val p = ToolboxApi.userProfile(token)
            session.saveProfile(p.uid, p.name, p.avatar, forceAvatar)
        } catch (_: Exception) {
            // 网络失败或 token 失效：沿用上一次的资料/默认头像；401 会由 syncNow 统一处理登出
        }
    }

    fun logout() {
        session.logout()
        _conflict.value = null
    }

    /** 手动/进入「我的」时的同步：返回给用户看的一句话；需要用户决策时置 conflict。 */
    suspend fun syncNow(): String = withContext(Dispatchers.IO) {
        val token = session.token
        if (token.isEmpty()) return@withContext "请先登录"
        refreshProfile()
        try {
            val remote = ToolboxApi.syncState(token)
            val local = session.info.value
            val localCount = repository.countActiveMemos()
            val result = when {
                remote.revision == 0 ->
                    if (localCount == 0) {
                        session.setRevision(0)
                        "已与云端同步"
                    } else {
                        pushSnapshot(token, 0)
                        "已把本地 $localCount 条备忘同步到云端"
                    }

                local.lastRevision != 0 && remote.revision == local.lastRevision ->
                    "已与云端同步"

                local.lastRevision == 0 && localCount == 0 -> {
                    val n = pullSnapshot(token)
                    "已把云端的 $n 条备忘同步到本机"
                }

                else -> {
                    _conflict.value = Conflict(remote.revision, localCount, remote.memoCount)
                    "本地与云端不一致，请选择同步方向"
                }
            }
            if (result != "本地与云端不一致，请选择同步方向") session.clearPendingPush()
            result
        } catch (e: ApiException) {
            if (e.httpStatus == 409) {
                _conflict.value = Conflict(
                    e.revision ?: session.info.value.lastRevision,
                    repository.countActiveMemos(),
                    -1,
                )
                "本地与云端不一致，请选择同步方向"
            } else {
                handleError(e)
                e.message ?: "同步失败"
            }
        }
    }

    /**
     * 本地保存/删除之后的静默上传，带失败冗余：
     *  - 开始时置「待上传」标记（持久化），成功即清除；
     *  - 409 → 冲突弹窗 + 标记失败原因；401 → 退出登录；
     *  - 网络/服务器错误 → 保留待上传标记与失败原因，备忘列表顶部会显示「未同步」提示条，点一下重试。
     */
    fun pushQuietly() {
        if (session.token.isEmpty()) return
        session.setPendingPush("")
        scope.launch {
            try {
                pushSnapshot(session.token, session.info.value.lastRevision)
                session.clearPendingPush()
            } catch (e: ApiException) {
                when (e.httpStatus) {
                    409 -> {
                        _conflict.value = Conflict(
                            e.revision ?: session.info.value.lastRevision,
                            repository.countActiveMemos(),
                            -1,
                        )
                        session.setPendingPush("云端数据有变化，请到「我的」选择同步方向")
                        message("云端数据有变化，请到「我的」里选择同步方向")
                    }
                    401 -> {
                        session.logout()
                        message("登录已过期，请重新登录", true)
                    }
                    else -> session.setPendingPush(e.message?.ifBlank { "同步失败" } ?: "同步失败")
                }
            } catch (e: Exception) {
                session.setPendingPush(e.message?.ifBlank { "同步失败" } ?: "同步失败")
            }
        }
    }

    /** 重试上传尚未同步的本地改动（备忘列表顶部提示条点击时调用）。 */
    fun retryPendingPush() = pushQuietly()

    /** 冲突三选一：本地覆盖云端（以云端最新 revision 为基线上传本地全量快照）。 */
    suspend fun localWins(): String = withContext(Dispatchers.IO) {
        if (session.token.isEmpty()) return@withContext "请先登录"
        try {
            val remote = ToolboxApi.syncState(session.token)
            pushSnapshot(session.token, remote.revision)
            _conflict.value = null
            session.clearPendingPush()
            "已把本地数据同步到云端"
        } catch (e: ApiException) {
            handleError(e)
            "同步失败：${e.message}"
        }
    }

    /** 冲突三选一：云端覆盖本地（清空并重建本地）。 */
    suspend fun cloudWins(): String = withContext(Dispatchers.IO) {
        if (session.token.isEmpty()) return@withContext "请先登录"
        try {
            val n = pullSnapshot(session.token)
            _conflict.value = null
            session.clearPendingPush()
            "已把云端数据同步到本机（$n 条备忘）"
        } catch (e: ApiException) {
            handleError(e)
            "同步失败：${e.message}"
        }
    }

    // -----------------------------------------------------------------------
    // 内部实现
    // -----------------------------------------------------------------------

    private suspend fun pushSnapshot(token: String, baseRevision: Int): Int {
        val cats = repository.allCategoriesIncludingDeleted()
        val memos = repository.allMemosIncludingDeleted()
        val catUuidById = cats.associate { it.id to it.clientUuid }

        val catArray = JSONArray()
        cats.forEach { c ->
            catArray.put(JSONObject().apply {
                put("client_uuid", c.clientUuid)
                put("name", c.name)
                put("color_hex", c.colorHex)
                put("sort_order", c.sortOrder)
                put("is_deleted", c.isDeleted)
            })
        }
        val memoArray = JSONArray()
        memos.forEach { m ->
            val tags = repository.tagNamesForMemo(m.id)
            memoArray.put(JSONObject().apply {
                put("client_uuid", m.clientUuid)
                put("title", m.title)
                put("content", m.content)
                put("remind_at", m.remindAt?.let { formatRemind(it) } ?: JSONObject.NULL)
                put("all_day", m.allDay)
                put("is_done", m.isDone)
                put("category_uuid", m.categoryId?.let { catUuidById[it] } ?: JSONObject.NULL)
                put("tags", JSONArray(tags))
                put("is_deleted", m.isDeleted)
            })
        }
        val newRev = ToolboxApi.syncPush(token, baseRevision, catArray, memoArray)
        session.setRevision(newRev)
        return newRev
    }

    private suspend fun pullSnapshot(token: String): Int {
        val data = ToolboxApi.syncPull(token)

        val cats = mutableListOf<CategoryEntity>()
        val catsJson = data.optJSONArray("categories") ?: JSONArray()
        for (i in 0 until catsJson.length()) {
            val o = catsJson.optJSONObject(i) ?: continue
            cats.add(
                CategoryEntity(
                    clientUuid = o.optString("client_uuid"),
                    name = o.optString("name"),
                    colorHex = o.optString("color_hex", "#2b7de9"),
                    sortOrder = o.optInt("sort_order", 0),
                    isDeleted = o.optBoolean("is_deleted", false),
                )
            )
        }

        val memos = mutableListOf<CloudMemo>()
        val memosJson = data.optJSONArray("memos") ?: JSONArray()
        for (i in 0 until memosJson.length()) {
            val o = memosJson.optJSONObject(i) ?: continue
            val tags = mutableListOf<String>()
            o.optJSONArray("tags")?.let { arr ->
                for (j in 0 until arr.length()) tags.add(arr.optString(j))
            }
            val remindAt = if (o.isNull("remind_at")) null else parseRemind(o.optString("remind_at"))
            val catUuid = if (o.isNull("category_uuid")) null else o.optString("category_uuid").ifBlank { null }
            val now = System.currentTimeMillis()
            memos.add(
                CloudMemo(
                    memo = MemoEntity(
                        clientUuid = o.optString("client_uuid"),
                        title = o.optString("title"),
                        content = o.optString("content"),
                        remindAt = remindAt,
                        allDay = o.optBoolean("all_day", false),
                        isDone = o.optBoolean("is_done", false),
                        isDeleted = o.optBoolean("is_deleted", false),
                        createdAt = o.optLong("created_at_ms", now),
                        updatedAt = o.optLong("updated_at_ms", now),
                    ),
                    categoryUuid = catUuid,
                    tags = tags,
                )
            )
        }

        repository.replaceAllFromCloud(cats, memos)
        session.setRevision(data.optInt("revision", session.info.value.lastRevision))
        return memos.count { !it.memo.isDeleted }
    }

    private fun formatRemind(ms: Long): String =
        Instant.ofEpochMilli(ms).atZone(ZoneId.systemDefault()).toLocalDateTime().format(remindFmt)

    private fun parseRemind(text: String): Long? {
        if (text.isBlank()) return null
        return runCatching {
            LocalDateTime.parse(text.trim(), remindFmt)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrNull()
    }

    private fun handleError(e: ApiException) {
        if (e.httpStatus == 401) {
            session.logout()
            message("登录已过期，请重新登录", true)
        }
    }
}
