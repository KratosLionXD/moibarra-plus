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
    val minutes: Int = 0, // durata della card; 0 = automatica
    val hideOnLock: Boolean = false,
    val weather: Boolean = false,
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
    val weatherApp: Boolean = false,
)

data class Decision(
    val show: Boolean,
    val reason: String,
    val percent: Int? = null,
    val code: String? = null,
    val short: String? = null, // testo del chip: distanza, minuti o gradi
    val sky: Sky? = null, // condizioni del meteo, per l'icona
)

enum class Sky { STORM, SNOW, RAIN, FOG, PARTLY, CLOUDY, SUN, NIGHT }

private val degrees = Regex("""(?<![\d.,])([-−]?\d{1,3})\s?°""")

// Dalla più significativa: "pioggia e nuvole" deve dare pioggia
private val skies = listOf(
    Sky.STORM to "temporal|thunder|storm",
    Sky.SNOW to "neve|nevic|nevos|snow|sleet",
    Sky.RAIN to "piogg|piov|rovesc|acquazzon|rain|shower|drizzle",
    Sky.FOG to "nebbi|foschia|fog|mist|haze",
    Sky.PARTLY to "parzialmente|poco nuvoloso|variabile|partly|mostly sunny",
    Sky.CLOUDY to "nuvol|coperto|cloud|overcast",
    Sky.NIGHT to "notte serena|clear night",
    Sky.SUN to "sereno|soleggiato|\\bsole\\b|clear|sunny",
).map { (sky, pattern) -> sky to Regex(pattern, RegexOption.IGNORE_CASE) }

fun findDegrees(content: String): String? =
    degrees.find(content)?.let { it.groupValues[1].replace('−', '-') + "°" }

fun findSky(content: String): Sky? = skies.firstOrNull { it.second.containsMatchIn(content) }?.first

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

// Non valgono le parole attaccate ad altro, come "288-pin"
private val otpKeyword = Regex(
    """(?<![\p{L}\d-])(otp|codice|code|verifica|verification|passcode|pin|one[- ]time)(?![\p{L}\d-])""",
    RegexOption.IGNORE_CASE,
)
private val notOtp = Regex(
    """codice (sconto|promo|promozionale|fiscale|ordine|cliente|prodotto|ricevuta|transazione|riferimento|articolo|spedizione)""" +
        """|numero (d')?ordine|order (code|number|id)|reference code|discount code|promo code|coupon|tracking|tracciamento""",
    RegexOption.IGNORE_CASE,
)
// 4-8 cifre, oppure 123-456. Niente importi, orari, date, numeri di telefono o misure ("3200MHz")
private val otpNumber = Regex("""(?<![\p{L}\d€$+.,:/-])(\d{3}[- ]\d{3}|\d{4,8})(?![\p{L}\d%]|[.,:/-]\d| ?€)""")

// Le date ("18 dic 2026") non sono codici
private val dates = Regex(
    """(\d{1,2}\s+)?(gen|feb|mar|apr|mag|giu|lug|ago|set|sep|ott|oct|nov|dic|dec|jan|may|jun|jul|aug)\p{L}*\.?,?\s+\d{4}""",
    RegexOption.IGNORE_CASE,
)

// Il numero deve stare vicino alla parola chiave: "codice: 123456" (dopo) oppure
// "123456 è il tuo codice" (prima, con il verbo che li lega) o, se il numero apre il messaggio,
// "123456 Utilizza questo codice per accedere" (poche parole, senza cifre né punteggiatura)
private const val AFTER = 50
private val openingPhrase = Regex("""^[\p{L}\s']{1,25}$""")
private val before = Regex("""^\s*(è|e'|is|sono|are)\s+(il\s+|lo\s+|la\s+|tuo\s+|tua\s+|your\s+|the\s+|our\s+)*$""", RegexOption.IGNORE_CASE)

fun findCode(raw: String): String? {
    if (notOtp.containsMatchIn(raw)) return null
    val content = dates.replace(raw, " ")
    val keywords = otpKeyword.findAll(content).map { it.range }.toList()
    val numbers = otpNumber.findAll(content).toList()
    val match = numbers.firstOrNull { n -> keywords.any { n.range.first - it.last - 1 in 0..AFTER } }
        ?: numbers.firstOrNull { n ->
            val opens = n.range.first == 0 || content[n.range.first - 1] == '\n'
            keywords.any {
                if (it.first <= n.range.last) return@any false
                val gap = content.substring(n.range.last + 1, it.first)
                before.matches(gap) || (opens && openingPhrase.matches(gap))
            }
        }
    return match?.value?.filter { it.isDigit() }
}

fun words(list: String): List<String> = list.split(",", "\n").map { it.trim() }.filter { it.isNotEmpty() }

fun decide(source: Source, settings: AppSettings, globalBlocked: String = ""): Decision {
    fun skip(reason: String) = Decision(false, reason)

    if (!settings.enabled) return skip("app disabilitata")
    if (source.groupSummary) return skip("riepilogo di gruppo")
    if (source.media) return skip("notifica multimediale (gestita dal sistema)")
    if (source.call) return skip("chiamata (gestita dal sistema)")
    val content = "${source.title}\n${source.text}"
    // Il meteo può non avere un titolo: bastano i gradi
    // Per le app del meteo note vale anche con l'interruttore spento, se si riconoscono le condizioni
    val isWeather = settings.weather || (source.weatherApp && findSky(content) != null)
    val temperature = if (isWeather) findDegrees(content) else null
    if (source.title.isBlank() && temperature == null) return skip("titolo assente")

    (words(globalBlocked) + words(settings.blockedWords))
        .firstOrNull { content.contains(it, ignoreCase = true) }
        ?.let { return skip("parola bloccata: $it") }

    if (source.channel in settings.blockedChannels) return skip("canale escluso")
    val required = words(settings.requiredWords)
    if (required.isNotEmpty() && required.none { content.contains(it, ignoreCase = true) }) {
        return skip("parola richiesta assente")
    }

    if (settings.otp) {
        findCode(content)?.let { return Decision(true, "codice OTP", code = it) }
    }

    if (temperature != null) {
        return Decision(true, "meteo $temperature", short = temperature, sky = findSky(content))
    }

    if (settings.navigation && source.navigation) {
        return Decision(true, "navigazione", short = distance.find(content)?.value)
    }

    // Se la notifica ha già la sua barra si usa quella, non la stima
    if (settings.delivery && source.progressMax == 0 && !source.indeterminate) {
        val stage = deliveryStages.firstOrNull { it.second.containsMatchIn(content) }?.first
        val eta = minutes.find(content)?.let { "${it.groupValues[1]} min" }
        if (stage == 100) return skip("consegna completata")
        if (stage != null || eta != null) return Decision(true, "consegna o trasporto", stage, short = eta)
    }

    // Una notifica con barra segue solo l'opzione "barra": il backup non rientra da "in corso"
    if (source.progressMax > 0 || source.indeterminate) {
        if (!settings.progress) return skip("barra di avanzamento disattivata")
        if (!source.indeterminate) {
            val percent = (source.progress.toLong() * 100 / source.progressMax).toInt().coerceIn(0, 100)
            return if (percent >= 100) skip("avanzamento completato") else Decision(true, "barra $percent%", percent)
        }
    }
    if (settings.ongoing && source.ongoing) return Decision(true, "notifica persistente")
    // Meteo, messaggi, avvisi: tutto quello che non rientra nei casi sopra
    if (settings.normal && !source.ongoing) return Decision(true, "notifica standard")
    return skip("nessun contenuto compatibile")
}
