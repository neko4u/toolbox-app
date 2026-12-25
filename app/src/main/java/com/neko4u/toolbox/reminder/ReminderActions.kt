package com.neko4u.toolbox.reminder

import android.content.Context
import com.neko4u.toolbox.ToolboxApplication

/**
 * 提醒的「后续动作」统一入口：标记已处理 / 延期 7 天 / 延期 30 天。
 * 通知按钮（ReminderReceiver）和列表长按菜单共用这一套逻辑，保证 DB、闹钟、云同步三处一致。
 */
object ReminderActions {
    const val ACTION_MARK_DONE = "com.neko4u.toolbox.action.REMINDER_MARK_DONE"
    const val ACTION_SNOOZE_7 = "com.neko4u.toolbox.action.REMINDER_SNOOZE_7"
    const val ACTION_SNOOZE_30 = "com.neko4u.toolbox.action.REMINDER_SNOOZE_30"

    const val SNOOZE_DAYS_SHORT = 7
    const val SNOOZE_DAYS_LONG = 30

    /** 标记已处理（done=true）或恢复待处理（done=false）。已处理：取消闹钟；恢复：若提醒在未来则重排闹钟。 */
    suspend fun markDone(context: Context, memoId: Long, done: Boolean = true) {
        val app = context.applicationContext as? ToolboxApplication ?: return
        val memo = app.repository.getMemo(memoId) ?: return
        app.repository.setMemoDone(memoId, done)
        if (done) {
            ReminderScheduler.cancel(context.applicationContext, memoId)
            ReminderScheduler.cancelNotification(context.applicationContext, memoId)
        } else {
            val remindAt = memo.remindAt
            if (remindAt != null && remindAt > System.currentTimeMillis()) {
                ReminderScheduler.schedule(context.applicationContext, memoId, remindAt, memo.title, memo.content)
            }
        }
        app.syncManager.pushQuietly()
    }

    /** 延期 days 天：更新提醒时间并重排闹钟，返回新的提醒时间（没有提醒时间返回 null）。 */
    suspend fun snooze(context: Context, memoId: Long, days: Int): Long? {
        val app = context.applicationContext as? ToolboxApplication ?: return null
        val memo = app.repository.getMemo(memoId) ?: return null
        val newAt = app.repository.postponeMemoRemind(memoId, days) ?: return null
        ReminderScheduler.schedule(context.applicationContext, memoId, newAt, memo.title, memo.content)
        ReminderScheduler.cancelNotification(context.applicationContext, memoId)
        app.syncManager.pushQuietly()
        return newAt
    }

    /** 处理通知上的动作按钮（由 ReminderReceiver 调用）。 */
    suspend fun handleNotificationAction(context: Context, action: String, memoId: Long) {
        when (action) {
            ACTION_MARK_DONE -> markDone(context, memoId, true)
            ACTION_SNOOZE_7 -> snooze(context, memoId, SNOOZE_DAYS_SHORT)
            ACTION_SNOOZE_30 -> snooze(context, memoId, SNOOZE_DAYS_LONG)
        }
    }

    /** 关闭某条备忘的提醒通知（如果有）。 */
    fun dismissNotification(context: Context, memoId: Long) {
        ReminderScheduler.cancelNotification(context, memoId)
    }
}
