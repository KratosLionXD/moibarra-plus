package dev.moibarra

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.IBinder

// Un servizio in primo piano: rende più difficile che One UI chiuda l'app per risparmiare batteria
class KeepAliveService : Service() {

    companion object {
        private const val CHANNEL = "keepalive"

        // Accende o spegne secondo l'impostazione. Se Android non permette l'avvio si riprova più tardi.
        fun apply(context: Context) {
            val intent = Intent(context, KeepAliveService::class.java)
            runCatching {
                if (Store(context).keepAlive) context.startForegroundService(intent) else context.stopService(intent)
            }
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL, "Protezione in background", NotificationManager.IMPORTANCE_MIN)
        )
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(this, CHANNEL)
            .setSmallIcon(R.drawable.ic_bar)
            .setContentTitle("MoiBarra+ è in ascolto")
            .setContentIntent(open)
            .setOngoing(true)
            .build()
        runCatching { startForeground(2, notification) }.onFailure { stopSelf() }
        return START_STICKY
    }
}
