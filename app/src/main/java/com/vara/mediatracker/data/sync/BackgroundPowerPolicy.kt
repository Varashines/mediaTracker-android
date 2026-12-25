package com.vara.mediatracker.data.sync

import android.content.Context
import android.os.Build
import android.os.PowerManager

/** Defers background sync/enrichment/badge work in battery saver or significant thermal load. */
object BackgroundPowerPolicy {
    fun shouldDefer(context: Context): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return false
        if (pm.isPowerSaveMode) return true
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            pm.currentThermalStatus >= PowerManager.THERMAL_STATUS_MODERATE
        ) {
            return true
        }
        return false
    }
}
