package com.bucky.companion.android

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Bundle
import android.os.Looper
import androidx.core.content.ContextCompat
import com.bucky.companion.data.AppLog
import com.bucky.companion.emergency.LocationPort
import com.bucky.companion.net.Fix

/** Where the phone is, from the GPS and from the network, whichever is better: no Google Play Services needed. Fixes are reported as they come, as often as the phone can give them. */
@SuppressLint("MissingPermission")
class PhoneLocation(private val context: Context) : LocationPort {
    private val lm = context.getSystemService(LocationManager::class.java)
    @Volatile private var last: Fix? = null
    private var listener: LocationListener? = null

    private fun allowed() = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    private fun consider(loc: Location, onFix: ((Fix) -> Unit)?) {
        val f = Fix(loc.latitude, loc.longitude, if (loc.hasAccuracy()) loc.accuracy.toDouble() else null, if (loc.time > 0) loc.time else System.currentTimeMillis())
        if (better(f, last)) { last = f; onFix?.invoke(f) }
    }

    @Synchronized override fun start(onFix: (Fix) -> Unit) {
        if (listener != null) return
        if (!allowed()) { AppLog.add("location", "no permission: the alert will go without a place"); return }
        val l = object : LocationListener {
            override fun onLocationChanged(location: Location) = consider(location, onFix)
            @Deprecated("old platforms still call it") override fun onStatusChanged(provider: String?, status: Int, extras: Bundle?) {}
            override fun onProviderEnabled(provider: String) {}
            override fun onProviderDisabled(provider: String) {}
        }
        listener = l
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) {
            try {
                if (lm.isProviderEnabled(p)) {
                    lm.requestLocationUpdates(p, 2_000L, 0f, l, Looper.getMainLooper())
                    lm.getLastKnownLocation(p)?.let { consider(it, onFix) }
                }
            } catch (e: Exception) {
                AppLog.add("location", "$p: ${e.message}")
            }
        }
    }

    @Synchronized override fun stop() {
        listener?.let { try { lm.removeUpdates(it) } catch (e: Exception) { /* gone already */ } }
        listener = null
    }

    override fun lastFix() = last

    companion object {
        /** A newer fix replaces an older one if it is not much less accurate, or the older one is stale. */
        fun better(new: Fix, old: Fix?): Boolean {
            if (old == null) return true
            if (new.atMs - old.atMs > 30_000) return true
            val a = new.accuracyM ?: return false
            val b = old.accuracyM ?: return true
            return a <= b * 1.2 && new.atMs >= old.atMs
        }
    }
}
