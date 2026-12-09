package com.karoocockpit.extension

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.karoocockpit.data.CockpitRideRepository

/**
 * Receives tap PendingIntents from the Karoo RemoteViews tile overlay in Normal Ride mode
 * and forwards them to [CockpitRideRepository.onTileTapped].
 */
class CockpitTileActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != ACTION_TAP_TILE) return
        val slotIndex = intent.getIntExtra(EXTRA_SLOT_INDEX, -1)
        if (slotIndex in 0..5) {
            CockpitRideRepository.getInstance(context).onTileTapped(slotIndex)
        }
    }

    companion object {
        const val ACTION_TAP_TILE = "com.karoocockpit.action.TAP_TILE"
        const val EXTRA_SLOT_INDEX = "extra_slot_index"
    }
}
