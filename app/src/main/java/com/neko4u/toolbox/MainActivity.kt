package com.neko4u.toolbox

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.lifecycle.lifecycleScope
import com.neko4u.toolbox.navigation.ToolboxRoot
import com.neko4u.toolbox.reminder.ReminderScheduler
import com.neko4u.toolbox.ui.theme.ToolboxTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContent {
            ToolboxTheme {
                ToolboxRoot()
            }
        }
        // 每次启动都按数据库把未来的提醒重排一遍（覆盖旧闹钟，幂等），
        // 以防重装/清数据/系统清理后闹钟丢失；开机广播里走的是同一个 resyncAll。
        lifecycleScope.launch(Dispatchers.IO) {
            runCatching { ReminderScheduler.resyncAll(applicationContext) }
        }
    }
}
