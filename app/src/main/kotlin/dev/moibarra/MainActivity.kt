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
import android.os.PowerManager
import android.provider.Settings
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.WindowInsets
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.Switch
import android.widget.Toast
import kotlin.concurrent.thread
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
    private companion object {
        const val SAVE = 10
        const val LOAD = 11
    }

    private lateinit var store: Store
    private lateinit var content: LinearLayout
    private lateinit var nav: LinearLayout
    private var tab = 0
    private var search = ""
    private var selected: String? = null
    private lateinit var frame: FrameLayout
    private lateinit var scroll: ScrollView
    private var listPosition = 0
    private var animateNav = false

    // Tutte le app installate, comprese quelle di sistema senza icona nel menu (meteo, servizi).
    // Leggerle richiede tempo: si fa in un altro thread per non bloccare le animazioni.
    private var apps = emptyList<App>()
    private var listGeneration = 0

    private fun loadApps() = thread {
        val loaded = packageManager.getInstalledApplications(0)
            .filter { it.packageName != packageName }
            .map {
                App(
                    it.packageName, it.loadLabel(packageManager).toString(),
                    it.flags and ApplicationInfo.FLAG_SYSTEM != 0,
                ) { it.loadIcon(packageManager) }
            }
            .sortedBy { it.name.lowercase() }
        runOnUiThread {
            apps = loaded
            render()
        }
        // Le icone si preparano dopo, così l'elenco le trova pronte
        loaded.sortedBy { it.system }.forEach { it.icon }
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
        scroll = ScrollView(this).apply { addView(content) }
        frame = FrameLayout(this).apply { addView(scroll) }
        root.addView(frame, LinearLayout.LayoutParams(-1, 0, 1f))
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { setMargins(dp(32), dp(4), dp(32), dp(8)) })
        root.setOnApplyWindowInsetsListener { view, insets ->
            val bars = insets.getInsets(WindowInsets.Type.systemBars() or WindowInsets.Type.ime())
            view.setPadding(bars.left, bars.top, bars.right, bars.bottom)
            insets
        }
        setContentView(root)
        loadApps()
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
            go(tab, null)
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

    // Cambia schermata con l'animazione adatta: tra schede, apertura o chiusura di un dettaglio
    private fun go(newTab: Int, newSelected: String?) {
        if (newTab == tab && newSelected == selected) return
        val kind = when {
            newTab != tab -> Motion.Kind.TAB
            newSelected != null -> Motion.Kind.OPEN
            else -> Motion.Kind.CLOSE
        }
        val dir = if (newTab >= tab) 1 else -1
        val from = scroll.scrollY
        Motion.change(frame, scroll, kind, dir) {
            tab = newTab
            selected = newSelected
            animateNav = kind == Motion.Kind.TAB
            render()
            // Tornando indietro si ritrova il punto dell'elenco dove si era
            val to = if (kind == Motion.Kind.CLOSE) listPosition else 0
            if (kind == Motion.Kind.OPEN) listPosition = from
            scroll.post { scroll.scrollTo(0, to) }
        }
    }

    private fun render() {
        content.removeAllViews()
        when (tab) {
            0 -> home()
            1 -> apps.firstOrNull { it.pkg == selected }?.let { appDetail(it.pkg, it.name) } ?: appList()
            else -> if (selected == Store.DEFAULTS) appDetail(Store.DEFAULTS, "Predefinite") else settings()
        }
        nav.removeAllViews()
        listOf("Home", "App", "Impostazioni").forEachIndexed { index, title ->
            val item = label(title, 14f, Ui.ACCENT, bold = index == tab).apply {
                gravity = Gravity.CENTER
                setPadding(0, dp(14), 0, dp(14))
                if (index == tab) background = rounded(Ui.RAISED, 32)
                setOnClickListener {
                    go(index, null)
                }
            }
            if (index == tab) Motion.select(item, animateNav)
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        animateNav = false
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
            !store.enabled -> "Servizio in pausa"
            ready -> "Servizio attivo"
            else -> "Permessi mancanti"
        }
        status.add(row(title, if (ready) "Configurazione completata" else "Verifica in Impostazioni", end = toggle))
        content.add(status, 24)

        val tiles = LinearLayout(this)
        fun tile(title: String, subtitle: String, onClick: () -> Unit) {
            val view = column().apply {
                background = rounded(Ui.SURFACE)
                gravity = Gravity.CENTER
                setPadding(dp(8), dp(22), dp(8), dp(22))
                setOnClickListener { onClick() }
            }
            Motion.pressable(view)
            view.add(label(title, 15f, Ui.ACCENT, bold = true).apply { gravity = Gravity.CENTER })
            view.add(label(subtitle, 12f, Ui.MUTED).apply { gravity = Gravity.CENTER }, 4)
            tiles.addView(view, LinearLayout.LayoutParams(0, -1, 1f).apply {
                if (tiles.childCount > 0) marginStart = dp(10)
            })
        }
        tile("Test", "Now Bar") { test() }
        tile("Interrompi", "il test") { LiveUpdate.cancel(this, "test") }
        tile("App", "${apps.count { store.app(it.pkg).enabled }} abilitate") {
            go(1, null)
        }
        content.add(tiles, 12)

        content.section("Registro eventi")
        val log = store.log()
        val list = card()
        if (log.isEmpty()) list.add(row("Nessun evento", "Abilita un'app per registrare gli eventi"))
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
        system.add(row("App di sistema", "Includi i pacchetti di sistema", end = toggle(store.showSystem) {
            store.showSystem = it
            render()
        }))
        content.add(system, 12)
        content.add(list, 12)

        fun fill() {
            list.removeAllViews()
            val generation = ++listGeneration
            if (apps.isEmpty()) list.add(row("Lettura delle app…"))
            // Quelle già attive restano visibili anche se sono di sistema
            val rows = apps
                .filter { it.name.contains(search, ignoreCase = true) }
                .map { it to store.app(it.pkg) }
                .filter { (app, settings) -> store.showSystem || !app.system || settings.enabled }
                .sortedBy { (_, settings) -> !settings.enabled }
            fun addRows(from: Int, to: Int) = rows.subList(from, minOf(to, rows.size))
                .forEach { (app, settings) ->
                    val summary = if (!settings.enabled) "" else listOfNotNull(
                        "barra".takeIf { settings.progress },
                        "OTP".takeIf { settings.otp },
                        "in corso".takeIf { settings.ongoing },
                        "normali".takeIf { settings.normal },
                        "consegne".takeIf { settings.delivery },
                        "navigazione".takeIf { settings.navigation },
                        "meteo".takeIf { settings.weather },
                    ).joinToString(" · ")
                    val switch = toggle(settings.enabled) { on -> update(app.pkg) { it.copy(enabled = on) } }
                    list.add(row(app.name, summary, app.icon, switch) {
                        go(tab, app.pkg)
                    })
                }

            // Subito le righe visibili (e quelle fino al punto in cui si era), il resto a pezzi
            // dopo l'animazione
            var done = 14 + maxOf(listPosition, scroll.scrollY) / dp(60)
            addRows(0, done)
            fun more() {
                if (generation != listGeneration || done >= rows.size) return
                addRows(done, done + 20)
                done += 20
                list.postDelayed({ more() }, 16)
            }
            list.postDelayed({ more() }, 380)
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

    // pkg "*" = le impostazioni predefinite, valide per le app che non hai ancora toccato
    private fun appDetail(pkg: String, name: String) {
        val defaults = pkg == Store.DEFAULTS
        content.add(label(if (defaults) "‹ Impostazioni" else "‹ App", 18f, Ui.ACCENT).apply {
            setPadding(0, 0, dp(24), dp(12))
            setOnClickListener {
                go(tab, null)
            }
        })
        content.add(label(name, 34f, bold = true))
        val settings = store.app(pkg)

        fun option(card: LinearLayout, title: String, hint: String, checked: Boolean, change: (AppSettings, Boolean) -> AppSettings) {
            card.add(row(title, hint, end = toggle(checked) { on -> update(pkg) { change(it, on) } }))
        }

        if (defaults) {
            content.add(label("Applicate alle app non configurate", 13f, Ui.MUTED), 8)
        } else {
            val main = card()
            option(main, "Abilitata", "Inoltra le notifiche alla Now Bar", settings.enabled) { s, on -> s.copy(enabled = on) }
            content.add(main, 20)
        }

        content.section("Tipi di contenuto")
        val what = card()
        option(what, "Barra di avanzamento", "Download, upload, backup", settings.progress) { s, on -> s.copy(progress = on) }
        what.add(row("Codici OTP", "Rilevamento dei codici di verifica", end = toggle(settings.otp) { on ->
            update(pkg) { it.copy(otp = on) }
            // La copia automatica compare o sparisce insieme a questo interruttore
            content.post { render() }
        }))
        if (settings.otp) {
            option(what, "Copia automatica del codice", "Copia negli appunti alla ricezione", settings.autoCopy) { s, on -> s.copy(autoCopy = on) }
        }
        option(what, "Consegne e trasporti", "Stato dell'ordine e tempo stimato", settings.delivery) { s, on -> s.copy(delivery = on) }
        option(what, "Meteo", "Temperatura e condizioni nella barra di stato", settings.weather) { s, on -> s.copy(weather = on) }
        option(what, "Navigazione", "Indicazioni e distanza da Maps e Waze", settings.navigation) { s, on -> s.copy(navigation = on) }
        option(what, "Notifiche persistenti", "Timer e attività in corso", settings.ongoing) { s, on -> s.copy(ongoing = on) }
        option(what, "Notifiche standard", "Messaggi, meteo, avvisi", settings.normal) { s, on -> s.copy(normal = on) }
        content.add(what, 12)

        content.section("Durata")
        val times = listOf(0, 1, 3, 5, 10, 30)
        fun name(minutes: Int) = when (minutes) {
            0 -> "Automatica"
            1 -> "1 minuto"
            else -> "$minutes minuti"
        }
        val custom = settings.minutes !in times
        val names = times.map { name(it) } + if (custom) "Personalizzata (${name(settings.minutes)})" else "Personalizzata"
        val current = if (custom) times.size else times.indexOf(settings.minutes)
        val duration = card()
        duration.add(row("Durata della card", name(settings.minutes)) {
            AlertDialog.Builder(this)
                .setTitle("Durata della card")
                .setSingleChoiceItems(names.toTypedArray(), current) { dialog, which ->
                    dialog.dismiss()
                    if (which == times.size) {
                        editMinutes(pkg, settings.minutes)
                    } else {
                        update(pkg) { it.copy(minutes = times[which]) }
                        render()
                    }
                }
                .show()
        })
        content.add(duration, 12)

        content.section("Titolo e testo")
        val labels = card()
        val titles = listOf("Titolo della notifica", "Nome dell'app", "Testo della notifica")
        val texts = listOf("Testo della notifica", "Titolo della notifica", "Nessuno")
        fun choice(title: String, options: List<String>, current: Int, change: (AppSettings, Int) -> AppSettings) {
            labels.add(row(title, options.getOrElse(current) { options[0] }) {
                AlertDialog.Builder(this)
                    .setTitle(title)
                    .setSingleChoiceItems(options.toTypedArray(), current) { dialog, which ->
                        update(pkg) { change(it, which) }
                        dialog.dismiss()
                        render()
                    }
                    .show()
            })
        }
        choice("Campo titolo", titles, settings.titleFrom) { s, i -> s.copy(titleFrom = i) }
        choice("Campo testo", texts, settings.textFrom) { s, i -> s.copy(textFrom = i) }
        content.add(labels, 12)

        if (!defaults) {
            content.section("Colore")
            content.add(colorPicker(pkg, settings.color), 12)
        }

        content.section("Notifica originale")
        val original = card()
        option(original, "Nascondi l'originale", "Non applicabile alle notifiche persistenti", settings.hideOriginal) { s, on -> s.copy(hideOriginal = on) }
        content.add(original, 12)

        content.section("Privacy")
        val privacy = card()
        option(privacy, "Nascondi a schermo bloccato", "La card non compare sulla schermata di blocco", settings.hideOnLock) { s, on -> s.copy(hideOnLock = on) }
        content.add(privacy, 12)

        content.section("Filtri")
        val filters = card()
        filters.add(row("Parole bloccate", settings.blockedWords.ifBlank { "Nessuna" }) {
            editWords(settings.blockedWords) { value -> update(pkg) { it.copy(blockedWords = value) } }
        })
        filters.add(row("Parole richieste", settings.requiredWords.ifBlank { "Nessun vincolo" }) {
            editWords(settings.requiredWords, "Parole richieste (separate da virgola)") { value ->
                update(pkg) { it.copy(requiredWords = value) }
            }
        })
        content.add(filters, 12)

        if (!defaults) {
            content.section("Canali di notifica")
            val channels = card()
            val known = store.channels(pkg)
            if (known.isEmpty()) {
                channels.add(row("Nessun canale rilevato", "L'elenco si popola alla ricezione delle notifiche"))
            }
            known.entries.sortedBy { it.value.lowercase() }.forEach { (id, title) ->
                channels.add(row(title, end = toggle(id !in settings.blockedChannels) { on ->
                    update(pkg) {
                        it.copy(blockedChannels = if (on) it.blockedChannels - id else it.blockedChannels + id)
                    }
                }))
            }
            content.add(channels, 12)
        }
    }

    private fun settings() {
        content.add(label("Impostazioni", 34f, bold = true))

        content.section("Permessi")
        val permissions = card()
        fun permission(title: String, ok: Boolean, onClick: () -> Unit) {
            val mark = label(if (ok) "Concesso" else "Mancante", 13f, if (ok) Ui.ACCENT else Ui.WARNING)
            permissions.add(row(title, end = mark, onClick = onClick))
        }
        permission("Notifiche", hasNotifications()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        }
        permission("Accesso alle notifiche", hasListener()) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }
        permission("Live Update", hasPromotion()) { openPromotionSettings() }
        // Senza risparmio energetico One UI non chiude l'app in background
        permissions.add(row(
            "Batteria senza restrizioni", "Consigliato per non interrompere il servizio",
            end = label(if (unrestricted()) "Concesso" else "Consigliato", 13f, if (unrestricted()) Ui.ACCENT else Ui.WARNING),
        ) { openBattery() })
        permissions.add(row("Impostazioni limitate", "Accesso disattivato: ⋮ → Consenti impostazioni limitate") {
            startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:$packageName")))
        })
        content.add(permissions, 12)

        content.section("Filtri")
        val filters = card()
        filters.add(row("Parole bloccate", store.blockedWords.ifBlank { "Nessuna" }) { editWords(store.blockedWords) {
            store.blockedWords = it
            BarListenerService.refresh()
        } })
        filters.add(row("Cancella registro eventi") {
            store.clearLog()
            render()
        })
        content.add(filters, 12)

        content.section("App")
        val general = card()
        general.add(row("Impostazioni predefinite", "Valori per le app non configurate") {
            go(tab, Store.DEFAULTS)
        })
        if (packageName == "com.kakao.taxi") {
            general.add(row("Icona di origine nella barra di stato", "Disattivare se la Now Bar non compare", end = toggle(store.sourceChipIcon) { on ->
                store.sourceChipIcon = on
                BarListenerService.refresh()
            }))
        }
        content.add(general, 12)

        content.section("Backup")
        val backup = card()
        backup.add(row("Esporta configurazione", "File JSON") {
            val intent = Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                .setType("application/json")
                .putExtra(Intent.EXTRA_TITLE, "moibarra-impostazioni.json")
            @Suppress("DEPRECATION")
            startActivityForResult(intent, SAVE)
        })
        backup.add(row("Importa configurazione", "Sovrascrive la configurazione attuale") {
            val intent = Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
            @Suppress("DEPRECATION")
            startActivityForResult(intent, LOAD)
        })
        content.add(backup, 12)

        content.section("Informazioni")
        val info = card()
        val version = packageManager.getPackageInfo(packageName, 0).versionName
        info.add(row("Versione $version", packageName))
        info.add(row("Cerca aggiornamenti") { Updater.check(this, manual = true) })
        content.add(info, 12)
    }

    private fun unrestricted() =
        getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(packageName)

    // Se non è concesso lo chiede, altrimenti apre la scheda dell'app
    private fun openBattery() {
        val action = if (unrestricted()) Settings.ACTION_APPLICATION_DETAILS_SETTINGS
        else Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS
        runCatching { startActivity(Intent(action, Uri.parse("package:$packageName"))) }
    }

    @Deprecated("Deprecated in Java")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        val uri = data?.data ?: return
        if (resultCode != RESULT_OK) return
        val done = runCatching {
            if (requestCode == SAVE) {
                contentResolver.openOutputStream(uri, "wt")!!.use { it.write(store.export().toByteArray()) }
                "Configurazione esportata"
            } else {
                store.restore(contentResolver.openInputStream(uri)!!.use { it.readBytes().decodeToString() })
                BarListenerService.refresh()
                "Configurazione importata"
            }
        }.getOrDefault("File non valido o non accessibile")
        Toast.makeText(this, done, Toast.LENGTH_LONG).show()
        render()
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

    private fun editMinutes(pkg: String, current: Int) {
        val input = EditText(this).apply {
            inputType = InputType.TYPE_CLASS_NUMBER
            filters = arrayOf(InputFilter.LengthFilter(4))
            hint = "Minuti"
            if (current > 0) setText(current.toString())
        }
        AlertDialog.Builder(this)
            .setTitle("Durata in minuti")
            .setView(input)
            .setPositiveButton("Salva") { _, _ ->
                // Vuoto o zero: si torna alla durata automatica
                update(pkg) { it.copy(minutes = input.text.toString().toIntOrNull() ?: 0) }
                render()
            }
            .setNegativeButton("Annulla", null)
            .show()
    }

    private fun editWords(
        current: String,
        title: String = "Parole bloccate (separate da virgola)",
        save: (String) -> Unit,
    ) {
        val input = EditText(this).apply {
            setText(current)
            hint = "backup, sincronizzazione"
        }
        AlertDialog.Builder(this)
            .setTitle(title)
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
        val notification = LiveUpdate.post(this, "test", "Test MoiBarra+", "Consegna simulata", 40)
        val promotable = Build.VERSION.SDK_INT >= 36 && notification.hasPromotableCharacteristics()
        AlertDialog.Builder(this)
            .setMessage(
                "Notifica valida: $promotable\n" +
                    "Permesso Live Update: ${hasPromotion()}\n" +
                    "Pacchetto: $packageName\n\n" +
                    "Bloccare lo schermo per verificare la Now Bar."
            )
            .setPositiveButton("OK", null)
            .show()
    }
}
