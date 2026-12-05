package ua.kpi.practical_example_1.pw5.lab18.notifications

import android.content.Context
import androidx.work.Worker
import androidx.work.WorkerParameters

// Показує сповіщення після затримки WorkManager
class GeothermalNotificationWorker(
    appContext: Context,
    params: WorkerParameters
) : Worker(appContext, params) {

    override fun doWork(): Result {
        val notificationId = inputData.getInt(
            "notification_id",
            NotificationHelper.nextNotificationId()
        )
        val category = inputData.getString("category") ?: "Регламент"
        val title = inputData.getString("title") ?: "Нагадування"
        val message = inputData.getString("message") ?: "Нове повідомлення"
        val channelId = inputData.getString("channel_id") ?: NotificationHelper.CHANNEL_ACTION

        // У фоновому завданні повідомлення про відсутній дозвіл не показується
        NotificationHelper.sendInteractiveNotification(
            context = applicationContext,
            category = category,
            title = title,
            message = message,
            channelId = channelId,
            existingId = notificationId,
            showPermissionToast = false
        )

        return Result.success()
    }
}