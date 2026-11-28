package ar.matias.listmaster.data.remote

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import ar.matias.listmaster.ListMasterApplication
import ar.matias.listmaster.MainActivity
import ar.matias.listmaster.R

/**
 * Mantiene viva la Sesión Web cuando la app queda en segundo plano.
 *
 * El servidor HTTP vive en el proceso de la app. Sin un servicio en primer
 * plano, Android puede congelar o matar ese proceso al salir de la app y la
 * computadora pierde la conexión. El servicio no guarda datos: sólo le pide al
 * sistema que no duerma el proceso mientras la sesión esté abierta.
 */
class WebSessionService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            (application as ListMasterApplication).webSession.stop()
            stopSelf()
            return START_NOT_STICKY
        }
        val url = intent?.getStringExtra(EXTRA_URL).orEmpty()
        val code = intent?.getStringExtra(EXTRA_CODE).orEmpty()
        startInForeground(buildNotification(url, code))
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    private fun startInForeground(notification: Notification) {
        // En Android 14 el tipo tiene que coincidir con el del manifiesto.
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        } else {
            0
        }
        ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, type)
    }

    private fun buildNotification(url: String, code: String): Notification {
        val detail = if (code.isNotEmpty()) {
            "${getString(R.string.web_session_code, code)} · $url"
        } else {
            url
        }
        val openApp = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val stopSession = PendingIntent.getService(
            this,
            1,
            Intent(this, WebSessionService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_phone)
            .setContentTitle(getString(R.string.web_session_notification_title))
            .setContentText(detail)
            .setStyle(NotificationCompat.BigTextStyle().bigText(detail))
            .setContentIntent(openApp)
            .addAction(0, getString(R.string.web_session_stop), stopSession)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            getString(R.string.web_session_notification_channel),
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = getString(R.string.web_session_notification_channel_help)
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "web_session"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP = "ar.matias.listmaster.action.STOP_WEB_SESSION"
        private const val EXTRA_URL = "url"
        private const val EXTRA_CODE = "code"

        /** Arranca el servicio que mantiene la sesión viva en segundo plano. */
        fun start(context: Context, url: String, code: String) {
            val intent = Intent(context, WebSessionService::class.java)
                .putExtra(EXTRA_URL, url)
                .putExtra(EXTRA_CODE, code)
            ContextCompat.startForegroundService(context, intent)
        }

        /** Lo cierra cuando la sesión termina o se cierra a mano. */
        fun stop(context: Context) {
            context.stopService(Intent(context, WebSessionService::class.java))
        }
    }
}
