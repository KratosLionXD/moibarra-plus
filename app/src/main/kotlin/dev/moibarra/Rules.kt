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
    val requiredWords: String = "", // se c'è qualcosa, passa solo chi ne contiene almeno una
    val blockedChannels: Set<String> = emptySet(), // tipi di notifica (canali) esclusi
    val delivery: Boolean = false,
    val navigation: Boolean = false,
    val titleFrom: Int = 0, // 0 = titolo, 1 = nome app, 2 = testo
    val textFrom: Int = 0, // 0 = testo, 1 = titolo, 2 = niente
    val autoCopy: Boolean = false,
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
    val channel: String = "",
    val navigation: Boolean = false,
)

data class Decision(
    val show: Boolean,
    val reason: String,
    val percent: Int? = null,
    val code: String? = null,
    val short: String? = null, // testo del chip: distanza o minuti
)

private fun regex(pattern: String) = Regex(pattern, RegexOption.IGNORE_CASE)

// Fasi di un ordine o di una corsa, dalla più avanzata
private val deliveryStages = listOf(
    100 to regex("""\b(consegnat[oa]|delivered)\b"""),
    90 to regex("""quasi arrivat|sta arrivando|è arrivat[oa]|arriving now|almost there|nearby|has arrived"""),
    70 to regex("""in consegna|out for delivery|in arrivo|on the way|on its way|ritirat[oa]|picked up|spedit[oa]|shipped|in viaggio"""),
    40 to regex("""in preparazione|stiamo preparando|preparing|being prepared"""),
    15 to regex("""confermat[oa]|accettat[oa]|ordine ricevuto|confirmed|accepted"""),
)
private val minutes = regex("""\b(\d{1,3})\s*(min|minuti|minutes|mins)\b""")
private val distance = regex("""(?<![\d.,])(\d+([.,]\d+)?)\s?(km|m|mi|ft)\b""")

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

    if (source.channel in settings.blockedChannels) return skip("tipo di notifica escluso")
    val required = words(settings.requiredWords)
    if (required.isNotEmpty() && required.none { content.contains(it, ignoreCase = true) }) {
        return skip("manca la parola richiesta")
    }

    if (settings.otp) {
        findCode(content)?.let { return Decision(true, "codice OTP", code = it) }
    }

    if (settings.navigation && source.navigation) {
        return Decision(true, "navigazione", short = distance.find(content)?.value)
    }

    // Se la notifica ha già la sua barra si usa quella, non la stima
    if (settings.delivery && source.progressMax == 0 && !source.indeterminate) {
        val stage = deliveryStages.firstOrNull { it.second.containsMatchIn(content) }?.first
        val eta = minutes.find(content)?.let { "${it.groupValues[1]} min" }
        if (stage == 100) return skip("consegna completata")
        if (stage != null || eta != null) return Decision(true, "consegna o corsa", stage, short = eta)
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
