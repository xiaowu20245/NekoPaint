package io.github.xiaowu20245.nekopaint.core.common

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import io.github.xiaowu20245.nekopaint.MainActivity
import io.github.xiaowu20245.nekopaint.R

/**
 * 任务完成/失败本地通知助手。
 *
 * 严格不展示提示词正文或敏感配置，仅告知模板名称与状态。
 */
class TaskNotificationHelper(
    private val context: Context,
) {
    private val manager: NotificationManager?
        get() = context.getSystemService(NotificationManager::class.java)

    fun notifyTaskFinished(
        templateName: String?,
        success: Boolean,
        promptId: String,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) return
        }
        val notificationManager = manager ?: return
        ensureChannel(notificationManager)

        val title = context.getString(
            if (success) R.string.notification_task_success_title else R.string.notification_task_failed_title,
        )
        val displayName = templateName?.takeIf { it.isNotBlank() }
            ?: context.getString(R.string.notification_task_default_name)
        val body = context.getString(
            if (success) R.string.notification_task_success_body else R.string.notification_task_failed_body,
            displayName,
        )

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            promptId.hashCode(),
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setAutoCancel(true)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .build()

        notificationManager.notify(promptId.hashCode(), notification)
    }

    private fun ensureChannel(notificationManager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.notification_channel_tasks_name),
            NotificationManager.IMPORTANCE_DEFAULT,
        ).apply {
            description = context.getString(R.string.notification_channel_tasks_desc)
        }
        notificationManager.createNotificationChannel(channel)
    }

    private companion object {
        const val CHANNEL_ID = "task_completion"
    }
}
