package dev.moibarra

import android.app.Notification
import android.app.NotificationManager
import android.graphics.drawable.Icon
import android.os.Bundle
import android.os.Handler
import android.os.Parcelable
import android.os.SystemClock
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import android.widget.Toast

private val MAPS = setOf("com.google.android.apps.maps", "com.waze")
private val WEATHER = setOf(
    "com.google.android.googlequicksearchbox", "com.sec.android.daemonapp",
    "com.accuweather.android", "com.weather.Weather",
)

class BarListenerService : NotificationListenerService() {

    companion object {
        private var connected: BarListenerService? = null

        // Per non ricopiare lo stesso codice a ogni aggiornamento della notifica
        private var lastCopied: String? = null

        // Codici già usati: se l'app aggiorna la notifica, la card non ricompare
        private val usedCodes = mutableSetOf<String>()

        fun used(key: String, code: String) {
            usedCodes.add("$key:$code")
        }

        // Copie pubblicate: cosa contengono e quando sono state disegnate
        private class Posted(val content: Int, val progress: Int?, val at: Long)
        private val posted = HashMap<String, Posted>()
        private val appNames = HashMap<String, String>()
        private val copiedUntil = HashMap<String, Long>()

        // Originali tolti da noi: la loro rimozione non deve togliere la copia
        private val hidden = mutableSetOf<String>()

        // Chiamata dalla schermata quando cambi un'impostazione
        fun refresh() {
            connected?.sync()
        }
    }

    override fun onListenerConnected() {
        connected = this
        sync()
    }

    override fun onListenerDisconnected() {
        connected = null
    }

    // Riparte pulito: toglie le copie rimaste appese e rilegge quelle attive
    private fun sync() {
        getSystemService(NotificationManager::class.java).activeNotifications
            .filter { it.tag != null && it.tag != "test" }
            .forEach { LiveUpdate.cancel(this, it.tag) }
        posted.clear()
        activeNotifications?.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        if (sbn.packageName == packageName) return
        if (reason == REASON_LISTENER_CANCEL && hidden.remove(sbn.key)) return
        drop(sbn.key)
    }

