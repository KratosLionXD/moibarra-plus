package dev.moibarra

import android.app.Notification
import android.app.NotificationManager
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification

class BarListenerService : NotificationListenerService() {

    override fun onListenerConnected() {
        // Riparte pulito: toglie le copie rimaste appese e rilegge quelle attive
        val manager = getSystemService(NotificationManager::class.java)
        manager.activeNotifications.filter { it.tag != null }.forEach { LiveUpdate.cancel(this, it.tag) }
        activeNotifications?.forEach(::handle)
    }

    override fun onNotificationPosted(sbn: StatusBarNotification) = handle(sbn)

    override fun onNotificationRemoved(sbn: StatusBarNotification) {
        if (sbn.packageName != packageName) LiveUpdate.cancel(this, sbn.key)
    }

    private fun handle(sbn: StatusBarNotification) {
        if (sbn.packageName == packageName) return
        val store = Store(this)
        val mode = store.mode(sbn.packageName)
        // Le app non scelte non vengono né lette né registrate
        if (mode == Mode.OFF) return LiveUpdate.cancel(this, sbn.key)

        val n = sbn.notification
        val extras = n.extras
        val source = Source(
            title = extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
            text = extras.getCharSequence(Notification.EXTRA_TEXT)?.toString().orEmpty(),
            progress = extras.getInt(Notification.EXTRA_PROGRESS),
            progressMax = extras.getInt(Notification.EXTRA_PROGRESS_MAX),
            indeterminate = extras.getBoolean(Notification.EXTRA_PROGRESS_INDETERMINATE),
            ongoing = sbn.isOngoing,
            groupSummary = n.flags and Notification.FLAG_GROUP_SUMMARY != 0,
            media = extras.containsKey(Notification.EXTRA_MEDIA_SESSION),
            call = n.category == Notification.CATEGORY_CALL,
        )

        val decision = decide(source, mode, store.blockedList())
        store.addLog(sbn.packageName, source.title, decision.reason)
        if (!decision.show) return LiveUpdate.cancel(this, sbn.key)

        LiveUpdate.post(
            this, sbn.key, source.title, source.text, decision.percent,
            open = n.contentIntent, largeIcon = n.getLargeIcon(),
        )
    }
}
