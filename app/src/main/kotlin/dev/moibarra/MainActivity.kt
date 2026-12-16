package dev.moibarra

import android.Manifest
import android.app.Activity
import android.app.AppOpsManager
import android.app.NotificationManager
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.res.ColorStateList
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.Process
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
        const val GUIDE = "guida-otp"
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
            0 -> if (selected == GUIDE) guide() else home()
            1 -> apps.firstOrNull { it.pkg == selected }?.let { appDetail(it.pkg, it.name) } ?: appList()
            else -> when (selected) {
                Store.DEFAULTS -> appDetail(Store.DEFAULTS, "Predefinite")
                GUIDE -> guide()
                else -> settings()
            }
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

    private class Item(val title: String, val hint: String, val ok: Boolean, val open: () -> Unit)

    // Senza questi l'app non funziona
    private fun required() = listOf(
        Item("Notifiche", "Permette di mostrare le card", hasNotifications()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
        },
        Item("Accesso alle notifiche", "Permette di leggere le notifiche", hasListener()) {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        },
        Item("Live Update", "Permette di comparire nella Now Bar", hasPromotion()) { openPromotionSettings() },
    )

    // Funziona anche senza, ma conviene averli
    private fun optional() = listOf(
        Item("Lettura codici OTP", "Android li nasconde: serve un comando, con o senza PC", canReadCodes()) {
            go(tab, GUIDE)
        },
        Item("Batteria senza restrizioni", "Evita che One UI interrompa il servizio", unrestricted()) { openBattery() },
    )

    // Il permesso dato con il comando ADB: Android non lo mostra in nessuna schermata
    private fun canReadCodes() = runCatching {
        getSystemService(AppOpsManager::class.java).unsafeCheckOpNoThrow(
            "android:receive_sensitive_notifications", Process.myUid(), packageName,
        ) == AppOpsManager.MODE_ALLOWED
    }.getOrDefault(false)

    private fun checklist(title: String, color: Int, items: List<Item>) {
        val card = card().apply { setPadding(dp(20), dp(16), dp(20), dp(8)) }
        card.add(label(title, 17f, color, bold = true))
        items.forEachIndexed { index, item ->
            card.add(row("${index + 1}. ${item.title}", item.hint, end = label("›", 22f, color)) { item.open() })
        }
        content.add(card, 12)
    }

    private fun home() {
        content.add(label("MoiBarra+", 40f, bold = true))

        val missing = required().filterNot { it.ok }
        val extra = optional().filterNot { it.ok }
        val ready = missing.isEmpty()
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
        status.add(row(title, if (ready) "Configurazione completata" else "Completa le voci in rosso", end = toggle))
        content.add(status, 24)

        if (missing.isNotEmpty()) {
            val title = if (missing.size == 1) "1 impostazione necessaria mancante"
            else "${missing.size} impostazioni necessarie mancanti"
            checklist(title, Ui.ERROR, missing)
        }
        if (extra.isNotEmpty()) {
            val title = if (extra.size == 1) "Aggiungi 1 facoltativa" else "Aggiungi ${extra.size} facoltative"
            checklist(title, Ui.ACCENT, extra)
        }

        val summary = card()
        summary.add(row("App", "${apps.count { store.app(it.pkg).enabled }} abilitate", end = label("›", 22f, Ui.ACCENT)) {
            go(1, null)
        })
        content.add(summary, 12)

        content.section("Registro eventi")
        val log = store.log()
        val list = card()
        if (log.isEmpty()) list.add(row("Nessun evento", "Abilita un'app per registrare gli eventi"))
        log.take(30).forEach { entry ->
            val app = apps.firstOrNull { it.pkg == entry.pkg }
            list.add(row(app?.name ?: entry.pkg, "${entry.time} · ${entry.reason}", app?.icon) {
                Sheet.show(this, app?.name ?: entry.pkg, "${entry.title}\n\n${entry.reason}", positive = "OK")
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
            Sheet.show(this, "Durata della card", options = names, selected = current, onSelect = { which ->
                if (which == times.size) {
                    editMinutes(pkg, settings.minutes)
                } else {
                    update(pkg) { it.copy(minutes = times[which]) }
                    render()
                }
            })
        })
        content.add(duration, 12)

        content.section("Titolo e testo")
        val labels = card()
        val titles = listOf("Titolo della notifica", "Nome dell'app", "Testo della notifica")
        val texts = listOf("Testo della notifica", "Titolo della notifica", "Nessuno")
        fun choice(title: String, options: List<String>, current: Int, change: (AppSettings, Int) -> AppSettings) {
            labels.add(row(title, options.getOrElse(current) { options[0] }) {
                Sheet.show(this, title, options = options, selected = current, onSelect = { which ->
                    update(pkg) { change(it, which) }
                    render()
                })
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

    private fun guide() {
        content.add(label("‹ Indietro", 18f, Ui.ACCENT).apply {
            setPadding(0, 0, dp(24), dp(12))
            setOnClickListener { go(tab, null) }
        })
        content.add(label("Codici OTP", 34f, bold = true))
        content.add(label(
            "Da Android 15 il testo delle notifiche con un codice è nascosto alle app. " +
                "Un solo comando lo sblocca per MoiBarra+: resta anche dopo riavvii e aggiornamenti, " +
                "va ripetuto se disinstalli.",
            14f, Ui.MUTED,
        ), 8)
        val granted = canReadCodes()
        content.add(label(if (granted) "Stato: concesso" else "Stato: da concedere", 15f, if (granted) Ui.ACCENT else Ui.ERROR, bold = true), 12)

        val command = "cmd appops set $packageName RECEIVE_SENSITIVE_NOTIFICATIONS allow"
        fun steps(title: String, vararg lines: String): LinearLayout {
            content.section(title)
            val card = card().apply { setPadding(dp(20), dp(8), dp(20), dp(16)) }
            lines.forEachIndexed { index, line -> card.add(label("${index + 1}. $line", 15f), 12) }
            content.add(card, 12)
            return card
        }
        fun button(card: LinearLayout, title: String, onClick: () -> Unit) {
            card.add(with(Sheet) { button(title, false, onClick) }.apply { gravity = Gravity.CENTER }, 10)
        }
        fun copy(value: String) {
            getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("comando", value))
            Toast.makeText(this, "Comando copiato", Toast.LENGTH_SHORT).show()
        }
        fun code(card: LinearLayout, value: String) {
            card.add(label(value, 13f, Ui.ACCENT).apply {
                typeface = Typeface.MONOSPACE
                background = rounded(Ui.BACKGROUND, 14)
                setPadding(dp(14), dp(12), dp(14), dp(12))
                setTextIsSelectable(true)
            }, 14)
            button(card, "Copia comando") { copy(value) }
        }
        fun open(action: String) {
            runCatching { startActivity(Intent(action)) }
                .onFailure { startActivity(Intent(Settings.ACTION_SETTINGS)) }
        }

        val phone = steps(
            "Senza PC",
            "Collegati a una rete Wi-Fi.",
            "Installa Shizuku e aShell You (Play Store o GitHub).",
            "Informazioni sul telefono → Informazioni software → tocca 7 volte \"Numero build\".",
            "In Opzioni sviluppatore accendi \"Debug wireless\".",
            "In Shizuku scegli l'avvio con debug wireless: \"Associazione\", inserisci il codice dalla notifica, poi \"Avvia\".",
            "Apri aShell You, consenti Shizuku, incolla il comando qui sotto e invia. Nessuna risposta = riuscito.",
            "Disattiva e riattiva l'accesso alle notifiche di MoiBarra+, poi spegni \"Debug wireless\".",
        )
        code(phone, command)
        button(phone, "Informazioni sul telefono") { open(Settings.ACTION_DEVICE_INFO_SETTINGS) }
        button(phone, "Opzioni sviluppatore") { open(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS) }
        button(phone, "Accesso alle notifiche") { open(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS) }

        val computer = steps(
            "Con il PC",
            "Scarica \"SDK Platform-Tools\" da developer.android.com/tools/releases/platform-tools ed estrai la cartella.",
            "Sul telefono attiva le Opzioni sviluppatore (tocca 7 volte \"Numero build\") e accendi \"Debug USB\".",
            "Collega il cavo e accetta \"Consenti debug USB\". Se è bloccato, disattiva per il momento \"Blocco automatico\" in Sicurezza e privacy.",
            "Nella cartella estratta apri il terminale (tasto destro → Apri nel terminale) ed esegui il comando qui sotto.",
            "Disattiva e riattiva l'accesso alle notifiche di MoiBarra+, poi spegni \"Debug USB\".",
        )
        code(computer, ".\\adb shell $command")

        content.add(label(
            "Shizuku dà poteri elevati alle app che autorizzi: autorizza solo quelle di cui ti fidi.",
            13f, Ui.MUTED,
        ), 16)
    }

    private fun settings() {
        content.add(label("Impostazioni", 34f, bold = true))

        content.section("Permessi")
        val permissions = card()
        fun permission(item: Item, missing: String, color: Int) {
            val mark = label(if (item.ok) "Concesso" else missing, 13f, if (item.ok) Ui.ACCENT else color)
            permissions.add(row(item.title, end = mark, onClick = item.open))
        }
        required().forEach { permission(it, "Mancante", Ui.ERROR) }
        optional().forEach { permission(it, "Facoltativo", Ui.MUTED) }
        permissions.add(row("Guida lettura codici OTP", "Con PC e senza PC") { go(tab, GUIDE) })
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

        content.section("Verifica")
        val check = card()
        check.add(row("Invia notifica di prova", "Controlla che la Now Bar funzioni") { test() })
        check.add(row("Rimuovi la notifica di prova") { LiveUpdate.cancel(this, "test") })
        content.add(check, 12)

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
        Sheet.show(this, "Durata in minuti", field = input, positive = "Salva", negative = "Annulla") {
            // Vuoto o zero: si torna alla durata automatica
            update(pkg) { it.copy(minutes = input.text.toString().toIntOrNull() ?: 0) }
            render()
        }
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
        Sheet.show(this, title, field = input, positive = "Salva", negative = "Annulla") {
            save(input.text.toString())
            render()
        }
    }

    private fun test() {
        if (!hasNotifications()) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        val notification = LiveUpdate.post(this, "test", "Test MoiBarra+", "Consegna simulata", 40)
        val promotable = Build.VERSION.SDK_INT >= 36 && notification.hasPromotableCharacteristics()
        Sheet.show(
            this, "Notifica di prova",
            "Notifica valida: $promotable\n" +
                "Permesso Live Update: ${hasPromotion()}\n" +
                "Pacchetto: $packageName\n\n" +
                "Bloccare lo schermo per verificare la Now Bar.",
            positive = "OK",
        )
    }
}
