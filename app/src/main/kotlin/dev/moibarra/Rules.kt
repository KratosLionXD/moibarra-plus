package dev.moibarra

// TUTTE le decisioni su cosa va nella Now Bar stanno qui.
// È Kotlin puro: lo modifichi e lo provi con i test, senza telefono.

data class AppSettings(
    val enabled: Boolean = false,
    val progress: Boolean = true,
    val otp: Boolean = false,
    val ongoing: Boolean = false,
    val blockedWords: String = "",
    val hideOriginal: Boolean = false,
    val color: Int = 0, // 0 = colore preso dall'icona dell'app
    val normal: Boolean = false,
)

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

data class Decision(val show: Boolean, val reason: String, val percent: Int? = null, val code: String? = null)

private val otpKeyword = Regex(
    """\b(otp|codice|code|verifica|verification|passcode|pin|one[- ]time)\b""",
    RegexOption.IGNORE_CASE,
)
private val notOtp = Regex(
    """codice (sconto|promo|promozionale|fiscale)|discount code|promo code|coupon|tracking|tracciamento""",
    RegexOption.IGNORE_CASE,
)
// 4-8 cifre, oppure 123-456. Niente importi, orari, date o numeri di telefono
private val otpNumber = Regex("""(?<![\d€$+.,:/-])(\d{3}[- ]\d{3}|\d{4,8})(?![\d%]|[.,:/-]\d| ?€)""")

fun findCode(content: String): String? {
    val keyword = otpKeyword.find(content) ?: return null
    if (notOtp.containsMatchIn(content)) return null
    val numbers = otpNumber.findAll(content).toList()
    val match = numbers.firstOrNull { it.range.first > keyword.range.first } ?: numbers.firstOrNull()
    return match?.value?.filter { it.isDigit() }
}

fun words(list: String): List<String> = list.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }

fun decide(source: Source, settings: AppSettings, globalBlocked: String = ""): Decision {
    fun skip(reason: String) = Decision(false, reason)

    if (!settings.enabled) return skip("app disattivata")
    if (source.groupSummary) return skip("riepilogo di gruppo")
    if (source.media) return skip("player multimediale (ha già la Now Bar)")
    if (source.call) return skip("chiamata (la gestisce il sistema)")
    if (source.title.isBlank()) return skip("senza titolo")

    val content = "${source.title}\n${source.text}"
    (words(globalBlocked) + words(settings.blockedWords))
        .firstOrNull { content.contains(it, ignoreCase = true) }
        ?.let { return skip("parola bloccata: $it") }

    if (settings.otp) {
        findCode(content)?.let { return Decision(true, "codice OTP", code = it) }
    }

    // Una notifica con barra segue solo l'opzione "barra": il backup non rientra da "in corso"
    if (source.progressMax > 0 || source.indeterminate) {
        if (!settings.progress) return skip("barra di avanzamento disattivata")
        if (!source.indeterminate) {
            val percent = (source.progress.toLong() * 100 / source.progressMax).toInt().coerceIn(0, 100)
            return if (percent >= 100) skip("avanzamento completato") else Decision(true, "barra $percent%", percent)
        }
    }
    if (settings.ongoing && source.ongoing) return Decision(true, "notifica in corso")
    // Meteo, messaggi, avvisi: tutto quello che non rientra nei casi sopra
    if (settings.normal && !source.ongoing) return Decision(true, "notifica normale")
    return skip("niente da mostrare")
}
