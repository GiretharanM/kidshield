package com.example.kidshieldapp.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

/**
 * Starts [AppMonitorService] automatically when the device boots.
 *
 * Requires `RECEIVE_BOOT_COMPLETED` permission in the manifest.
 */
class BootReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "KidShield-Boot"
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d(TAG, "Device booted — starting AppMonitorService")
            AppMonitorService.start(context)
        }
    }
}
