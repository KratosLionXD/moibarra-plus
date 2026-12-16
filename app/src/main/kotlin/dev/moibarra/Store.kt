package dev.moibarra

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class LogEntry(val time: String, val pkg: String, val title: String, val reason: String)

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("moibarra", Context.MODE_PRIVATE)

    var enabled: Boolean
        get() = prefs.getBoolean("enabled", true)
        set(value) = prefs.edit().putBoolean("enabled", value).apply()

    var showSystem: Boolean
        get() = prefs.getBoolean("showSystem", false)
        set(value) = prefs.edit().putBoolean("showSystem", value).apply()

    fun app(pkg: String) = AppSettings(
        enabled = prefs.getBoolean("on:$pkg", false),
        progress = prefs.getBoolean("progress:$pkg", true),
        otp = prefs.getBoolean("otp:$pkg", false),
        ongoing = prefs.getBoolean("ongoing:$pkg", false),
        normal = prefs.getBoolean("normal:$pkg", false),
        blockedWords = prefs.getString("block:$pkg", "") ?: "",
        hideOriginal = prefs.getBoolean("hide:$pkg", false),
        color = prefs.getInt("color:$pkg", 0),
    )

    fun save(pkg: String, s: AppSettings) = prefs.edit()
        .putBoolean("on:$pkg", s.enabled)
        .putBoolean("progress:$pkg", s.progress)
        .putBoolean("otp:$pkg", s.otp)
        .putBoolean("ongoing:$pkg", s.ongoing)
        .putBoolean("normal:$pkg", s.normal)
        .putString("block:$pkg", s.blockedWords)
        .putBoolean("hide:$pkg", s.hideOriginal)
        .putInt("color:$pkg", s.color)
        .apply()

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
