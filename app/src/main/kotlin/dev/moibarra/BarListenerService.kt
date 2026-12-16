package dev.moibarra

import android.app.Notification
import android.app.NotificationManager
import android.os.Bundle
import android.os.Parcelable
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BarListenerService : NotificationListenerService() {

    companion object {
        private var connected: BarListenerService? = null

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
        )

        val decision = decide(source, settings, store.blockedWords)
        store.addLog(sbn.packageName, source.title, decision.reason)
        if (!decision.show) return LiveUpdate.cancel(this, sbn.key)

        // Le notifiche fisse (download, backup) Android non permette di toglierle
        val hide = settings.hideOriginal && sbn.isClearable
        val appName = runCatching {
            packageManager.getApplicationLabel(packageManager.getApplicationInfo(sbn.packageName, 0)).toString()
        }.getOrNull()

        LiveUpdate.post(
            this, sbn.key, source.title, source.text, decision.percent,
            open = n.contentIntent, largeIcon = n.getLargeIcon(), code = decision.code,
            smallIcon = n.smallIcon, appName = appName, appPackage = sbn.packageName,
            actions = n.actions?.toList().orEmpty(), hidden = hide,
            color = settings.color.takeIf { it != 0 } ?: AppColor.of(this, sbn.packageName),
            full = fullText(extras, source.text),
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
