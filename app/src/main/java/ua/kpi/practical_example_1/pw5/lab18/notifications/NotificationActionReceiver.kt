package ua.kpi.practical_example_1.pw5.lab18.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.core.app.NotificationManagerCompat

// BroadcastReceiver обробляє підтвердження й відкладення та оновлює журнал
class NotificationActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val notificationId = intent.getIntExtra("notification_id", -1)
        val manager = NotificationManagerCompat.from(context)

        when (intent.action) {
            NotificationHelper.ACTION_CONFIRM -> {
                if (notificationId != -1) {
                    manager.cancel(notificationId)
                    NotificationStateStore.updateStatus(notificationId, AlertStatus.CONFIRMED)
                }
                Toast.makeText(
                    context,
                    "Подію #$notificationId підтверджено",
                    Toast.LENGTH_SHORT
                ).show()
            }

            NotificationHelper.ACTION_SNOOZE -> {
                if (notificationId != -1) {
                    manager.cancel(notificationId)
                    val category = intent.getStringExtra("category") ?: "Відкладено"
                    val title = intent.getStringExtra("title") ?: "Повторне нагадування"
                    val message = intent.getStringExtra("message") ?: "Ви відклали це сповіщення"
                    val channelId = intent.getStringExtra("channel_id")
                        ?: NotificationHelper.CHANNEL_INTERACTIVE

                    // WorkManager планує повторний показ із затримкою 10 с
                    NotificationHelper.scheduleNotification(
                        context = context,
                        category = category,
                        title = title,
                        message = message,
                        channelId = channelId,
                        delaySeconds = 10L,
                        existingId = notificationId
                    )
                }
            }
        }
    }
}