package com.neko4u.toolbox.ui.memo

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import com.neko4u.toolbox.ocr.OcrEngine
import com.neko4u.toolbox.ui.components.LocalToast
import com.neko4u.toolbox.ui.components.ToastType
import com.neko4u.toolbox.ui.theme.ToolboxColors
import com.neko4u.toolbox.util.ParsedRemind
import com.neko4u.toolbox.util.TextRemindParser
import kotlinx.coroutines.launch
import java.io.File

/**
 * 「快速识别」弹框：输入一句话（可用输入法语音转文字）或拍照/选图 → OCR → TextRemindParser 解析，
 * 结果只回填编辑页，由用户确认后保存。
 */
@Composable
fun QuickRecognizeDialog(
    onDismiss: () -> Unit,
    onRecognized: (ParsedRemind) -> Unit,
) {
    val context = LocalContext.current
    val toast = LocalToast.current
    val scope = rememberCoroutineScope()

    var input by remember { mutableStateOf("") }
    var bitmap by remember { mutableStateOf<Bitmap?>(null) }
    var busy by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("") }
    var cameraUri by remember { mutableStateOf<Uri?>(null) }

    val cameraLauncher = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok ->
        val uri = cameraUri
        if (ok && uri != null) {
            val bmp = loadBitmap(context, uri)
            if (bmp != null) bitmap = bmp else toast.show("读取照片失败，请重试", ToastType.ERROR)
        }
    }
    val galleryLauncher = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) {
            val bmp = loadBitmap(context, uri)
            if (bmp != null) bitmap = bmp else toast.show("读取图片失败，请换一张", ToastType.ERROR)
        }
    }

    fun launchCamera() {
        runCatching {
            val dir = File(context.cacheDir, "camera").apply { mkdirs() }
            val file = File(dir, "ocr_${System.currentTimeMillis()}.jpg")
            val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
            cameraUri = uri
            cameraLauncher.launch(uri)
        }.onFailure {
            toast.show("无法打开相机：${it.message ?: "未知错误"}", ToastType.ERROR)
        }
    }

    fun recognize() {
        if (busy) return
        val typed = input.trim()
        val bmp = bitmap
        if (typed.isEmpty() && bmp == null) {
            toast.show("请输入一段话，或拍照/选图识别", ToastType.ERROR)
            return
        }
        scope.launch {
            busy = true
            try {
                var text = typed
                if (bmp != null) {
                    status = "正在识别图片文字…"
                    val ocr = OcrEngine.recognize(bmp).trim()
                    if (ocr.isEmpty()) {
                        toast.show("没从图片里读到文字，请换张清晰一点的图片或手动输入", ToastType.ERROR)
                        return@launch
                    }
                    text = if (typed.isEmpty()) ocr else "$typed\n$ocr"
                    input = text
                }
                status = "正在解析…"
                val parsed = TextRemindParser.parse(text)
                if (parsed.title.isBlank() && parsed.remindAt == null) {
                    toast.show("没识别出有用信息，请换个说法再试", ToastType.ERROR)
                    return@launch
                }
                onRecognized(parsed)
            } catch (e: Exception) {
                toast.show("识别失败：${e.message ?: "请稍后重试"}", ToastType.ERROR)
            } finally {
                busy = false
                status = ""
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!busy) onDismiss() },
        containerColor = ToolboxColors.BgPrimary,
        shape = RoundedCornerShape(14.dp),
        title = { Text("快速识别", color = ToolboxColors.TextPrimary) },
        text = {
            Column {
                Text(
                    text = "输入一句话（可用输入法语音输入），或拍照/选图识别，点「识别」后自动填入标题和时间",
                    style = MaterialTheme.typography.bodySmall,
                    color = ToolboxColors.TextSecondary,
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = input,
                    onValueChange = { input = it },
                    placeholder = {
                        Text("例如：提醒我3天后的中午12:00参加会议", color = ToolboxColors.TextMuted, fontSize = 13.sp)
                    },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(color = ToolboxColors.TextPrimary),
                    shape = RoundedCornerShape(10.dp),
                    colors = quickFieldColors(),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 100.dp, max = 170.dp),
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedButton(
                        onClick = { launchCamera() },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        Text("拍照", color = ToolboxColors.Accent, fontSize = 14.sp)
                    }
                    OutlinedButton(
                        onClick = {
                            galleryLauncher.launch(
                                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
                            )
                        },
                        enabled = !busy,
                        modifier = Modifier.weight(1f),
                        shape = RoundedCornerShape(10.dp),
                        contentPadding = PaddingValues(vertical = 8.dp),
                    ) {
                        Text("从相册选", color = ToolboxColors.Accent, fontSize = 14.sp)
                    }
                }
                val bmp = bitmap
                if (bmp != null) {
                    Spacer(Modifier.height(10.dp))
                    Image(
                        bitmap = bmp.asImageBitmap(),
                        contentDescription = "待识别图片",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(120.dp)
                            .clip(RoundedCornerShape(10.dp)),
                    )
                }
                if (busy) {
                    Spacer(Modifier.height(10.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(
                            color = ToolboxColors.Accent,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = status.ifBlank { "识别中…" },
                            style = MaterialTheme.typography.bodySmall,
                            color = ToolboxColors.TextSecondary,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { recognize() }, enabled = !busy) {
                Text("识别", color = ToolboxColors.Accent, fontSize = 15.sp)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !busy) {
                Text("取消", color = ToolboxColors.TextSecondary)
            }
        },
    )
}

@Composable
private fun quickFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = ToolboxColors.Accent,
    unfocusedBorderColor = ToolboxColors.BorderSoft,
    focusedContainerColor = ToolboxColors.BgPrimary,
    unfocusedContainerColor = ToolboxColors.BgPrimary,
    cursorColor = ToolboxColors.Accent,
)

/** 解码并按最长边 1600 下采样，避免大图 OOM。 */
private fun loadBitmap(context: Context, uri: Uri, maxSide: Int = 1600): Bitmap? = runCatching {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
    if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching null
    var sample = 1
    while (maxOf(bounds.outWidth, bounds.outHeight) / sample > maxSide) sample *= 2
    val opts = BitmapFactory.Options().apply { inSampleSize = sample }
    context.contentResolver.openInputStream(uri)?.use { BitmapFactory.decodeStream(it, null, opts) }
}.getOrNull()
