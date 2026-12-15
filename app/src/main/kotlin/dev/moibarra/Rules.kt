package dev.moibarra

// TUTTE le decisioni su cosa va nella Now Bar stanno qui.
// È Kotlin puro: lo modifichi e lo provi con i test, senza telefono.

enum class Mode { OFF, PROGRESS, ONGOING }

data class Source(
    val title: String,
    val text: String,
    val progress: Int = 0,
    val progressMax: Int = 0,
    val indeterminate: Boolean = false,
    val ongoing: Boolean = false,
    val groupSummary: Boolean = false,
    val media: Boolean = false,
    val call: Boolean = false,
)

data class Decision(val show: Boolean, val reason: String, val percent: Int? = null)

fun decide(source: Source, mode: Mode, blockedWords: List<String> = emptyList()): Decision {
    fun skip(reason: String) = Decision(false, reason)

    if (mode == Mode.OFF) return skip("app disattivata")
    if (source.groupSummary) return skip("riepilogo di gruppo")
    if (source.media) return skip("player multimediale (ha già la Now Bar)")
    if (source.call) return skip("chiamata (la gestisce il sistema)")
    if (source.title.isBlank()) return skip("senza titolo")

    val content = "${source.title} ${source.text}"
    blockedWords.firstOrNull { it.isNotBlank() && content.contains(it.trim(), ignoreCase = true) }
        ?.let { return skip("parola bloccata: ${it.trim()}") }

    // Solo la barra di avanzamento vera di Android, mai percentuali lette dal testo
    val percent = if (!source.indeterminate && source.progressMax > 0) {
        (source.progress.toLong() * 100 / source.progressMax).toInt().coerceIn(0, 100)
    } else {
        null
    }

    if (percent != null) {
        return if (percent >= 100) skip("avanzamento completato") else Decision(true, "barra $percent%", percent)
    }
    if (mode == Mode.ONGOING && source.ongoing) return Decision(true, "notifica in corso")
    return skip(if (mode == Mode.PROGRESS) "nessuna barra di avanzamento" else "non è in corso")
}
