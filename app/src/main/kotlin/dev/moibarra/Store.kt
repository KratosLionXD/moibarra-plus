package dev.moibarra

import android.content.Context
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class Store(context: Context) {
    private val prefs = context.getSharedPreferences("moibarra", Context.MODE_PRIVATE)

    fun mode(pkg: String): Mode =
        Mode.entries.firstOrNull { it.name == prefs.getString("mode:$pkg", null) } ?: Mode.OFF

    fun setMode(pkg: String, mode: Mode) = prefs.edit().putString("mode:$pkg", mode.name).apply()

    var blockedWords: String
        get() = prefs.getString("blocked", "") ?: ""
        set(value) = prefs.edit().putString("blocked", value).apply()

    fun blockedList(): List<String> = blockedWords.split(",", "\n").filter { it.isNotBlank() }

    fun log(): String = prefs.getString("log", "") ?: ""

    fun addLog(pkg: String, title: String, reason: String) {
        val time = SimpleDateFormat("HH:mm:ss", Locale.ITALY).format(Date())
        val entry = "$time  $pkg\n${title.replace('\n', ' ').take(40)}  →  $reason"
        val old = log().split("\n\n").filter { it.isNotBlank() }
        // Una notifica che si aggiorna spesso non deve riempire il registro
        if (old.firstOrNull()?.substringAfter("  ") == entry.substringAfter("  ")) return
        prefs.edit().putString("log", (listOf(entry) + old).take(60).joinToString("\n\n")).apply()
    }

    fun clearLog() = prefs.edit().remove("log").apply()
}
