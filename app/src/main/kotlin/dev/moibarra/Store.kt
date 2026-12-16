package dev.moibarra

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(val time: String, val pkg: String, val title: String, val reason: String)

class Store(context: Context) {
    companion object {
        const val DEFAULTS = "*"
    }

    private val prefs = context.getSharedPreferences("moibarra", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    var showSystem: Boolean
        get() = prefs.getBoolean("showSystem", false)
        set(value) = prefs.edit().putBoolean("showSystem", value).apply()

    // Quello che non hai toccato per un'app viene dalle impostazioni predefinite ("*")
    fun app(pkg: String): AppSettings {
        fun key(name: String) = if (prefs.contains("$name:$pkg")) "$name:$pkg" else "$name:$DEFAULTS"
        fun flag(name: String, fallback: Boolean = false) = prefs.getBoolean(key(name), fallback)
        fun text(name: String) = prefs.getString(key(name), "") ?: ""
        return AppSettings(
            enabled = prefs.getBoolean("on:$pkg", false),
            progress = flag("progress", true),
            otp = flag("otp"),
            ongoing = flag("ongoing"),
            normal = flag("normal"),
            blockedWords = text("block"),
            hideOriginal = flag("hide"),
            color = prefs.getInt("color:$pkg", 0),
            requiredWords = text("need"),
            blockedChannels = prefs.getStringSet("nochan:$pkg", null)?.toSet().orEmpty(),
            delivery = flag("delivery"),
            navigation = flag("navigation"),
            titleFrom = prefs.getInt(key("titlefrom"), 0),
            textFrom = prefs.getInt(key("textfrom"), 0),
            autoCopy = flag("autocopy"),
            minutes = prefs.getInt(key("minutes"), 0),
            hideOnLock = flag("hidelock"),
            weather = flag("weather"),
        )
    }

    fun save(pkg: String, s: AppSettings) = prefs.edit()
        .putBoolean("on:$pkg", s.enabled)
        .putBoolean("progress:$pkg", s.progress)
        .putBoolean("otp:$pkg", s.otp)
        .putBoolean("ongoing:$pkg", s.ongoing)
        .putBoolean("normal:$pkg", s.normal)
        .putString("block:$pkg", s.blockedWords)
        .putBoolean("hide:$pkg", s.hideOriginal)
        .putInt("color:$pkg", s.color)
        .putString("need:$pkg", s.requiredWords)
        .putStringSet("nochan:$pkg", s.blockedChannels)
        .putBoolean("delivery:$pkg", s.delivery)
        .putBoolean("navigation:$pkg", s.navigation)
        .putInt("titlefrom:$pkg", s.titleFrom)
        .putInt("textfrom:$pkg", s.textFrom)
        .putBoolean("autocopy:$pkg", s.autoCopy)
        .putInt("minutes:$pkg", s.minutes)
        .putBoolean("hidelock:$pkg", s.hideOnLock)
        .putBoolean("weather:$pkg", s.weather)
        .apply()

    // Tipi di notifica visti finora per un'app: id e nome
    fun channels(pkg: String): Map<String, String> = (prefs.getString("chan:$pkg", "") ?: "")
        .split("\n")
        .mapNotNull { line -> line.split("\t").takeIf { it.size == 2 }?.let { it[0] to it[1] } }
        .toMap()

    fun addChannel(pkg: String, id: String, name: String) {
        val known = channels(pkg)
        val clean = name.replace('\n', ' ').replace('\t', ' ')
        if (id.isEmpty() || known[id] == clean) return
        prefs.edit()
            .putString("chan:$pkg", (known + (id to clean)).entries.joinToString("\n") { "${it.key}\t${it.value}" })
            .apply()
    }

    var sourceChipIcon: Boolean
        get() = prefs.getBoolean("sourceChipIcon", true)
        set(value) = prefs.edit().putBoolean("sourceChipIcon", value).apply()

    // Copia di tutte le impostazioni, senza il registro delle notifiche
    fun export(): String {
        val values = JSONObject()
        prefs.all.filterKeys { it != "log2" }.forEach { (key, value) ->
            values.put(key, if (value is Set<*>) JSONArray(value) else value)
        }
        return JSONObject().put("moibarra", 1).put("prefs", values).toString(2)
    }

    // Lancia un'eccezione se il file non è un salvataggio di MoiBarra+: in quel caso non tocca niente
    fun restore(json: String) {
        val values = JSONObject(json).also { require(it.getInt("moibarra") == 1) }.getJSONObject("prefs")
        val edit = prefs.edit().clear()
        values.keys().forEach { key ->
            when (val value = values.get(key)) {
                is Boolean -> edit.putBoolean(key, value)
                is Int -> edit.putInt(key, value)
                is String -> edit.putString(key, value)
                is JSONArray -> edit.putStringSet(key, (0 until value.length()).map { value.getString(it) }.toSet())
            }
        }
        edit.apply()
    }

    var blockedWords: String
        get() = prefs.getString("blocked", "") ?: ""
        set(value) = prefs.edit().putString("blocked", value).apply()

    fun log(): List<LogEntry> = (prefs.getString("log2", "") ?: "")
        .split("\n")
        .mapNotNull { line ->
            val p = line.split("\t")
            if (p.size == 4) LogEntry(p[0], p[1], p[2], p[3]) else null
        }

    fun addLog(pkg: String, title: String, reason: String) {
        val clean = title.replace('\n', ' ').replace('\t', ' ').take(40)
        val old = log()
        // Una notifica che si aggiorna spesso non deve riempire il registro
        if (old.firstOrNull()?.let { it.pkg == pkg && it.title == clean && it.reason == reason } == true) return
        val time = SimpleDateFormat("HH:mm", Locale.ITALY).format(Date())
        val all = (listOf(LogEntry(time, pkg, clean, reason)) + old).take(60)
        prefs.edit()
            .putString("log2", all.joinToString("\n") { "${it.time}\t${it.pkg}\t${it.title}\t${it.reason}" })
            .apply()
    }

    fun clearLog() = prefs.edit().remove("log2").apply()
}
