package dev.moibarra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

// Ogni falso positivo che trovi: aggiungi qui un caso, poi correggi Rules.kt
class RulesTest {
    private val download = Source("Download", "file.zip", progress = 30, progressMax = 60)

    @Test fun barraVera() = assertEquals(50, decide(download, Mode.PROGRESS).percent)

    @Test fun percentualeNelTestoIgnorata() =
        assertFalse(decide(Source("Offerta", "Sconto 50% sul tuo ordine"), Mode.PROGRESS).show)

    @Test fun appSpenta() = assertFalse(decide(download, Mode.OFF).show)

    @Test fun completato() = assertFalse(decide(download.copy(progress = 60), Mode.PROGRESS).show)

    @Test fun parolaBloccata() =
        assertFalse(decide(download, Mode.PROGRESS, listOf(" DOWNLOAD ")).show)

    @Test fun inCorsoSoloSeRichiesto() {
        val ride = Source("Autista in arrivo", "3 min", ongoing = true)
        assertFalse(decide(ride, Mode.PROGRESS).show)
        assertTrue(decide(ride, Mode.ONGOING).show)
    }

    @Test fun mediaEsclusi() = assertFalse(decide(download.copy(media = true), Mode.ONGOING).show)
}
