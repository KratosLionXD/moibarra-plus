package dev.moibarra

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

// Ogni falso positivo che trovi: aggiungi qui un caso, poi correggi Rules.kt
class RulesTest {
    private val on = AppSettings(enabled = true)
    private val whatsapp = AppSettings(enabled = true, progress = false, otp = true)
    private val backup = Source("Backup in corso", "30%", progress = 30, progressMax = 100, ongoing = true)

    @Test fun barraVera() = assertEquals(30, decide(backup, on).percent)

    @Test fun percentualeNelTestoIgnorata() =
        assertFalse(decide(Source("Offerta", "Sconto 50% sul tuo ordine"), on).show)

    @Test fun appSpenta() = assertFalse(decide(backup, AppSettings()).show)

    @Test fun completato() = assertFalse(decide(backup.copy(progress = 100), on).show)

    @Test fun parolaBloccata() {
        assertFalse(decide(backup, on, " BACKUP ").show)
        assertFalse(decide(backup, on.copy(blockedWords = "backup")).show)
    }

    @Test fun backupWhatsappIgnoratoAncheSeInCorso() =
        assertFalse(decide(backup, whatsapp.copy(ongoing = true)).show)

    @Test fun otp() {
        assertEquals("75921554", findCode("WelfareRND\n75921554 Utilizza questo codice per effettuare l'accesso a Randstad Welfare"))
        assertEquals("123456", decide(Source("Banca", "Il tuo codice è 123-456"), whatsapp).code)
        assertEquals("48213", findCode("48213 is your verification code"))
    }

    @Test fun nonSonoOtp() {
        assertNull(findCode("Hai pagato 3,62 € EUR a Valve Corporation Data transazione 18 dic 2026 Codice ordine 573809610858558977"))
        assertNull(findCode("Memorie 16GB DDR4, Fino a 3200MHz, CL16, 288-pin DIMM"))
        assertNull(findCode("Run Claude Code with our new model, a big step up from October's far older 1017 version"))
        assertNull(findCode("Usa il codice sconto 2025"))
        assertNull(findCode("Ci vediamo alle 18:30, porta 1500 €"))
        assertNull(findCode("Il codice non è arrivato, chiamami al +393331234567"))
        assertNull(findCode("Ordine 123456 spedito"))
    }

    @Test fun inCorsoSoloSeRichiesto() {
        val ride = Source("Autista in arrivo", "3 min", ongoing = true)
        assertFalse(decide(ride, on).show)
        assertTrue(decide(ride, on.copy(ongoing = true)).show)
    }

    @Test fun mediaEsclusi() = assertFalse(decide(backup.copy(media = true), on).show)
}
