package ua.kpi.geopower.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationManagerCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import ua.kpi.geopower.GeoPowerApplication

class AlertActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra(AlertNotificationHelper.EXTRA_NOTIFICATION_ID, -1)
        if (notificationId == -1) return

        val pendingResult = goAsync()
        val app = context.applicationContext as? GeoPowerApplication

        CoroutineScope(Dispatchers.IO).launch {
            try {
                when (intent.action) {
                    AlertNotificationHelper.ACTION_CONFIRM -> {
                        NotificationManagerCompat.from(context).cancel(notificationId)
                        app?.container?.repository?.updateIncidentStatus(
                            notificationId = notificationId,
                            status = "Підтверджено оператором"
                        )
                    }

                    AlertNotificationHelper.ACTION_SNOOZE -> {
                        NotificationManagerCompat.from(context).cancel(notificationId)
                        val category = intent.getStringExtra(AlertNotificationHelper.EXTRA_CATEGORY) ?: "Тривога"
                        val title = intent.getStringExtra(AlertNotificationHelper.EXTRA_TITLE) ?: "Повторна тривога"
                        val message = intent.getStringExtra(AlertNotificationHelper.EXTRA_MESSAGE) ?: ""
                        val isCritical = intent.getBooleanExtra(AlertNotificationHelper.EXTRA_IS_CRITICAL, true)

                        AlertNotificationHelper.scheduleAlert(
                            context = context,
                            category = category,
                            title = title,
                            message = message,
                            delaySeconds = 10L,
                            isCritical = isCritical,
                            existingId = notificationId
                        )
                        app?.container?.repository?.updateIncidentStatus(
                            notificationId = notificationId,
                            status = "Відкладено на 10 с"
                        )
                    }
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}