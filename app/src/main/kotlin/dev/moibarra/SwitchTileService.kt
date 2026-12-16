package dev.moibarra

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

// Riquadro nei Quick Settings per mettere in pausa MoiBarra+
class SwitchTileService : TileService() {
    override fun onStartListening() = show()

    override fun onClick() {
        val store = Store(this)
        store.enabled = !store.enabled
        BarListenerService.refresh()
        show()
    }

    private fun show() {
        val tile = qsTile ?: return
        tile.state = if (Store(this).enabled) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.updateTile()
    }
}
