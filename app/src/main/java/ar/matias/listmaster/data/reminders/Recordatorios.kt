package ar.matias.listmaster.data.reminders

import android.app.AlarmManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import ar.matias.listmaster.ListMasterApplication
import ar.matias.listmaster.MainActivity
import ar.matias.listmaster.R
import ar.matias.listmaster.domain.ReminderText
import ar.matias.listmaster.domain.Reminders
import java.time.LocalDate
import java.time.ZonedDateTime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

/**
 * Programa el aviso diario con una alarma inexacta: no pide permiso de alarmas exactas y
 * Android puede correrla unos minutos, que para «qué vence hoy» da igual.
 */
object ReminderScheduler {
    const val CHANNEL_ID = "recordatorios"
    const val ACTION_FIRE = "ar.matias.listmaster.RECORDATORIO"
    private const val NOTIFICATION_ID = 1001

    private fun firePending(context: Context): PendingIntent = PendingIntent.getBroadcast(
        context,
        0,
        Intent(context, ReminderReceiver::class.java).setAction(ACTION_FIRE),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    /** Deja la alarma como dicen las preferencias: una sola, o ninguna. */
    fun sync(context: Context, activos: Boolean, minutos: Int) {
        val alarms = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pending = firePending(context)
        if (!activos) {
            alarms.cancel(pending)
            return
        }
        val next = Reminders.nextTrigger(ZonedDateTime.now(), minutos / 60, minutos % 60)
        alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, next.toInstant().toEpochMilli(), pending)
    }

    fun notify(context: Context, summary: Reminders.Summary) {
        if (summary.isEmpty) return
        val manager = NotificationManagerCompat.from(context)
        if (!manager.areNotificationsEnabled()) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            context.getString(R.string.reminders_channel),
            NotificationManager.IMPORTANCE_DEFAULT,
        )
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            context,
            1,
            Intent(context, MainActivity::class.java)
                .putExtra(MainActivity.EXTRA_OPEN_AGENDA, true)
                .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val body = ReminderText.body(summary)
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_check_list)
            .setContentTitle(ReminderText.title(summary))
            .setContentText(body.lineSequence().first())
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        @Suppress("MissingPermission") // areNotificationsEnabled() ya cubre POST_NOTIFICATIONS
        manager.notify(NOTIFICATION_ID, notification)
    }
}

/** Dispara el aviso y re-agenda el siguiente; también rearma la alarma tras reinicio o cambio de hora. */
class ReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext as ListMasterApplication
        val prefs = app.preferences.recordatorios.value
        ReminderScheduler.sync(context, prefs.activos, prefs.minutos)
        if (intent.action != ReminderScheduler.ACTION_FIRE || !prefs.activos) return

        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val data = app.repository.snapshot()
                val summary = Reminders.summary(data.tasks, data.projects, LocalDate.now())
                ReminderScheduler.notify(context, summary)
            } finally {
                pending.finish()
            }
        }
    }
}
