package com.neko4u.toolbox.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 闹钟到点 → 弹通知；系统开机 → 按数据库把所有未来提醒重排一遍。
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderScheduler.resyncAll(context.applicationContext)
                } finally {
                    pending.finish()
                }
            }
            return
        }
        val memoId = intent.getLongExtra(ReminderScheduler.EXTRA_MEMO_ID, -1L)
        if (memoId <= 0L) return
        val title = intent.getStringExtra(ReminderScheduler.EXTRA_TITLE).orEmpty().ifBlank { "备忘提醒" }
        val content = intent.getStringExtra(ReminderScheduler.EXTRA_CONTENT).orEmpty()
        ReminderScheduler.showNotification(context.applicationContext, memoId, title, content)
    }
}
