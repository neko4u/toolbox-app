package com.neko4u.toolbox.ui.components

import android.content.Context
import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import com.neko4u.toolbox.R
import com.neko4u.toolbox.data.remote.ToolboxApi
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/**
 * 账号头像：优先显示服务端 /api/user_profile/ 返回的头像地址（相对路径自动拼域名），
 * 加载中/失败/未设置时回退到内置头像 R.drawable.ic_avatar。内存 + 磁盘缓存（cacheDir/avatars）。
 *
 * stamp（SessionInfo.avatarStamp）变化时会向服务端做条件请求（If-Modified-Since）：
 * 头像没变 → 304 不重新下载；头像换了 → 200 覆盖本地缓存。这样进入「我的」时能拿到最新头像又不浪费流量。
 */
@Composable
fun UserAvatar(
    avatar: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    stamp: Long = 0L,
) {
    val context = LocalContext.current
    val url = remember(avatar) { ToolboxApi.absoluteUrl(avatar) }
    var bitmap by remember(url) { mutableStateOf(AvatarCache.memory[url]?.bitmap) }

    LaunchedEffect(url, stamp) {
        if (url.isEmpty()) {
            bitmap = null
            return@LaunchedEffect
        }
        val cached = AvatarCache.memory[url]
        if (cached != null && cached.stamp == stamp) {
            bitmap = cached.bitmap
            return@LaunchedEffect
        }
        // 已加载过（内存命中）或带刷新标记时，向服务端做一次条件校验
        val revalidate = cached != null || stamp != 0L
        val loaded = withContext(Dispatchers.IO) {
            loadAvatarBitmap(context.applicationContext, url, revalidate)
        }
        if (loaded != null) {
            AvatarCache.memory[url] = AvatarEntry(loaded, stamp)
            bitmap = loaded
        } else if (cached != null) {
            bitmap = cached.bitmap
        }
    }

    val bmp = bitmap
    val shape = CircleShape
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    } else {
        Image(
            painter = painterResource(R.drawable.ic_avatar),
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            modifier = modifier.clip(shape),
        )
    }
}

private class AvatarEntry(val bitmap: ImageBitmap, val stamp: Long)

private object AvatarCache {
    val memory = HashMap<String, AvatarEntry>()
}

private const val AVATAR_MAX_SIDE = 512

private class DownloadResult(val bytes: ByteArray, val notModified: Boolean, val lastModifiedMs: Long)

private fun loadAvatarBitmap(context: Context, url: String, revalidate: Boolean): ImageBitmap? {
    val dir = File(context.cacheDir, "avatars").apply { mkdirs() }
    val file = File(dir, md5(url))
    val hasCache = file.exists() && file.length() > 0
    var bytes: ByteArray? = if (hasCache && !revalidate) file.readBytes() else null
    if (bytes == null) {
        val res = runCatching { download(url, if (hasCache) file.lastModified() else 0L) }.getOrNull()
        when {
            res == null -> bytes = if (hasCache) file.readBytes() else null
            res.notModified -> bytes = if (hasCache) file.readBytes() else null
            res.bytes.isNotEmpty() -> {
                runCatching {
                    file.writeBytes(res.bytes)
                    if (res.lastModifiedMs > 0) file.setLastModified(res.lastModifiedMs)
                }
                bytes = res.bytes
            }
            else -> bytes = if (hasCache) file.readBytes() else null
        }
    }
    return bytes?.let { decodeDownsampled(it) }
}

private fun download(url: String, ifModifiedSinceMs: Long): DownloadResult {
    val conn = (URL(url).openConnection() as HttpURLConnection)
    try {
        conn.connectTimeout = 8000
        conn.readTimeout = 10000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "image/*")
        conn.setRequestProperty("User-Agent", "ToolboxApp/Android")
        if (ifModifiedSinceMs > 0) conn.setRequestProperty("If-Modified-Since", httpDate(ifModifiedSinceMs))
        val code = conn.responseCode
        if (code == HttpURLConnection.HTTP_NOT_MODIFIED) {
            return DownloadResult(ByteArray(0), notModified = true, lastModifiedMs = 0L)
        }
        if (code !in 200..299) return DownloadResult(ByteArray(0), notModified = false, lastModifiedMs = 0L)
        val body = conn.inputStream.use { it.readBytes() }
        val lm = runCatching { conn.getHeaderField("Last-Modified")?.let { parseHttpDate(it) } }.getOrNull() ?: 0L
        return DownloadResult(body, notModified = false, lastModifiedMs = lm)
    } finally {
        conn.disconnect()
    }
}

private fun httpDate(ms: Long): String {
    val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss 'GMT'", Locale.US)
    fmt.timeZone = TimeZone.getTimeZone("GMT")
    return fmt.format(Date(ms))
}

private fun parseHttpDate(text: String): Long {
    val fmt = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US)
    return fmt.parse(text.trim())?.time ?: 0L
}

private fun decodeDownsampled(bytes: ByteArray): ImageBitmap? {
    if (bytes.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > AVATAR_MAX_SIDE) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, opts)?.asImageBitmap()
}

private fun md5(s: String): String {
    val d = MessageDigest.getInstance("MD5").digest(s.toByteArray())
    return d.joinToString("") { "%02x".format(it) }
}
