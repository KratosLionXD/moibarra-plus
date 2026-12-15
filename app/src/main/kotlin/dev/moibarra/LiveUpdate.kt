package dev.moibarra

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Bundle

// Costruisce la notifica "Live Update" di Android 16, quella che One UI mette nella Now Bar.
object LiveUpdate {
    private const val CHANNEL = "live"

    fun post(
        context: Context,
        tag: String,
        title: String,
        text: String,
        percent: Int?,
        open: PendingIntent? = null,
        largeIcon: Icon? = null,
    ): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Now Bar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )

        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_bar)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setLargeIcon(largeIcon)
            // equivale a setRequestPromotedOngoing(true)
            .addExtras(Bundle().apply { putBoolean("android.requestPromotedOngoing", true) })

        if (percent != null) {
            builder.setStyle(
                Notification.ProgressStyle()
                    .addProgressSegment(Notification.ProgressStyle.Segment(100))
                    .setProgress(percent)
            )
            builder.setShortCriticalText("$percent%")
        }

        val notification = builder.build()
        manager.notify(tag, 1, notification)
        return notification
    }

    fun cancel(context: Context, tag: String) =
        context.getSystemService(NotificationManager::class.java).cancel(tag, 1)
}
