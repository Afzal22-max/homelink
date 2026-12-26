package com.example.platform

import android.Manifest
import android.annotation.SuppressLint
import android.app.admin.DevicePolicyManager
import android.bluetooth.BluetoothManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.BatteryManager
import android.os.Build
import androidx.core.content.ContextCompat
import com.example.admin.HomeLinkDeviceAdminReceiver
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

data class DeviceTelemetrySnapshot(
    val deviceModel: String,
    val androidVersion: String,
    val batteryLevel: Int,
    val networkStatus: String,
    val online: Boolean,
    val gpsEnabled: Boolean,
    val bluetoothEnabled: Boolean,
    val isDeviceOwner: Boolean,
    val isDeviceAdmin: Boolean
)

data class PermissionSnapshot(
    val fineLocation: Boolean,
    val coarseLocation: Boolean,
    val microphone: Boolean,
    val camera: Boolean,
    val notifications: Boolean
) {
    val hasAnyLocation: Boolean get() = fineLocation || coarseLocation
}

data class CapturedLocation(
    val latitude: Double,
    val longitude: Double,
    val accuracyMeters: Double,
    val source: String,
    val epochMs: Long
)

class DeviceTelemetry(private val context: Context) {

    private val appContext = context.applicationContext

    fun readSnapshot(): DeviceTelemetrySnapshot {
        val battery = readBatteryLevel()
        val (online, netLabel) = readNetworkStatus()
        val gpsEnabled = isLocationServiceEnabled()
        val btEnabled = isBluetoothEnabled()
        val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
        val adminComponent = ComponentName(appContext, HomeLinkDeviceAdminReceiver::class.java)
        val isOwner = try {
            dpm?.isDeviceOwnerApp(appContext.packageName) == true
        } catch (_: Exception) {
            false
        }
        val isAdmin = try {
            dpm?.isAdminActive(adminComponent) == true
        } catch (_: Exception) {
            false
        }
        return DeviceTelemetrySnapshot(
            deviceModel = "${Build.MANUFACTURER.replaceFirstChar { it.uppercase() }} ${Build.MODEL}",
            androidVersion = "Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})",
            batteryLevel = battery,
            networkStatus = netLabel,
            online = online,
            gpsEnabled = gpsEnabled,
            bluetoothEnabled = btEnabled,
            isDeviceOwner = isOwner,
            isDeviceAdmin = isAdmin
        )
    }

    fun readPermissions(): PermissionSnapshot {
        fun granted(p: String) =
            ContextCompat.checkSelfPermission(appContext, p) == PackageManager.PERMISSION_GRANTED
        return PermissionSnapshot(
            fineLocation = granted(Manifest.permission.ACCESS_FINE_LOCATION),
            coarseLocation = granted(Manifest.permission.ACCESS_COARSE_LOCATION),
            microphone = granted(Manifest.permission.RECORD_AUDIO),
            camera = granted(Manifest.permission.CAMERA),
            notifications = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                granted(Manifest.permission.POST_NOTIFICATIONS)
            } else true
        )
    }

    fun readBatteryLevel(): Int {
        return try {
            val bm = appContext.getSystemService(Context.BATTERY_SERVICE) as? BatteryManager
            val pct = bm?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
            if (pct in 0..100) pct else {
                val intent = appContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
                val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            }
        } catch (_: Exception) {
            -1
        }
    }

    fun readNetworkStatus(): Pair<Boolean, String> {
        return try {
            val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
                ?: return false to "Offline"
            val network = cm.activeNetwork ?: return false to "Offline"
            val caps = cm.getNetworkCapabilities(network) ?: return false to "Offline"
            val connected = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            val label = when {
                !connected -> "Offline"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> "Wi-Fi"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> "Cellular"
                caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> "Ethernet"
                else -> "Connected"
            }
            connected to label
        } catch (_: Exception) {
            false to "Offline"
        }
    }

    fun isLocationServiceEnabled(): Boolean {
        return try {
            val lm = appContext.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        } catch (_: Exception) {
            false
        }
    }

    private fun isBluetoothEnabled(): Boolean {
        return try {
            val bm = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
            bm?.adapter?.isEnabled == true
        } catch (_: Exception) {
            false
        }
    }

    fun tryLockDeviceIfAllowed(): Boolean {
        return try {
            val dpm = appContext.getSystemService(Context.DEVICE_POLICY_SERVICE) as? DevicePolicyManager
                ?: return false
            val adminComponent = ComponentName(appContext, HomeLinkDeviceAdminReceiver::class.java)
            if (dpm.isDeviceOwnerApp(appContext.packageName) || dpm.isAdminActive(adminComponent)) {
                dpm.lockNow()
                true
            } else {
                false
            }
        } catch (_: Exception) {
            false
        }
    }

    @SuppressLint("MissingPermission")
    suspend fun fetchCurrentLocation(): CapturedLocation? {
        val perms = readPermissions()
        if (!perms.hasAnyLocation) return null
        if (!isLocationServiceEnabled()) return null

        val fusedClient = LocationServices.getFusedLocationProviderClient(appContext)
        val priority = if (perms.fineLocation) {
            Priority.PRIORITY_HIGH_ACCURACY
        } else {
            Priority.PRIORITY_BALANCED_POWER_ACCURACY
        }

        val current: Location? = suspendCancellableCoroutine { cont ->
            val cts = CancellationTokenSource()
            cont.invokeOnCancellation { cts.cancel() }
            try {
                fusedClient.getCurrentLocation(priority, cts.token)
                    .addOnSuccessListener { loc ->
                        if (cont.isActive) cont.resume(loc)
                    }
                    .addOnFailureListener {
                        if (cont.isActive) cont.resume(null)
                    }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

        val finalLoc: Location? = current ?: suspendCancellableCoroutine<Location?> { cont ->
            try {
                fusedClient.lastLocation
                    .addOnSuccessListener { loc: Location? -> if (cont.isActive) cont.resume(loc) }
                    .addOnFailureListener { if (cont.isActive) cont.resume(null) }
            } catch (_: Exception) {
                if (cont.isActive) cont.resume(null)
            }
        }

        return finalLoc?.let {
            val source = when {
                it.provider == LocationManager.GPS_PROVIDER -> "GPS"
                it.provider == LocationManager.NETWORK_PROVIDER -> "NETWORK"
                else -> "FUSED"
            }
            CapturedLocation(
                latitude = it.latitude,
                longitude = it.longitude,
                accuracyMeters = it.accuracy.toDouble().coerceAtLeast(1.0),
                source = source,
                epochMs = if (it.time > 0L) it.time else System.currentTimeMillis()
            )
        }
    }
}
