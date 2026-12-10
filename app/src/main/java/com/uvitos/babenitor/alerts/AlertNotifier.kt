package com.uvitos.babenitor.alerts

import com.uvitos.babenitor.*
import com.uvitos.babenitor.model.*
import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat

/** Android notifications: the persistent "vigilando" one and the alert ones. */
class AlertNotifier(context: Context) {
    private val context = context.applicationContext
    private val manager = NotificationManagerCompat.from(this.context)

    fun createChannels() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val system = context.getSystemService(NotificationManager::class.java)

        system.deleteNotificationChannel(OLD_CHANNEL_FACE_DOWN)
        val safety = NotificationChannel(
            CHANNEL_SAFETY, "Seguridad del bebé", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Posición anormal, caída o movimiento anormal del bebé. Suena como una alarma."
            enableVibration(true)
            vibrationPattern = longArrayOf(0, 800, 400, 800, 400, 800)
            setSound(
                RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_ALARM)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build()
            )
            setBypassDnd(true)
        }
        val alerts = NotificationChannel(
            CHANNEL_ALERTS, "Alertas", NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = "Zonas, sonido, temperatura y desconexión de los dispositivos."
            enableVibration(true)
        }
        val monitoring = NotificationChannel(
            CHANNEL_MONITORING, "Vigilancia activa", NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Aviso permanente mientras Babenitor vigila en segundo plano."
            setShowBadge(false)
        }
        system.createNotificationChannels(listOf(safety, alerts, monitoring))
    }

    fun canPost(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) ==
            PackageManager.PERMISSION_GRANTED

    fun postAlert(alert: AlertItem) {
        if (!canPost()) return
        val safety = alert.category.safety
        val notification = NotificationCompat.Builder(
            context, if (safety) CHANNEL_SAFETY else CHANNEL_ALERTS
        )
            .setSmallIcon(R.drawable.ic_stat_babenitor)
            .setContentTitle(alert.title)
            .setContentText(alert.detail)
            .setSubText(alert.category.label)
            .setStyle(NotificationCompat.BigTextStyle().bigText(alert.detail))
            .setPriority(if (safety) NotificationCompat.PRIORITY_MAX else NotificationCompat.PRIORITY_HIGH)
            .setCategory(if (safety) NotificationCompat.CATEGORY_ALARM else NotificationCompat.CATEGORY_STATUS)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setWhen(alert.occurredAtMillis)
            .setShowWhen(true)
            .setAutoCancel(true)
            .setContentIntent(openAlertIntent(alert.id))
            .build()
        try {
            manager.notify(NOTIFICATION_ALERT_BASE + alert.id, notification)
        } catch (_: SecurityException) {
            // Permission revoked between the check and the call.
        }
    }

    fun monitoringNotification(text: String): Notification =
        NotificationCompat.Builder(context, CHANNEL_MONITORING)
            .setSmallIcon(R.drawable.ic_stat_babenitor)
            .setContentTitle("Babenitor vigilando")
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(openAppIntent())
            .build()

    fun updateMonitoring(text: String) {
        if (!canPost()) return
        try {
            manager.notify(NOTIFICATION_MONITORING, monitoringNotification(text))
        } catch (_: SecurityException) {
        }
    }

    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        context, 0,
        Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    /** Opens the detail of [alertId]. One request code per alert, so each keeps its own id. */
    private fun openAlertIntent(alertId: Int): PendingIntent = PendingIntent.getActivity(
        context, NOTIFICATION_ALERT_BASE + alertId,
        Intent(context, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putExtra(MainActivity.EXTRA_ALERT_ID, alertId),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
    )

    companion object {
        const val CHANNEL_SAFETY = "seguridad"
        /** Channel of the old face-down alert, now part of [CHANNEL_SAFETY]. */
        private const val OLD_CHANNEL_FACE_DOWN = "boca_abajo"
        const val CHANNEL_ALERTS = "alertas"
        const val CHANNEL_MONITORING = "vigilancia"
        const val NOTIFICATION_MONITORING = 1
        private const val NOTIFICATION_ALERT_BASE = 1000
    }
}
