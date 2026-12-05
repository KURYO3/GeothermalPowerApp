package ua.kpi.practical_example_1.pw5.lab18.notifications

import android.Manifest
import android.R
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.workDataOf
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

// Керує каналами, локальними сповіщеннями та відкладеними завданнями
object NotificationHelper {

    const val CHANNEL_TEMP = "geothermal_temp_channel"
    const val CHANNEL_ACTION = "geothermal_action_channel"
    const val CHANNEL_INTERACTIVE = "geothermal_interactive_channel"

    const val ACTION_CONFIRM = "ua.kpi.practical_example_18.ACTION_CONFIRM"
    const val ACTION_SNOOZE = "ua.kpi.practical_example_18.ACTION_SNOOZE"

    // Атомарний лічильник видає ідентифікатори в межах процесу
    private val idGenerator = AtomicInteger(2000)
    fun nextNotificationId(): Int = idGenerator.incrementAndGet()

    // NotificationManager реєструє три канали з Android 8
    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val manager = context.getSystemService(NotificationManager::class.java)

            val tempChannel = NotificationChannel(
                CHANNEL_TEMP,
                "Сповіщення про температуру",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Термінові повідомлення про температуру"
                enableVibration(true)
            }

            val actionChannel = NotificationChannel(
                CHANNEL_ACTION,
                "Регламентні нагадування",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = "Планові нагадування про перевірку турбіни та клапанів"
            }

            val interactiveChannel = NotificationChannel(
                CHANNEL_INTERACTIVE,
                "Інтерактивні сповіщення",
                NotificationManager.IMPORTANCE_HIGH
            ).apply {
                description = "Сповіщення з кнопками підтвердження або відкладення"
                enableVibration(true)
            }

            manager.createNotificationChannel(tempChannel)
            manager.createNotificationChannel(actionChannel)
            manager.createNotificationChannel(interactiveChannel)
        }
    }

    // Показує сповіщення з діями та додає активний запис до журналу
    fun sendInteractiveNotification(
        context: Context,
        category: String,
        title: String,
        message: String,
        channelId: String = CHANNEL_INTERACTIVE,
        existingId: Int? = null,
        showPermissionToast: Boolean = true
    ) {
        // З Android 13 показ потребує дозволу POST_NOTIFICATIONS
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ActivityCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) != PackageManager.PERMISSION_GRANTED
        ) {
            if (showPermissionToast) {
                Toast.makeText(context, "Надайте дозвіл на сповіщення", Toast.LENGTH_SHORT).show()
            }
            return
        }

        val notificationId = existingId ?: nextNotificationId()

        // Окремі PendingIntent передають дії та ідентифікатор сповіщення приймачу
        val confirmIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_CONFIRM
            putExtra("notification_id", notificationId)
            putExtra("title", title)
        }
        val confirmPending = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 1,
            confirmIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        // Для повторного показу передаємо також канал і текст сповіщення
        val snoozeIntent = Intent(context, NotificationActionReceiver::class.java).apply {
            action = ACTION_SNOOZE
            putExtra("notification_id", notificationId)
            putExtra("category", category)
            putExtra("title", title)
            putExtra("message", message)
            putExtra("channel_id", channelId)
        }
        val snoozePending = PendingIntent.getBroadcast(
            context,
            notificationId * 10 + 2,
            snoozeIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_dialog_alert)
            .setContentTitle(title)
            .setContentText(message)
            .setStyle(NotificationCompat.BigTextStyle().bigText(message))
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(false)
            .addAction(R.drawable.ic_menu_save, "Підтвердити", confirmPending)
            .addAction(R.drawable.ic_menu_recent_history, "Відкласти на 10 с", snoozePending)

        NotificationManagerCompat.from(context).notify(notificationId, builder.build())

        NotificationStateStore.upsertAlert(
            id = notificationId,
            category = category,
            title = title,
            message = message,
            status = AlertStatus.ACTIVE
        )
    }

    // WorkManager запускає показ після мінімальної затримки в секундах
    fun scheduleNotification(
        context: Context,
        category: String,
        title: String,
        message: String,
        channelId: String,
        delaySeconds: Long,
        existingId: Int? = null
    ) {
        val notificationId = existingId ?: nextNotificationId()

        val workRequest = OneTimeWorkRequestBuilder<GeothermalNotificationWorker>()
            .setInitialDelay(delaySeconds, TimeUnit.SECONDS)
            .setInputData(
                workDataOf(
                    "notification_id" to notificationId,
                    "category" to category,
                    "title" to title,
                    "message" to message,
                    "channel_id" to channelId
                )
            )
            .build()

        WorkManager.getInstance(context).enqueue(workRequest)

        NotificationStateStore.upsertAlert(
            id = notificationId,
            category = category,
            title = title,
            message = message,
            status = if (existingId != null) AlertStatus.SNOOZED else AlertStatus.SCHEDULED
        )

        Toast.makeText(
            context,
            "Сповіщення «$category» заплановано через $delaySeconds с",
            Toast.LENGTH_SHORT
        ).show()
    }
}