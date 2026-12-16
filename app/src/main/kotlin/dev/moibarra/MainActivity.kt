package dev.moibarra

import android.Manifest
import android.app.Activity
import android.app.AlertDialog
import android.app.NotificationManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.text.Editable
import android.text.TextWatcher
import android.view.Gravity
import android.view.WindowInsets
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import dev.moibarra.Ui.add
import dev.moibarra.Ui.card
import dev.moibarra.Ui.column
import dev.moibarra.Ui.dp
import dev.moibarra.Ui.label
import dev.moibarra.Ui.rounded
import dev.moibarra.Ui.row
import dev.moibarra.Ui.section

private class App(val pkg: String, val name: String, val system: Boolean, loadIcon: () -> Drawable) {
    // L'icona si legge solo quando serve: con centinaia di app l'elenco resta rapido
    val icon by lazy(loadIcon)
}

class MainActivity : Activity() {
    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private var tab = 0
    private var search = ""
    private var selected: String? = null

    // Tutte le app installate, comprese quelle di sistema senza icona nel menu (meteo, servizi)
    private val apps by lazy {
        packageManager.getInstalledApplications(0)
            .filter { it.packageName != packageName }
            .map {
                App(
                    it.packageName, it.loadLabel(packageManager).toString(),
                    it.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                ) { it.loadIcon(packageManager) }
            }
            .sortedBy { it.name.lowercase() }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        store = Store(this)
        tab = savedInstanceState?.getInt("tab") ?: 0
        selected = savedInstanceState?.getString("selected")

        content = column().apply { setPadding(dp(20), dp(48), dp(20), dp(32)) }
        nav = LinearLayout(this).apply {
            background = rounded(Ui.SURFACE, 40)
            setPadding(dp(6), dp(6), dp(6), dp(6))
        }
        val root = column().apply { setBackgroundColor(Ui.BACKGROUND) }
        root.addView(ScrollView(this).apply { addView(content) }, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(32), dp(4), dp(32), dp(8)) })
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        if (savedInstanceState == null) Updater.check(this)
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putInt("tab", tab)
        outState.putString("selected", selected)
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        if (selected != null) {
            selected = null
            render()
        } else {
            @Suppress("DEPRECATION")
            super.onBackPressed()
        }
    }

    override fun onResume() {
        super.onResume()
        render()
    }

    override fun onRequestPermissionsResult(code: Int, permissions: Array<out String>, results: IntArray) =
        render()

    private fun render() {
        content.removeAllViews()
        when (tab) {
            0 -> home()
            1 -> apps.firstOrNull { it.pkg == selected }?.let(::appDetail) ?: appList()
            else -> settings()
        }
        nav.removeAllViews()
        listOf("Home", "App", "Impostazioni").forEachIndexed { index, title ->
            val item = label(title, 14f, Ui.ACCENT, bold = index == tab).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
                if (index == tab) background = rounded(Ui.RAISED, 32)
                setOnClickListener {
                    tab = index
                    selected = null
                    render()
                }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
    }

    private fun hasNotifications() = getSystemService(NotificationManager::class.java).areNotificationsEnabled()

    private fun hasListener() = Settings.Secure.getString(contentResolver, "enabled_notification_listeners")
        ?.contains("$packageName/") == true

    private fun hasPromotion() = Build.VERSION.SDK_INT >= 36 &&
        getSystemService(NotificationManager::class.java).canPostPromotedNotifications()

    private fun home() {
        content.add(label("MoiBarra+", 40f, bold = true))

        val ready = hasNotifications() && hasListener() && hasPromotion()
        val status = card().apply { setPadding(dp(20), dp(20), dp(20), dp(20)) }
        val toggle = toggle(store.enabled) { on ->
            store.enabled = on
            BarListenerService.refresh()
            render()
        }
        val title = when {
            !store.enabled -> "In pausa"
            ready -> "MoiBarra+ è attiva"
            else -> "Mancano dei permessi"
        }
        status.add(row(title, if (ready) "Tutto pronto" else "Apri Impostazioni", end = toggle))
        content.add(status, 24)

        val tiles = LinearLayout(this)
        fun tile(title: String, subtitle: String, onClick: () -> Unit) {
            val view = column().apply {
                background = rounded(Ui.SURFACE)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(22), dp(8), dp(22))
                setOnClickListener { onClick() }
            }
            view.add(label(title, 15f, Ui.ACCENT, bold = true).apply { gravity = Gravity.CENTER })
            view.add(label(subtitle, 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }, 4)
            tiles.addView(view, LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (tiles.childCount > 0) marginStart = dp(10)
            })
        }
        tile("Prova", "Now Bar") { test() }
        tile("Ferma", "la prova") { LiveUpdate.cancel(this, "test") }
        tile("App", "${apps.count { store.app(it.pkg).enabled }} attive") {
            tab = 1
            render()
        }
        content.add(tiles, 12)

        content.section("Decisioni recenti")
        val log = store.log()
        val list = card()
        if (log.isEmpty()) list.add(row("Ancora niente", "Scegli un'app e aspetta una notifica"))
        log.take(30).forEach { entry ->
            val app = apps.firstOrNull { it.pkg == entry.pkg }
            list.add(row(app?.name ?: entry.pkg, "${entry.time} · ${entry.reason}", app?.icon) {
                AlertDialog.Builder(this)
                    .setTitle(app?.name ?: entry.pkg)
                    .setMessage("${entry.title}\n\n${entry.reason}")
                    .setPositiveButton("OK", null)
                    .show()
            })
        }
        content.add(list, 12)
    }

    private fun appList() {
        content.add(label("App", 34f, bold = true))
        val field = EditText(this).apply {
            setText(search)
            hint = "Cerca"
            setSingleLine()
            setTextColor(Ui.TEXT)
            setHintTextColor(Ui.MUTED)
            background = rounded(Ui.SURFACE)
            setPadding(dp(20), dp(14), dp(20), dp(14))
        }
        content.add(field, 20)
        val list = card()
        val system = card()
        system.add(row("App di sistema", "Mostra anche quelle del telefono", end = toggle(store.showSystem) {
            store.showSystem = it
            render()
        }))
        content.add(system, 12)
        content.add(list, 12)

        fun fill() {
            list.removeAllViews()
            // Quelle già attive restano visibili anche se sono di sistema
            apps.filter { store.showSystem || !it.system || store.app(it.pkg).enabled }
                .filter { it.name.contains(search, ignoreCase = true) }
                .sortedBy { !store.app(it.pkg).enabled }
                .forEach { app ->
                    val settings = store.app(app.pkg)
                    val summary = if (!settings.enabled) "" else listOfNotNull(
                        "barra".takeIf { settings.progress },
                        "OTP".takeIf { settings.otp },
                        "in corso".takeIf { settings.ongoing },
                        "normali".takeIf { settings.normal },
                    ).joinToString(" · ")
                    val switch = toggle(settings.enabled) { on -> update(app.pkg) { it.copy(enabled = on) } }
                    list.add(row(app.name, summary, app.icon, switch) {
                        selected = app.pkg
                        render()
                    })
                }
        }
        fill()
        field.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                search = s.toString()
                fill()
            }
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) = Unit
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) = Unit
        })
    }

    private fun colorPicker(pkg: String, current: Int): LinearLayout {
        val card = card().apply { setPadding(dp(16), dp(16), dp(16), dp(16)) }
        val auto = AppColor.of(this, pkg)
        var line = LinearLayout(this)
        (listOf(0) + AppColor.choices).forEachIndexed { index, color ->
            if (index % 5 == 0) {
                line = LinearLayout(this)
                card.add(line)
            }
            val swatch = label(if (color == current) "✓" else if (color == 0) "Auto" else "", 14f, Color.WHITE, bold = true)
            swatch.gravity = Gravity.CENTER
            swatch.background = rounded(if (color == 0) auto.takeIf { it != 0 } ?: Ui.RAISED else color, 24)
            swatch.setOnClickListener {
                update(pkg) { it.copy(color = color) }
                render()
            }
            val cell = LinearLayout(this).apply { gravity = Gravity.CENTER }
            cell.addView(swatch, LinearLayout.LayoutParams(dp(48), dp(48)))
            line.addView(cell, LinearLayout.LayoutParams(0, dp(60), 1f))
        }
        return card
    }

    private fun update(pkg: String, change: (AppSettings) -> AppSettings) {
        store.save(pkg, change(store.app(pkg)))
        BarListenerService.refresh()
    }

    private fun appDetail(app: App) {
        content.add(label("‹ App", 18f, Ui.ACCENT).apply {
            setPadding(0, 0, dp(24), dp(12))
            setOnClickListener {
                selected = null
                render()
            }
        })
        content.add(label(app.name, 34f, bold = true))
        val settings = store.app(app.pkg)

        fun option(card: LinearLayout, title: String, hint: String, checked: Boolean, change: (AppSettings, Boolean) -> AppSettings) {
            card.add(row(title, hint, end = toggle(checked) { on -> update(app.pkg) { change(it, on) } }))
        }

        val main = card()
        option(main, "Attiva", "Usa la Now Bar per questa app", settings.enabled) { s, on -> s.copy(enabled = on) }
        content.add(main, 20)

        content.section("Cosa mostrare")
        val what = card()
        option(what, "Barra di avanzamento", "Download, caricamenti, backup", settings.progress) { s, on -> s.copy(progress = on) }
        option(what, "Codici OTP", "Codice di verifica con tasto Copia", settings.otp) { s, on -> s.copy(otp = on) }
        option(what, "Notifiche in corso", "Taxi, consegne, timer", settings.ongoing) { s, on -> s.copy(ongoing = on) }
        option(what, "Notifiche normali", "Meteo, messaggi, avvisi", settings.normal) { s, on -> s.copy(normal = on) }
        content.add(what, 12)

        content.section("Colore")
        content.add(colorPicker(app.pkg, settings.color), 12)

        content.section("Notifica originale")
        val original = card()
        option(original, "Nascondi l'originale", "Non funziona con quelle fisse, come download e backup", settings.hideOriginal) { s, on -> s.copy(hideOriginal = on) }
        content.add(original, 12)

        content.section("Filtri")
        val filters = card()
        filters.add(row("Parole bloccate", settings.blockedWords.ifBlank { "Nessuna" }) {
            editWords(settings.blockedWords) { value -> update(app.pkg) { it.copy(blockedWords = value) } }
        })
        content.add(filters, 12)
    }

    private fun settings() {
        content.add(label("Impostazioni", 34f, bold = true))

        content.section("Permessi")
        val permissions = card()
        fun permission(title: String, ok: Boolean, onClick: () -> Unit) {
            val mark = label(if (ok) "Concesso" else "Manca", 13f, if (ok) Ui.ACCENT else Ui.WARNING)
            permissions.add(row(title, end = mark, onClick = onClick))
        }
        permission("Notifiche", hasNotifications()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        permission("Accesso alle notifiche", hasListener()) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permission("Live Update", hasPromotion()) { openPromotionSettings() }
        permissions.add(row("Impostazioni limitate", "Se l'accesso è grigio: ⋮ → Consenti impostazioni limitate") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        content.add(permissions, 12)

        content.section("Filtri")
        val filters = card()
        filters.add(row("Parole bloccate", store.blockedWords.ifBlank { "Nessuna" }) { editWords(store.blockedWords) {
            store.blockedWords = it
            BarListenerService.refresh()
        } })
        filters.add(row("Svuota il registro") {
            store.clearLog()
            render()
        })
        content.add(filters, 12)

        content.section("Informazioni")
        val info = card()
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        info.add(row("Versione $version", packageName))
        info.add(row("Cerca aggiornamenti") { Updater.check(this, manual = true) })
        content.add(info, 12)
    }

    private fun openPromotionSettings() {
        val intent = Intent("android.settings.APP_NOTIFICATION_PROMOTION_SETTINGS")
            .putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
        // Su alcune One UI questa schermata non esiste
        runCatching { startActivity(intent) }.onFailure {
            startActivity(
                Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS).putExtra(Settings.EXTRA_APP_PACKAGE, packageName)
            )
        }
    }

    private fun toggle(checked: Boolean, onChange: (Boolean) -> Unit) = Switch(this).apply {
        isChecked = checked
        val states = arrayOf(intArrayOf(android.R.attr.state_checked), intArrayOf())
        thumbTintList = ColorStateList(states, intArrayOf(Ui.ACCENT, Ui.MUTED))
        trackTintList = ColorStateList(states, intArrayOf(Ui.ACCENT, Ui.MUTED))
        setOnCheckedChangeListener { _, on -> onChange(on) }
    }

    private fun editWords(current: String, save: (String) -> Unit) {
        val input = EditText(this).apply {
            setText(current)
            hint = "backup, sincronizzazione"
        }
        AlertDialog.Builder(this)
            .setTitle("Parole bloccate (separate da virgola)")
            .setView(input)
            .setPositiveButton("Salva") { _, _ ->
                save(input.text.toString())
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun test() {
        if (!hasNotifications()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        val notification = LiveUpdate.post(this, "test", "Prova MoiBarra+", "Consegna simulata", 40)
        val promotable = Build.VERSION.SDK_INT >= 36 && notification.hasPromotableCharacteristics()
        AlertDialog.Builder(this)
            .setMessage(
                "Notifica valida: $promotable\n" +
                    "Permesso Live Update: ${hasPromotion()}\n" +
                    "Pacchetto: $packageName\n\n" +
                    "Blocca lo schermo e guarda la Now Bar."
            )
            .setPositiveButton("OK", null)
            .show()
    }
}
