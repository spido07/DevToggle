package com.devtoggle.app

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService

/**
 * Quick Settings tile. A tile cannot show the fingerprint prompt itself, so
 * turning ON opens MainActivity in "quick" mode (prompt, enable, close).
 * Turning OFF needs no fingerprint: it only removes access.
 */
class DevTileService : TileService() {

    override fun onStartListening() {
        super.onStartListening()
        refresh()
    }

    override fun onClick() {
        super.onClick()
        if (DevSettings.isOn(this, DevSettings.USB_DEBUG) && DevSettings.hasPermission(this)) {
            DevSettings.disableDebugging(this)
            AutoOff.cancel(this)
            refresh()
            return
        }
        if (isLocked) unlockAndRun { openQuick() } else openQuick()
    }

    private fun openQuick() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(MainActivity.EXTRA_QUICK, true)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        if (Build.VERSION.SDK_INT >= 34) {
            val pi = PendingIntent.getActivity(
                this, 1, intent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            startActivityAndCollapse(pi)
        } else {
            @Suppress("DEPRECATION")
            startActivityAndCollapse(intent)
        }
    }

    private fun refresh() {
        val tile = qsTile ?: return
        val on = DevSettings.isOn(this, DevSettings.USB_DEBUG)
        tile.state = if (on) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        if (android.os.Build.VERSION.SDK_INT >= 29) {
            tile.subtitle = if (on) "USB debug ON" else "Tap + fingerprint"
        }
        tile.updateTile()
    }
}
