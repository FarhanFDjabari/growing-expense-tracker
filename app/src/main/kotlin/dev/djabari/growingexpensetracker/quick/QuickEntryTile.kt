package dev.djabari.growingexpensetracker.quick

import android.annotation.SuppressLint
import android.app.StatusBarManager
import android.content.ComponentName
import android.content.Context
import android.graphics.drawable.Icon
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import androidx.annotation.RequiresApi
import dev.djabari.growingexpensetracker.Language
import dev.djabari.growingexpensetracker.R

/** Next to Wi-Fi and the flashlight, from any app. */
class QuickEntryTile : TileService() {
    override fun onStartListening() {
        val tile = qsTile ?: return
        // It isn't a switch, so it is never on.
        tile.state = Tile.STATE_INACTIVE
        tile.label = Language.localized(this).getString(R.string.quick_entry)
        tile.updateTile()
    }

    override fun onClick() {
        // It shows accounts, so not to someone who only found the phone.
        if (isLocked) unlockAndRun(::open) else open()
    }

    @SuppressLint("StartActivityAndCollapseDeprecated") // The new way is used where it exists.
    private fun open() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) startActivityAndCollapse(QuickEntryActivity.pending(this))
        else @Suppress("DEPRECATION") startActivityAndCollapse(QuickEntryActivity.intent(this))
    }

    companion object {
        /** Android asks the user whether to add it. Before Android 13, they have to do it themselves. */
        @RequiresApi(Build.VERSION_CODES.TIRAMISU)
        fun offer(context: Context) = context.getSystemService(StatusBarManager::class.java).requestAddTileService(
            ComponentName(context, QuickEntryTile::class.java), Language.localized(context).getString(R.string.quick_entry),
            Icon.createWithResource(context, R.drawable.ic_add), context.mainExecutor,
        ) {}
    }
}
