package dev.moibarra

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)

        val column = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(48, 48, 48, 48)
        }
        status = TextView(this).apply { textSize = 16f }
        column.addView(status)

        fun button(label: String, onClick: () -> Unit) = column.addView(Button(this).apply {
            text = label
            isAllCaps = false
            setOnClickListener { onClick() }
        })

        button("1. Consenti le notifiche") {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        button("2. Accesso alle notifiche") {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        button("Se è grigio: impostazioni app → ⋮ → Consenti impostazioni limitate") {
            startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName"))
            )
        }
        button("3. Permesso Live Update") {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_PROMOTION_SETTINGS)
                    .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
        button("Scegli le app") { chooseApp() }
        button("Parole bloccate") { editBlockedWords() }
        button("Prova la Now Bar") { test() }
        button("Rimuovi la prova") { LiveUpdate.cancel(this, "test") }
        button("Registro decisioni") { showLog() }

        setContentView(ScrollView(this).apply {
            fitsSystemWindows = true
            addView(column)
        })
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) =
        refresh()

    private fun refresh() {
        val manager = getSystemService(NotificationManager::class.java)
        val listening = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
            ?.contains("$packageName/") == true
        fun mark(ok: Boolean) = if (ok) "✅" else "❌"
        status.text = "${mark(manager.areNotificationsEnabled())} Notifiche\n" +
            "${mark(listening)} Accesso alle notifiche\n" +
            "${mark(manager.canPostPromotedNotifications())} Live Update"
    }

    private fun chooseApp() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        val apps = packageManager.queryIntentActivities(launcher, 0)
            .map { it.activityInfo.packageName to it.loadLabel(packageManager).toString() }
            .filter { it.first != packageName }
            .distinctBy { it.first }
            .sortedWith(compareBy({ store.mode(it.first) == Mode.OFF }, { it.second.lowercase() }))
        val names = mapOf(Mode.OFF to "", Mode.PROGRESS to "  [solo barra]", Mode.ONGOING to "  [in corso]")
        val labels = apps.map { it.second + names[store.mode(it.first)] }.toTypedArray()

        AlertDialog.Builder(this)
            .setTitle("App")
            .setItems(labels) { _, index -> chooseMode(apps[index].first, apps[index].second) }
            .setNegativeButton("Chiudi", null)
            .show()
    }

    private fun chooseMode(pkg: String, label: String) {
        val options = arrayOf("Spenta", "Solo con barra di avanzamento", "Anche ogni notifica in corso")
        AlertDialog.Builder(this)
            .setTitle(label)
            .setSingleChoiceItems(options, store.mode(pkg).ordinal) { dialog, index ->
                store.setMode(pkg, Mode.entries[index])
                dialog.dismiss()
                chooseApp()
            }
            .show()
    }

    private fun editBlockedWords() {
        val input = EditText(this).apply {
            setText(store.blockedWords)
            hint = "backup, sincronizzazione"
        }
        AlertDialog.Builder(this)
            .setTitle("Parole bloccate (separate da virgola)")
            .setView(input)
            .setPositiveButton("Salva") { _, _ -> store.blockedWords = input.text.toString() }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun test() {
        val notification = LiveUpdate.post(this, "test", "Prova MoiBarra+", "Consegna simulata", 40)
        val manager = getSystemService(NotificationManager::class.java)
        AlertDialog.Builder(this)
            .setMessage(
                "Notifica valida come Live Update: ${notification.hasPromotableCharacteristics()}\n" +
                    "Permesso Live Update: ${manager.canPostPromotedNotifications()}\n\n" +
                    "Blocca lo schermo e guarda la Now Bar."
            )
            .setPositiveButton("OK", null)
            .show()
    }

    private fun showLog() {
        AlertDialog.Builder(this)
            .setTitle("Registro")
            .setMessage(store.log().ifEmpty { "Ancora niente." })
            .setPositiveButton("OK", null)
            .setNegativeButton("Svuota") { _, _ -> store.clearLog() }
            .show()
    }
}
