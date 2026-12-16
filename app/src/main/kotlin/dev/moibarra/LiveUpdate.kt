package dev.moibarra

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.graphics.drawable.Icon
import android.os.Build
import android.os.Bundle
import android.os.SystemClock
import android.widget.RemoteViews

// Costruisce la notifica "Live Update" di Android 16 con in più i dati per la Now Bar Samsung.
object LiveUpdate {
    private const val CHANNEL = "live"
    private var channelReady = false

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
        appPackage: String? = null,
        actions: List<Notification.Action> = emptyList(),
        hidden: Boolean = false,
        color: Int = 0,
        full: String = text,
        // Timer e cronometro: l'istante di riferimento dell'originale, e se conta alla rovescia
        timer: Long? = null,
        countDown: Boolean = false,
        shortText: String? = null,
        minutes: Int = 0,
        hideOnLock: Boolean = false,
        // Icona che prende il posto di quella dell'app, per esempio le condizioni del meteo
        glyph: Icon? = null,
        // Appena copiato da solo: per qualche secondo lo dice al posto del codice
        copied: Boolean = false,
    ): Notification {
        val background = neverBlack(color)
        val manager = context.getSystemService(NotificationManager::class.java)
        if (!channelReady) {
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL, "Now Bar", NotificationManager.IMPORTANCE_DEFAULT).apply {
                    setSound(null, null)
                    enableVibration(false)
                }
            )
            channelReady = true
        }

        // Nella Now Bar si deve capire subito di che app si tratta
        val heading = if (appName == null || title.startsWith(appName)) title else "$appName · $title"
        val appIcon = glyph ?: appPackage?.let { AppIcon.of(context, it) }
        // Foto del contatto con l'icona dell'app nell'angolo, oppure solo l'icona dell'app
        val picture = glyph ?: appPackage?.let { AppIcon.badged(context, it, largeIcon) } ?: largeIcon

        // Solo variante Samsung: senza "Live Update" One UI legge la nostra icona per la pillola
        val classic = context.packageName == "com.kakao.taxi" && Store(context).sourceChipIcon

        val short = if (copied) "Copiato" else code ?: shortText ?: percent?.let { "$it%" } ?: title.take(12)
        val extras = Bundle().apply {
            // equivale a setRequestPromotedOngoing(true)
            putBoolean("android.requestPromotedOngoing", !classic)
            // campi proprietari Samsung per chip e Now Bar
            putInt("android.ongoingActivityNoti.style", 1)
            putString("android.ongoingActivityNoti.primaryInfo", heading)
            putString("android.ongoingActivityNoti.secondaryInfo", full)
            putString("android.ongoingActivityNoti.nowbarPrimaryInfo", heading)
            if (appIcon != null) {
                putParcelable("android.ongoingActivityNoti.chipIcon", appIcon)
                putParcelable("android.ongoingActivityNoti.nowbarIcon", appIcon)
            }
            // L'immagine a destra nella card aperta
            if (picture != null) putParcelable("android.ongoingActivityNoti.secondIcon", picture)
            if (percent != null) {
                putInt("android.ongoingActivityNoti.progress", percent)
                putInt("android.ongoingActivityNoti.progressMax", 100)
            }
            putString("android.ongoingActivityNoti.nowbarSecondaryInfo", text.ifBlank { short })
        }

        extras.putInt("android.ongoingActivityNoti.chipBgColor", background)
        extras.putInt("android.ongoingActivityNoti.bgColor", background)

        val builder = Notification.Builder(context, CHANNEL)
            // Quando One UI tratta la copia come Live Update usa questa al posto di chipIcon
            .setSmallIcon(
                glyph ?: appPackage?.let { AppIcon.resource(context, it) }
                    ?: appIcon ?: smallIcon ?: Icon.createWithResource(context, R.drawable.ic_bar)
            )
            .setSubText(appName)
            .setColor(background)
            .setContentTitle(title)
            .setContentText(text)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .setLargeIcon(picture)
            .setCategory(Notification.CATEGORY_NAVIGATION)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .addExtras(extras)

        if (percent == null) builder.setStyle(Notification.BigTextStyle().bigText(full))

        if (timer != null) {
            builder.setWhen(timer)
                .setShowWhen(true)
                .setUsesChronometer(true)
                .setChronometerCountDown(countDown)
            val view = RemoteViews(context.packageName, R.layout.chrono).apply {
                // Chronometer conta dall'accensione del telefono, la notifica in orario normale
                val base = SystemClock.elapsedRealtime() + (timer - System.currentTimeMillis())
                setChronometer(R.id.chrono, base, null, true)
                setChronometerCountDown(R.id.chrono, countDown)
            }
            // 2 = al posto della seconda riga
            builder.addExtras(Bundle().apply {
                putParcelable("android.ongoingActivityNoti.chronometerRemoteView", view)
                putString("android.ongoingActivityNoti.chronometerRemoteViewTag", "chrono")
                putInt("android.ongoingActivityNoti.chronometerRemoteViewPosition", 2)
                putInt("android.ongoingActivityNoti.nowbarChronometerPosition", 2)
            })
        }

        if (Build.VERSION.SDK_INT >= 36) {
            // Con il timer il chip deve mostrare il tempo, non un testo fisso
            if (timer == null) builder.setShortCriticalText(short)
            if (percent != null) {
                builder.setStyle(
                    Notification.ProgressStyle()
                        .addProgressSegment(Notification.ProgressStyle.Segment(100))
                        .setProgress(percent)
                )
            }
        }

        if (classic) {
            // Un formato a righe non può diventare Live Update: la barra di avanzamento resta quella semplice
            val lines = Notification.InboxStyle()
            full.split("\n").forEach { lines.addLine(it) }
            builder.setStyle(lines)
            if (percent != null) builder.setProgress(100, percent, false)
            if (timer == null) {
                builder.addExtras(Bundle().apply {
                    putString("android.ongoingActivityNoti.chipExpandedText", short)
                    // Pillola disegnata da noi: One UI non può sostituire l'icona
                    if (appIcon != null) {
                        val chip = RemoteViews(context.packageName, R.layout.chip)
                        chip.setImageViewIcon(R.id.icon, appIcon)
                        chip.setTextViewText(R.id.text, short)
                        putParcelable("android.ongoingActivityNoti.chipExpandedView", chip)
                    }
                })
            }
        }

        if (code != null) {
            val copy = PendingIntent.getBroadcast(
                context, tag.hashCode(),
                Intent(context, CopyReceiver::class.java).putExtra("code", code).putExtra("tag", tag),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            builder.addAction(
                Notification.Action.Builder(Icon.createWithResource(context, R.drawable.ic_bar), "Copia $code", copy).build()
            )
            // Toccando la card si copia e basta, invece di aprire l'app
            builder.setContentIntent(copy)
            builder.setTimeoutAfter(3 * 60_000L)
        }

        // Android mostra al massimo 3 tasti. I suggerimenti automatici non sono tasti dell'app.
        val original = actions.filterNot { it.isContextual }.take(if (code != null) 2 else 3)
        original.forEachIndexed { index, action ->
            builder.addAction(ReplyActivity.wrap(context, "$tag#$index", heading, action))
        }
        // Senza questi campi la card di One UI non disegna nessun tasto (1 = tasti con scritta)
        if (code != null || original.isNotEmpty()) {
            builder.addExtras(Bundle().apply {
                putInt("android.ongoingActivityNoti.actionType", 1)
                putInt("android.ongoingActivityNoti.actionPrimarySet", 0)
            })
        }
        // Senza l'originale nessuno ci avvisa quando è superata: scade da sola
        if (hidden && code == null) builder.setTimeoutAfter(10 * 60_000L)

        // Come LiveBridge: la notifica non compare proprio sulla schermata di blocco
        if (hideOnLock) builder.setVisibility(Notification.VISIBILITY_SECRET)

        // Con un codice OTP, pillola e Now Bar mostrano il codice e non il titolo o il messaggio
        if (code != null) {
            builder.setContentTitle(code)
            builder.addExtras(Bundle().apply {
                putString("android.ongoingActivityNoti.primaryInfo", code)
                putString("android.ongoingActivityNoti.nowbarPrimaryInfo", code)
                putString("android.ongoingActivityNoti.nowbarSecondaryInfo", if (copied) "Copiato" else appName ?: title)
                putString("android.ongoingActivityNoti.chipExpandedText", short)
            })
        }

        // La durata scelta per l'app prevale su quelle automatiche; riparte a ogni aggiornamento
        if (minutes > 0) builder.setTimeoutAfter(minutes * 60_000L)

        val notification = builder.build()
        samsungFlag(notification)
        manager.notify(tag, 1, notification)
        return notification
    }

    // Lo sfondo non è mai nero: senza colore si usa quello di MoiBarra+, i colori scuri si schiariscono
    private fun neverBlack(color: Int): Int {
        if (color == 0) return 0xFF00897B.toInt()
        val hsv = FloatArray(3)
        Color.colorToHSV(color, hsv)
        hsv[2] = hsv[2].coerceAtLeast(0.45f)
        return Color.HSVToColor(hsv)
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
