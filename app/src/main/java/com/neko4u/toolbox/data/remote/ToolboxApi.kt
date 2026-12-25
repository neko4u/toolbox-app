package com.neko4u.toolbox.data.remote

import org.json.JSONArray
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/** 接口错误：httpStatus=0 表示网络层失败；409 时 revision 带云端最新版本号。 */
class ApiException(val httpStatus: Int, val code: Int, message: String, val revision: Int? = null) : Exception(message)

data class LoginResult(val token: String, val uid: Int, val name: String)

/** /api/user_profile/ 返回：uid、name、avatar（相对路径如 /media/avatars/10001.png，或空串）。 */
data class UserProfile(val uid: Int, val name: String, val avatar: String)

data class RemoteState(val revision: Int, val memoCount: Int)

/**
 * 服务端 /api/toolbox/ 与 /token_login/ 的客户端封装（阻塞式，调用方放在 IO 线程）。
 * 接口统一返回 {code, msg, data}，code != 0 视为失败。
 */
object ToolboxApi {
    const val BASE_URL = "https://sorielflow.com"

    private fun request(
        method: String,
        path: String,
        token: String? = null,
        body: JSONObject? = null,
        form: Map<String, String>? = null,
    ): JSONObject {
        val conn = (URL(BASE_URL + path).openConnection() as HttpURLConnection)
        try {
            conn.requestMethod = method
            conn.connectTimeout = 15000
            conn.readTimeout = 20000
            conn.setRequestProperty("Accept", "application/json")
            if (token != null) conn.setRequestProperty("Authorization", "Bearer $token")
            val payload: String? = when {
                body != null -> {
                    conn.setRequestProperty("Content-Type", "application/json")
                    body.toString()
                }
                form != null -> {
                    conn.setRequestProperty("Content-Type", "application/x-www-form-urlencoded")
                    form.entries.joinToString("&") { (k, v) ->
                        URLEncoder.encode(k, "UTF-8") + "=" + URLEncoder.encode(v, "UTF-8")
                    }
                }
                else -> null
            }
            if (payload != null) {
                conn.doOutput = true
                conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            }
            val status = conn.responseCode
            val stream = if (status in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() } ?: ""
            val json = runCatching { JSONObject(text) }.getOrNull()
                ?: throw ApiException(
                    status, -1,
                    if (status in 200..299) "服务器返回了无法解析的数据" else "请求失败（HTTP $status）",
                )
            val code = json.optInt("code", if (status in 200..299) 0 else status)
            if (status !in 200..299 || code != 0) {
                val msg = json.optString("msg").ifBlank { json.optString("message") }
                    .ifBlank { "请求失败（HTTP $status）" }
                val data = json.optJSONObject("data")
                val rev = if (data != null && data.has("revision")) data.optInt("revision") else null
                throw ApiException(status, code, msg, rev)
            }
            return json
        } catch (e: ApiException) {
            throw e
        } catch (e: Exception) {
            throw ApiException(0, -1, "网络错误，请检查网络后重试")
        } finally {
            conn.disconnect()
        }
    }

    fun login(account: String, pwd: String): LoginResult {
        val json = request("POST", "/token_login/", form = mapOf("user" to account, "pwd" to pwd))
        val token = json.optString("token")
        if (token.isBlank()) throw ApiException(0, -1, "登录失败：服务器未返回登录凭证")
        return LoginResult(
            token = token,
            uid = json.optInt("uid", 0),
            name = json.optString("userName").ifBlank { account },
        )
    }

    fun register(account: String, name: String, email: String, phone: String, pwd: String, pwdConfirm: String) {
        val body = JSONObject().apply {
            put("account", account)
            put("name", name)
            put("email", email)
            put("phone", phone)
            put("pwd", pwd)
            put("pwd_confirm", pwdConfirm)
        }
        request("POST", "/api/toolbox/register/", body = body)
    }

    /**
     * 用户资料（复用服务端已有的 /api/user_profile/，与 FrpClient 同一个接口）：
     * Authorization 用同一套 JwtService 签发的 token；返回顶层字段 uid/name/avatar，
     * avatar 是相对路径（形如 /media/avatars/10001.png），空串表示没有头像。
     */
    fun userProfile(token: String): UserProfile {
        val json = request("GET", "/api/user_profile/", token = token)
        return UserProfile(
            uid = json.optInt("uid", 0),
            name = json.optString("name"),
            avatar = json.optString("avatar"),
        )
    }

    /** 把服务端返回的相对路径（/media/...）拼成完整地址；已是 http 开头的原样返回。 */
    fun absoluteUrl(pathOrUrl: String): String {
        val p = pathOrUrl.trim()
        if (p.isEmpty()) return ""
        return if (p.startsWith("http://", true) || p.startsWith("https://", true)) p
        else BASE_URL + "/" + p.trimStart('/')
    }

    fun syncState(token: String): RemoteState {
        val data = request("GET", "/api/toolbox/sync/state/", token = token).optJSONObject("data")
        return RemoteState(
            revision = data?.optInt("revision", 0) ?: 0,
            memoCount = data?.optInt("memo_count", 0) ?: 0,
        )
    }

    fun syncPull(token: String): JSONObject =
        request("GET", "/api/toolbox/sync/pull/", token = token).optJSONObject("data") ?: JSONObject()

    fun syncPush(token: String, baseRevision: Int, categories: JSONArray, memos: JSONArray): Int {
        val body = JSONObject().apply {
            put("base_revision", baseRevision)
            put("categories", categories)
            put("memos", memos)
        }
        val data = request("POST", "/api/toolbox/sync/push/", token = token, body = body).optJSONObject("data")
        return data?.optInt("revision", 0) ?: 0
    }
}