    // Si chiama il sistema solo se una copia c'è davvero
    private fun drop(key: String) {
        if (posted.remove(key) != null) LiveUpdate.cancel(this, key)
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val store = Store(this)
        val settings = store.app(sbn.packageName)
        // Le app non scelte non vengono né lette né registrate
        if (!store.enabled || !settings.enabled) return drop(sbn.key)

        val n = sbn.notification
        val extras = n.extras
        fun string(key: String) = extras.getCharSequence(key)?.toString().orEmpty()
        val ranking = Ranking()
        val channel = if (currentRanking.getRanking(sbn.key, ranking)) ranking.channel else null
        store.addChannel(sbn.packageName, n.channelId.orEmpty(), channel?.name?.toString() ?: n.channelId.orEmpty())

        val source = Source(
            title = string(Notification.EXTRA_TITLE),
            text = string(Notification.EXTRA_BIG_TEXT).ifBlank { string(Notification.EXTRA_TEXT) },
            progress = extras.getInt(Notification.EXTRA_PROGRESS),
            progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX),
            indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),
            ongoing = sbn.isOngoing,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
            call = n.category == Notification.CATEGORY_CALL,
            channel = n.channelId.orEmpty(),
            navigation = n.category == Notification.CATEGORY_NAVIGATION || sbn.packageName in MAPS,
            weatherApp = sbn.packageName in WEATHER,
        )

        val decision = decide(source, settings, store.blockedWords)
        store.addLog(sbn.packageName, source.title, decision.reason)
        if (!decision.show) return drop(sbn.key)
        if ("${sbn.key}:${decision.code}" in usedCodes) return

        // Condizioni non riconosciute: resta l'immagine della notifica originale
        val glyph = decision.sky?.let { Icon.createWithResource(this, skyIcon(it)) }
            ?: n.getLargeIcon().takeIf { decision.reason.startsWith("meteo") }
        val weather = decision.reason.startsWith("meteo")

        // Le notifiche fisse (download, backup) Android non permette di toglierle
        val hide = settings.hideOriginal && sbn.isClearable && !decision.reason.startsWith("meteo")
        val appName = appNames[sbn.packageName] ?: runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrNull()?.also { appNames[sbn.packageName] = it }

        if (settings.autoCopy && decision.code != null && decision.code != lastCopied) {
            lastCopied = decision.code
            CopyReceiver.copy(this, decision.code)
            Toast.makeText(this, "Codice copiato", Toast.LENGTH_SHORT).show()
            copiedUntil[sbn.key] = SystemClock.elapsedRealtime() + 3_000
            // Finita la conferma, la card torna a mostrare il codice
            Handler(mainLooper).postDelayed({ if (sbn.key in posted) handle(sbn) }, 3_100)
        }

        // Cosa usare come titolo e testo, a scelta per ogni app
        val title = when (settings.titleFrom) {
            1 -> appName ?: source.title
            2 -> source.text.ifBlank { source.title }
            else -> source.title
        }
        val text = when (settings.textFrom) {
            1 -> source.title
            2 -> ""
            else -> source.text
        }

        val full = if (settings.textFrom == 0) fullText(extras, source.text) else text
        val timer = n.`when`.takeIf { extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) }

        // Ridisegnare è il lavoro più costoso: si salta se non cambia niente.
        // Durante un download, a percentuale ferma, al massimo una volta al secondo.
        val copied = (copiedUntil[sbn.key] ?: 0) > SystemClock.elapsedRealtime()
        val buttons = n.actions?.map { "${it.title}${it.actionIntent.hashCode()}" }
        val content = listOf(
            title, text, full, decision.percent, decision.short, decision.code, decision.sky,
            timer, settings, buttons, n.contentIntent, copied,
        ).hashCode()
        val last = posted[sbn.key]
        val now = SystemClock.elapsedRealtime()
        val unchanged = last != null &&
            ((last.content == content && now - last.at < 30_000) ||
                (decision.percent != null && last.progress == decision.percent && now - last.at < 1_000))

        if (!unchanged) LiveUpdate.post(
            this, sbn.key, title, text, decision.percent, shortText = decision.short,
            // Il meteo resta finché c'è la notifica originale
            minutes = if (weather) 0 else settings.minutes, glyph = glyph,
            hideOnLock = settings.hideOnLock,
            open = n.contentIntent, largeIcon = n.getLargeIcon(), code = decision.code,
            smallIcon = n.smallIcon, appName = appName, appPackage = sbn.packageName,
            actions = n.actions?.toList().orEmpty(), hidden = hide,
            color = settings.color.takeIf { it != 0 } ?: AppColor.of(this, sbn.packageName),
            full = full, timer = timer, copied = copied,
            countDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
        )
        if (!unchanged) posted[sbn.key] = Posted(content, decision.percent, now)
        if (hide) {
            hidden.add(sbn.key)
            cancelNotification(sbn.key)
        }
    }

    private fun skyIcon(sky: Sky) = when (sky) {
        Sky.STORM -> R.drawable.w_storm
        Sky.SNOW -> R.drawable.w_snow
        Sky.RAIN -> R.drawable.w_rain
        Sky.FOG -> R.drawable.w_fog
        Sky.PARTLY -> R.drawable.w_partly
        Sky.CLOUDY -> R.drawable.w_cloudy
        Sky.SUN -> R.drawable.w_sun
        Sky.NIGHT -> R.drawable.w_night
    }

    // Chat con più messaggi o elenco di righe: si riportano come nella notifica originale
    private fun fullText(extras: Bundle, fallback: String): String {
        val messages = extras.getParcelableArray(Notification.EXTRA_MESSAGES, Parcelable::class.java)
        val lines = if (messages != null && messages.size > 1) {
            Notification.MessagingStyle.Message.getMessagesFromBundleArray(messages).takeLast(5).map {
                val sender = it.senderPerson?.name
                if (sender == null) "${it.text}" else "$sender: ${it.text}"
            }
        } else {
            extras.getCharSequenceArray(Notification.EXTRA_TEXT_LINES)?.map { it.toString() }.orEmpty().takeLast(5)
        }
        return lines.joinToString("\n").ifBlank { fallback }
    }
}
