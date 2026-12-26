package com.example.admin

import android.app.admin.DeviceAdminReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class HomeLinkDeviceAdminReceiver : DeviceAdminReceiver() {
    override fun onEnabled(context: Context, intent: Intent) {
        Log.i("HomeLinkAdmin", "Device admin explicitly enabled by user.")
    }

    override fun onDisabled(context: Context, intent: Intent) {
        Log.i("HomeLinkAdmin", "Device admin disabled by user.")
    }
}
