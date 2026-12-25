package kr.stonecold.roottapper.service

import android.app.PendingIntent
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.provider.Settings
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import kr.stonecold.roottapper.MainActivity
import kr.stonecold.roottapper.model.TapperStatus

class TapperTileService : TileService() {
    override fun onStartListening() {
        super.onStartListening()
        updateTileState(TapperService.status.value)
    }

    override fun onClick() {
        super.onClick()
        val current = TapperService.status.value
        if (current != TapperStatus.IDLE) {
            TapperService.stop(this)
            updateTileState(TapperStatus.IDLE)
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            val intent = Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                val pending = PendingIntent.getActivity(
                    this,
                    0,
                    intent,
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                startActivityAndCollapse(pending)
            } else {
                startActivity(intent)
            }
            return
        }
        TapperService.start(this)
        updateTileState(TapperStatus.PAUSED)
    }

    private fun updateTileState(status: TapperStatus) {
        val tile = qsTile ?: return
        tile.state = if (status == TapperStatus.IDLE) Tile.STATE_INACTIVE else Tile.STATE_ACTIVE
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            tile.subtitle = when (status) {
                TapperStatus.IDLE -> "꺼짐"
                TapperStatus.PAUSED -> "대기 중"
                TapperStatus.RUNNING -> "실행 중"
            }
        }
        tile.updateTile()
    }

    companion object {
        fun requestUpdate(context: Context) {
            runCatching {
                requestListeningState(
                    context.applicationContext,
                    ComponentName(context.applicationContext, TapperTileService::class.java),
                )
            }
        }
    }
}
