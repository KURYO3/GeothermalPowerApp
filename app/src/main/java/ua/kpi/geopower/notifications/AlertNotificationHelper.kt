package ua.kpi.geopower.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit

data class AlertDisplayResult(
    val notificationId: Int,
    val shown: Boolean,
    val channelId: String
)

object AlertNotificationHelper {

    const val CHANNEL_CRITICAL = "geopower_critical_alerts"
    const val CHANNEL_MAINTENANCE = "geopower_maintenance"

    const val ACTION_CONFIRM = "ua.kpi.geopower.ACTION_CONFIRM_ALERT"
    const val ACTION_SNOOZE = "ua.kpi.geopower.ACTION_SNOOZE_ALERT"

    const val EXTRA_NOTIFICATION_ID = "extra_notification_id"
    const val EXTRA_CATEGORY = "extra_category"
    const val EXTRA_TITLE = "extra_title"
    const val EXTRA_MESSAGE = "extra_message"
    const val EXTRA_IS_CRITICAL = "extra_is_critical"

    private const val PREFS_NAME = "geopower_notification_seq"
    private const val KEY_LAST_ID = "last_notification_id"
    private val idLock = Any()

    // Лічильник ідентифікаторів сповіщень зберігається між запусками.
    fun nextId(context: Context): Int = synchronized(idLock) {
        val sp = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val next = sp.getInt(KEY_LAST_ID, 3000) + 1
        sp.edit().putInt(KEY_LAST_ID, next).commit()
        next
    }

    fun resolveChannelId(category: String, isCritical: Boolean): String {
        val isMaintenance = !isCritical || category.contains("Регламент", ignoreCase = true)
        return if (isMaintenance) CHANNEL_MAINTENANCE else CHANNEL_CRITICAL
    }

    fun hasNotificationPermission(context: Context): Boolean {
        val runtimeGranted = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
        return runtimeGranted && NotificationManagerCompat.from(context).areNotificationsEnabled()
    }

    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)
            val criticalChannel = NotificationChannel(
                CHANNEL_CRITICAL,
                "Тривоги станції",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Тривоги демонстраційної діагностики"
                enableVibration(true)
            }
            val maintenanceChannel = NotificationChannel(
                CHANNEL_MAINTENANCE,
                "Регламентні нагадування",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Заплановані нагадування для оперативного персоналу"
            }
            manager.createNotificationChannel(criticalChannel)
            manager.createNotificationChannel(maintenanceChannel)
        }
    }

    @SuppressLint("MissingPermission")
    fun showInteractiveAlert(
        context: Context,
        category: String,
        title: String,
        message: String,
        isCritical: Boolean = true,
        existingId: Int? = null
    ): AlertDisplayResult {
        val notificationId = existingId ?: nextId(context)
        val channelId = resolveChannelId(category, isCritical)
        if (!hasNotificationPermission(context)) {
            return AlertDisplayResult(notificationId = notificationId, shown = false, channelId = channelId)
        }

        val confirmIntent = Intent(context, AlertActionReceiver::class.java).apply {
            action = ACTION_CONFIRM
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_TITLE, title)
        }
        val confirmPending = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 1,
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val snoozeIntent = Intent(context, AlertActionReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra(EXTRA_NOTIFICATION_ID, notificationId)
            putExtra(EXTRA_CATEGORY, category)
            putExtra(EXTRA_TITLE, title)
            putExtra(EXTRA_MESSAGE, message)
            putExtra(EXTRA_IS_CRITICAL, isCritical)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val priority = if (channelId == CHANNEL_CRITICAL) {
            NotificationCompat.PRIORITY_HIGH
        } else {
            NotificationCompat.PRIORITY_DEFAULT
        }
        val smallIcon = if (channelId == CHANNEL_CRITICAL) {
            android.R.drawable.ic_dialog_alert
        } else {
            android.R.drawable.ic_dialog_info
        }

        val notification = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(smallIcon)
            .setContentTitle("$title (#$notificationId)")
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(priority)
            .setAutoCancel(false)
            .addAction(android.R.drawable.ic_menu_save, "Підтвердити", confirmPending)
            .addAction(android.R.drawable.ic_menu_recent_history, "Відкласти на 10 с", snoozePending)
            .build()

        return try {
            NotificationManagerCompat.from(context).notify(notificationId, notification)
            AlertDisplayResult(notificationId = notificationId, shown = true, channelId = channelId)
        } catch (_: SecurityException) {
            AlertDisplayResult(notificationId = notificationId, shown = false, channelId = channelId)
        }
    }

    fun scheduleAlert(
        context: Context,
        category: String,
        title: String,
        message: String,
        delaySeconds: Long,
        isCritical: Boolean = false,
        existingId: Int? = null
    ): Int {
        val notificationId = existingId ?: nextId(context)
        val request = OneTimeWorkRequestBuilder<AlertWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    EXTRA_NOTIFICATION_ID to notificationId,
                    EXTRA_CATEGORY to category,
                    EXTRA_TITLE to title,
                    EXTRA_MESSAGE to message,
                    EXTRA_IS_CRITICAL to isCritical
                )
            )
            .build()
        WorkManager.getInstance(context).enqueue(request)
        return notificationId
    }
}