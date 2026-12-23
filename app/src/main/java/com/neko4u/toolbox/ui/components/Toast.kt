package com.neko4u.toolbox.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/** 全局轻提示类型，配色对齐服务端 static/js/toast.js。 */
enum class ToastType { SUCCESS, ERROR, INFO }

data class ToastEvent(val id: Long, val message: String, val type: ToastType)

class ToastController {
    private val _events = MutableSharedFlow<ToastEvent>(extraBufferCapacity = 8)
    val events: SharedFlow<ToastEvent> = _events.asSharedFlow()
    private val counter = AtomicLong(0)

    fun show(message: String, type: ToastType = ToastType.INFO) {
        if (message.isBlank()) return
        _events.tryEmit(ToastEvent(counter.incrementAndGet(), message, type))
    }
}

val LocalToast = staticCompositionLocalOf { ToastController() }

private val ToastSuccess = Color(0xFF34A853)
private val ToastError = Color(0xFFE5484D)
private val ToastInfo = Color(0xFFFFC53D)
private val ToastInfoText = Color(0xFF3D2C00)

/** 停留时长（毫秒），到时后开始向上滑出并淡出。 */
private const val TOAST_HOLD_MS = 2400L
/** 同时最多堆叠几条，超出时丢掉最旧的，避免极端刷屏。 */
private const val TOAST_MAX_STACK = 4

/**
 * 全局提示宿主：由根布局挂在页面之上，水平居中、垂直靠下（离底部约 150dp）。
 * 每条提示：淡入+轻微上浮进入 → 停留约 2.4 秒 → 向上滑动并淡出；
 * 短时间内多次触发时按先后顺序纵向堆叠（旧的在上、新的在下），各自独立计时与退场。
 */
@Composable
fun ToastHost(controller: ToastController, modifier: Modifier = Modifier) {
    val items = remember { mutableStateListOf<ToastEvent>() }
    LaunchedEffect(controller) {
        controller.events.collect { ev ->
            if (items.size >= TOAST_MAX_STACK) items.removeAt(0)
            items.add(ev)
        }
    }
    Column(
        modifier = modifier,
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Bottom,
    ) {
        items.forEach { ev ->
            key(ev.id) {
                ToastRow(ev = ev, onFinished = { items.remove(ev) })
            }
        }
    }
}

@Composable
private fun ToastRow(ev: ToastEvent, onFinished: () -> Unit) {
    val density = LocalDensity.current
    val enterOffsetPx = with(density) { 18.dp.toPx() }
    val exitOffsetPx = with(density) { 44.dp.toPx() }
    val alpha = remember { Animatable(0f) }
    val offsetY = remember { Animatable(enterOffsetPx) }

    LaunchedEffect(ev.id) {
        // 进入：淡入 + 从下方轻浮上来
        launch { alpha.animateTo(1f, tween(durationMillis = 180)) }
        offsetY.animateTo(0f, tween(durationMillis = 220, easing = FastOutSlowInEasing))

        delay(TOAST_HOLD_MS)

        // 退场：向上滑动 + 淡出
        launch { alpha.animateTo(0f, tween(durationMillis = 320, easing = FastOutLinearInEasing)) }
        offsetY.animateTo(-exitOffsetPx, tween(durationMillis = 340, easing = FastOutLinearInEasing))
        onFinished()
    }

    Box(
        modifier = Modifier
            .padding(bottom = 10.dp)
            .graphicsLayer {
                this.alpha = alpha.value
                translationY = offsetY.value
            }
            .widthIn(max = 300.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(
                when (ev.type) {
                    ToastType.SUCCESS -> ToastSuccess
                    ToastType.ERROR -> ToastError
                    ToastType.INFO -> ToastInfo
                }
            )
            .padding(horizontal = 16.dp, vertical = 10.dp),
    ) {
        Text(
            text = ev.message,
            color = if (ev.type == ToastType.INFO) ToastInfoText else Color.White,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
        )
    }
}
