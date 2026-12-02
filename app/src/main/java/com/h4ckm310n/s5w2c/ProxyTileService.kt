package com.h4ckm310n.s5w2c

import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

class ProxyTileService : TileService() {
    private val scope = MainScope()
    private var listening: Job? = null

    override fun onStartListening() {
        super.onStartListening()
        listening?.cancel()
        listening = scope.launch {
            ProxyService.state.collect { state ->
                val tile = qsTile ?: return@collect
                tile.state = if (state == ProxyState.STOPPED) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
                val status = appString(state.status)
                tile.subtitle = status
                tile.stateDescription = status
                tile.updateTile()
            }
        }
    }

    override fun onStopListening() {
        listening?.cancel()
        super.onStopListening()
    }

    @Suppress("DEPRECATION") // The Intent overload is supported for apps targeting API 33.
    override fun onClick() {
        super.onClick()
        val toggle = Runnable {
            if (ProxyService.state.value == ProxyState.STOPPED) {
                if (!ProxyService.start(this)) startActivityAndCollapse(ProxyControlReceiver.appIntent(this))
            } else {
                ProxyService.stop(this)
            }
        }
        if (isLocked) unlockAndRun(toggle) else toggle.run()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
