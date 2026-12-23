package com.neko4u.toolbox.ocr

import android.graphics.Bitmap
import com.google.android.gms.tasks.Tasks
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.text.TextRecognition
import com.google.mlkit.vision.text.chinese.ChineseTextRecognizerOptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.TimeUnit

/** 离线中文文字识别（ML Kit 捆绑模型，不依赖 Google Play 服务）；返回按行拼接的文本。 */
object OcrEngine {
    suspend fun recognize(bitmap: Bitmap): String = withContext(Dispatchers.IO) {
        val recognizer = TextRecognition.getClient(ChineseTextRecognizerOptions.Builder().build())
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            val result = Tasks.await(recognizer.process(image), 25, TimeUnit.SECONDS)
            result.text
        } finally {
            runCatching { recognizer.close() }
        }
    }
}
