package com.neko4u.toolbox.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.neko4u.toolbox.ToolboxApplication
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * 闹钟到点 → 读库确认仍然有效（未删除/未处理/仍有提醒时间）后弹通知；
 * 通知动作按钮（已处理 / 延期7天 / 延期30天）→ ReminderActions；
 * 系统开机 → 按数据库把所有未来提醒重排一遍。
 */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action
        if (action == Intent.ACTION_BOOT_COMPLETED) {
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

        // 通知上的动作按钮
        if (action == ReminderActions.ACTION_MARK_DONE ||
            action == ReminderActions.ACTION_SNOOZE_7 ||
            action == ReminderActions.ACTION_SNOOZE_30
        ) {
            val pending = goAsync()
            CoroutineScope(Dispatchers.IO).launch {
                try {
                    ReminderActions.handleNotificationAction(context.applicationContext, action!!, memoId)
                } finally {
                    pending.finish()
                }
            }
            return
        }

        // 闹钟到点：以数据库为准，已处理/已删除/提醒时间被改掉的都不再提醒
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val app = context.applicationContext as? ToolboxApplication
                val memo = app?.repository?.getMemo(memoId)
                if (memo == null || memo.isDone || memo.remindAt == null) return@launch
                ReminderScheduler.showNotification(
                    context.applicationContext,
                    memo.id,
                    memo.title.ifBlank { "备忘提醒" },
                    memo.content,
                )
            } finally {
                pending.finish()
            }
        }
    }
}
