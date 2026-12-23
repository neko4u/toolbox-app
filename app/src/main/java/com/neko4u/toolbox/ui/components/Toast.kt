package com.neko4u.toolbox.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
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

/** 顶部居中悬浮、2.6 秒自动消失的全局提示；由根布局挂在页面之上。 */
@Composable
fun ToastHost(controller: ToastController, modifier: Modifier = Modifier) {
    val items = remember { mutableStateListOf<ToastEvent>() }
    LaunchedEffect(controller) {
        coroutineScope {
            controller.events.collect { ev ->
                items.add(ev)
                launch {
                    delay(2600)
                    items.remove(ev)
                }
            }
        }
    }
    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        items.forEach { ev ->
            Box(
                modifier = Modifier
                    .padding(bottom = 8.dp)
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
    }
}
