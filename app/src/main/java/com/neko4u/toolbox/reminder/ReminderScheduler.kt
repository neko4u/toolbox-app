package com.neko4u.toolbox.reminder

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import com.neko4u.toolbox.MainActivity
import com.neko4u.toolbox.R
import com.neko4u.toolbox.data.db.AppDatabase

/**
 * 备忘提醒的本地调度：AlarmManager 精确闹钟 + 系统通知，全部原生 API，无第三方推送。
 * 同一条备忘用 memoId 作为 PendingIntent requestCode / 通知 id，改、删时可直接覆盖或取消。
 */
object ReminderScheduler {
    const val CHANNEL_ID = "memo_reminder"
    const val EXTRA_MEMO_ID = "memo_id"
    const val EXTRA_TITLE = "memo_title"
    const val EXTRA_CONTENT = "memo_content"

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        if (nm.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "备忘提醒",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "备忘到期时发出的提醒通知"
        }
        nm.createNotificationChannel(channel)
    }

    /** Android 12+ 需要「闹钟和提醒」权限才能准点；未授权时退回非精确闹钟（可能延迟几分钟）。 */
    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) return true
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        return am.canScheduleExactAlarms()
    }

    fun schedule(context: Context, memoId: Long, remindAt: Long, title: String, content: String) {
        ensureChannel(context)
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = alarmIntent(context, memoId, title, content)
        if (canScheduleExact(context)) {
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remindAt, pi)
        } else {
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, remindAt, pi)
        }
    }

    fun cancel(context: Context, memoId: Long) {
        val am = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = PendingIntent.getBroadcast(
            context,
            memoId.toInt(),
            Intent(context, ReminderReceiver::class.java),
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
        )
        if (pi != null) {
            am.cancel(pi)
            pi.cancel()
        }
    }

    private fun alarmIntent(context: Context, memoId: Long, title: String, content: String): PendingIntent {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            putExtra(EXTRA_MEMO_ID, memoId)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_CONTENT, content)
        }
        return PendingIntent.getBroadcast(
            context,
            memoId.toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
    }

    fun showNotification(context: Context, memoId: Long, title: String, content: String) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            context.checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val tapIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_MEMO_ID, memoId)
        }
        val contentPi = PendingIntent.getActivity(
            context,
            memoId.toInt(),
            tapIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val text = content.ifBlank { "备忘提醒时间到了" }
        val builder = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setContentIntent(contentPi)
        // 通知上的快捷动作：已处理 / 延期7天 / 延期30天（都由 ReminderReceiver 处理）
        addAction(builder, context, memoId, 0, "已处理", ReminderActions.ACTION_MARK_DONE)
        addAction(builder, context, memoId, 1, "延期7天", ReminderActions.ACTION_SNOOZE_7)
        addAction(builder, context, memoId, 2, "延期30天", ReminderActions.ACTION_SNOOZE_30)
        nm.notify(memoId.toInt(), builder.build())
    }

    private fun addAction(
        builder: NotificationCompat.Builder,
        context: Context,
        memoId: Long,
        slot: Int,
        label: String,
        action: String,
    ) {
        val intent = Intent(context, ReminderReceiver::class.java).apply {
            this.action = action
            putExtra(EXTRA_MEMO_ID, memoId)
        }
        val pi = PendingIntent.getBroadcast(
            context,
            (memoId * 4 + slot).toInt(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        builder.addAction(R.drawable.ic_notification, label, pi)
    }

    /** 关闭某条备忘已弹出的提醒通知（如果有）。 */
    fun cancelNotification(context: Context, memoId: Long) {
        val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.cancel(memoId.toInt())
    }

    /**
     * 按数据库重排所有未来提醒。应用每次启动、系统开机后各调一次。
     * 幂等：requestCode 固定为 memoId，重复调用只是覆盖同一个闹钟。
     */
    suspend fun resyncAll(context: Context) {
        val db = AppDatabase.get(context)
        val now = System.currentTimeMillis()
        val pending = db.memoDao().activeWithRemind()
            .filter { !it.isDone && it.remindAt != null && it.remindAt > now }
        pending.forEach { memo ->
            schedule(context, memo.id, memo.remindAt!!, memo.title, memo.content)
        }
    }
}
