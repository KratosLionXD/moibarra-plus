package dev.moibarra

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdaterTest {
    @Test fun versioni() {
        assertTrue(Updater.isNewer("0.10", "0.9"))
        assertTrue(Updater.isNewer("0.3.1", "0.3"))
        assertFalse(Updater.isNewer("0.3", "0.3"))
        assertFalse(Updater.isNewer("0.2", "0.3"))
    }
}
