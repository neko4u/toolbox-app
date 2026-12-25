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

/**
 * 账号头像：优先显示服务端 /api/user_profile/ 返回的头像地址（相对路径自动拼域名），
 * 加载中/失败/未设置时回退到内置头像 R.drawable.ic_avatar。内存 + 磁盘缓存（cacheDir/avatars）。
 */
@Composable
fun UserAvatar(
    avatar: String,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
) {
    val context = LocalContext.current
    val url = remember(avatar) { ToolboxApi.absoluteUrl(avatar) }
    var bitmap by remember(url) { mutableStateOf(AvatarCache.memory[url]) }

    LaunchedEffect(url) {
        if (url.isEmpty()) {
            bitmap = null
            return@LaunchedEffect
        }
        AvatarCache.memory[url]?.let {
            bitmap = it
            return@LaunchedEffect
        }
        val loaded = withContext(Dispatchers.IO) { loadAvatarBitmap(context.applicationContext, url) }
        if (loaded != null) {
            AvatarCache.memory[url] = loaded
            bitmap = loaded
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

private object AvatarCache {
    val memory = HashMap<String, ImageBitmap>()
}

private const val AVATAR_MAX_SIDE = 512

private fun loadAvatarBitmap(context: Context, url: String): ImageBitmap? {
    val dir = File(context.cacheDir, "avatars").apply { mkdirs() }
    val file = File(dir, md5(url))
    val bytes: ByteArray = if (file.exists() && file.length() > 0) {
        file.readBytes()
    } else {
        val downloaded = runCatching { download(url) }.getOrNull() ?: return null
        if (downloaded.isEmpty()) return null
        runCatching { file.writeBytes(downloaded) }
        downloaded
    }
    return decodeDownsampled(bytes)
}

private fun download(url: String): ByteArray {
    val conn = (URL(url).openConnection() as HttpURLConnection)
    try {
        conn.connectTimeout = 8000
        conn.readTimeout = 10000
        conn.instanceFollowRedirects = true
        conn.setRequestProperty("Accept", "image/*")
        conn.setRequestProperty("User-Agent", "ToolboxApp/Android")
        if (conn.responseCode !in 200..299) return ByteArray(0)
        return conn.inputStream.use { it.readBytes() }
    } finally {
        conn.disconnect()
    }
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
