package dev.moibarra

import android.app.Notification
import android.app.NotificationManager
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

private val MAPS = setOf("com.google.android.apps.maps", "com.waze")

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

        // Originali tolti da noi: la loro rimozione non deve togliere la copia
        private val hidden = mutableSetOf<String>()

        // Chiamata dalla schermata quando cambi un'impostazione
        fun refresh() {
            connected?.sync()
        }
    }

    override fun onListenerConnected() {
        connected = this
        KeepAliveService.apply(this)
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
        activeNotifications?.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification, rankingMap: RankingMap, reason: Int) {
        if (sbn.packageName == packageName) return
        if (reason == REASON_LISTENER_CANCEL && hidden.remove(sbn.key)) return
        LiveUpdate.cancel(this, sbn.key)
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val store = Store(this)
        val settings = store.app(sbn.packageName)
        // Le app non scelte non vengono né lette né registrate
        if (!store.enabled || !settings.enabled) return LiveUpdate.cancel(this, sbn.key)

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
        )

        val decision = decide(source, settings, store.blockedWords)
        store.addLog(sbn.packageName, source.title, decision.reason)
        if (!decision.show) return LiveUpdate.cancel(this, sbn.key)
        if ("${sbn.key}:${decision.code}" in usedCodes) return

        // Le notifiche fisse (download, backup) Android non permette di toglierle
        val hide = settings.hideOriginal && sbn.isClearable
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrNull()

        if (settings.autoCopy && decision.code != null && decision.code != lastCopied) {
            lastCopied = decision.code
            CopyReceiver.copy(this, decision.code)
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

        LiveUpdate.post(
            this, sbn.key, title, text, decision.percent, shortText = decision.short,
            open = n.contentIntent, largeIcon = n.getLargeIcon(), code = decision.code,
            smallIcon = n.smallIcon, appName = appName, appPackage = sbn.packageName,
            actions = n.actions?.toList().orEmpty(), hidden = hide,
            color = settings.color.takeIf { it != 0 } ?: AppColor.of(this, sbn.packageName),
            full = if (settings.textFrom == 0) fullText(extras, source.text) else text,
            timer = n.`when`.takeIf { extras.getBoolean(Notification.EXTRA_SHOW_CHRONOMETER) },
            countDown = extras.getBoolean(Notification.EXTRA_CHRONOMETER_COUNT_DOWN),
        )
        if (hide) {
            hidden.add(sbn.key)
            cancelNotification(sbn.key)
        }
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
