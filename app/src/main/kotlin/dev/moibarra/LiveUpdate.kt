package dev.moibarra

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle

// Costruisce la notifica "Live Update" di Android 16 con in più i dati per la Now Bar Samsung.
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
        code: String? = null,
        smallIcon: Icon? = null,
        appName: String? = null,
        actions: List<Notification.Action> = emptyList(),
        hidden: Boolean = false,
        color: Int = 0,
    ): Notification {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(CHANNEL, "Now Bar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                setSound(null, null)
                enableVibration(false)
            }
        )

        val short = code ?: percent?.let { "$it%" } ?: title.take(12)
        val extras = Bundle().apply {
            // equivale a setRequestPromotedOngoing(true)
            putBoolean("android.requestPromotedOngoing", true)
            // campi proprietari Samsung per chip e Now Bar
            putInt("android.ongoingActivityNoti.style", 1)
            putString("android.ongoingActivityNoti.primaryInfo", title)
            putString("android.ongoingActivityNoti.secondaryInfo", text)
            putString("android.ongoingActivityNoti.nowbarPrimaryInfo", title)
            putString("android.ongoingActivityNoti.nowbarSecondaryInfo", text.ifBlank { short })
        }

        if (color != 0) extras.putInt("android.ongoingActivityNoti.chipBgColor", color)

        val builder = Notification.Builder(context, CHANNEL)
            .setSmallIcon(smallIcon ?: Icon.createWithResource(context, R.drawable.ic_bar))
            .setSubText(appName)
            .setColor(color)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setLargeIcon(largeIcon)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addExtras(extras)

        if (Build.VERSION.SDK_INT >= 36) {
            builder.setShortCriticalText(short)
            if (percent != null) {
                builder.setStyle(
                    Notification.ProgressStyle()
                        .addProgressSegment(Notification.ProgressStyle.Segment(100))
                        .setProgress(percent)
                )
            }
        }

        if (code != null) {
            val copy = PendingIntent.getBroadcast(
                context, tag.hashCode(),
                Intent(context, CopyReceiver::class.java).putExtra("code", code),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(
                Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_bar), "Copia $code", copy).build()
            )
            builder.setTimeoutAfter(3 * 60_000L)
        }

        // Android mostra al massimo 3 tasti
        actions.take(if (code != null) 2 else 3).forEach { builder.addAction(it) }
        // Senza l'originale nessuno ci avvisa quando è superata: scade da sola
        if (hidden && code == null) builder.setTimeoutAfter(10 * 60_000L)

        val notification = builder.build()
        samsungFlag(notification)
        manager.notify(tag, 1, notification)
        return notification
    }

    // Campo nascosto di One UI. Sugli altri telefoni non esiste e si ignora.
    private fun samsungFlag(notification: Notification) {
        runCatching {
            val field = Notification::class.java.getDeclaredField("semFlags")
            field.isAccessible = true
            field.setInt(notification, field.getInt(notification) or 32768)
        }
    }

    fun cancel(context: Context, tag: String) =
        context.getSystemService(NotificationManager::class.java).cancel(tag, 1)
}
