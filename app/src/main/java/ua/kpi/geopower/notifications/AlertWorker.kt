package ua.kpi.geopower.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import ua.kpi.geopower.GeoPowerApplication
import ua.kpi.geopower.data.local.entity.IncidentLogEntity

class AlertWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val notificationId = inputData.getInt(
            AlertNotificationHelper.EXTRA_NOTIFICATION_ID,
            AlertNotificationHelper.nextId(applicationContext)
        )
        val category = inputData.getString(AlertNotificationHelper.EXTRA_CATEGORY) ?: "Регламент"
        val title = inputData.getString(AlertNotificationHelper.EXTRA_TITLE) ?: "Сповіщення станції"
        val message = inputData.getString(AlertNotificationHelper.EXTRA_MESSAGE)
            ?: "Необхідна перевірка параметрів свердловини"
        val isCritical = inputData.getBoolean(AlertNotificationHelper.EXTRA_IS_CRITICAL, false)

        val displayResult = AlertNotificationHelper.showInteractiveAlert(
            context = applicationContext,
            category = category,
            title = title,
            message = message,
            isCritical = isCritical,
            existingId = notificationId
        )

        val statusText = if (displayResult.shown) {
            "Сповіщення надіслано"
        } else {
            "Сповіщення не показано: немає дозволу"
        }

        val app = applicationContext as? GeoPowerApplication
        app?.container?.repository?.upsertIncident(
            IncidentLogEntity(
                notificationId = displayResult.notificationId,
                category = category,
                title = title,
                message = message,
                status = statusText
            )
        )
        return Result.success()
    }
}