package gamalsolutions.gamalprojects.autosavecontactscrm.notifications

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.core.app.NotificationCompat
import gamalsolutions.gamalprojects.autosavecontactscrm.MainActivity
import gamalsolutions.gamalprojects.autosavecontactscrm.managers.AppPreferences

object NotificationHelper {

    private const val CHANNEL_CRM_EVENTS = "channel_crm_events"
    private const val CHANNEL_FOREGROUND_SERVICE = "channel_foreground_service"
    private const val NOTIFICATION_ID_EVENT = 101
    const val NOTIFICATION_ID_FOREGROUND = 102

    fun createNotificationChannels(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val isEnglish = AppPreferences.getLanguageCode(context) == AppPreferences.LANG_EN
            val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

            // Channel 1: Foreground Service Sticky Notification
            val serviceChannel = NotificationChannel(
                CHANNEL_FOREGROUND_SERVICE,
                if (isEnglish) "CRM Monitoring Service" else "حالة نظام المراقبة CRM",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = if (isEnglish) {
                    "Displays background call and message monitoring status"
                } else {
                    "يعرض حالة خدمة رصد المكالمات والرسائل بالخلفية"
                }
                setShowBadge(false)
            }
            notificationManager.createNotificationChannel(serviceChannel)

            // Channel 2: Intelligent AutoSave Events notifications
            val eventChannel = NotificationChannel(
                CHANNEL_CRM_EVENTS,
                if (isEnglish) "Auto-Save & Client Alerts" else "إشعارات الحفظ التلقائي والعملاء",
                NotificationManager.IMPORTANCE_DEFAULT
            ).apply {
                description = if (isEnglish) {
                    "Instant alerts when new contacts are detected and auto-saved"
                } else {
                    "إشعارات فوريّة عند رصد وحفظ الأرقام الجديدة تلقائياً"
                }
            }
            notificationManager.createNotificationChannel(eventChannel)
        }
    }

    fun showNotification(context: Context, title: String, message: String) {
        createNotificationChannels(context)
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, CHANNEL_CRM_EVENTS)
            .setSmallIcon(android.R.drawable.stat_notify_chat)
            .setContentTitle(title)
            .setContentText(message)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)

        val notificationManager = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notificationManager.notify(NOTIFICATION_ID_EVENT, builder.build())
    }

    fun getForegroundServiceNotification(
        context: Context,
        savedCount: Int,
        statusText: String
    ): Notification {
        val isEnglish = AppPreferences.getLanguageCode(context) == AppPreferences.LANG_EN
        val localizedStatus = if (isEnglish && statusText == "رصد مستمر نشط بالخلفية") {
            "Continuous background monitoring active"
        } else {
            statusText
        }
        val title = if (isEnglish) {
            "AutoSave Contacts CRM Active"
        } else {
            "AutoSave Contacts CRM نشط"
        }
        val contentText = if (isEnglish) {
            "Status: $localizedStatus | Saved Clients: $savedCount"
        } else {
            "الحالة: $localizedStatus | العملاء المحفوظون: $savedCount"
        }

        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            context,
            102,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val notification = NotificationCompat.Builder(context, CHANNEL_FOREGROUND_SERVICE)
            .setSmallIcon(android.R.drawable.presence_online)
            .setContentTitle(title)
            .setContentText(contentText)
            .setOngoing(true)
            .setAutoCancel(false)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(false)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setContentIntent(pendingIntent)
            .setCategory(Notification.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()

        notification.flags = notification.flags or Notification.FLAG_ONGOING_EVENT or Notification.FLAG_NO_CLEAR
        return notification
    }
}
