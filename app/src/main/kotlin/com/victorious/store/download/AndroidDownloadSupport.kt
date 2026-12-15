package com.victorious.store.download

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities

/** Reads the current network from ConnectivityManager. "Unmetered" is what Android calls NOT_METERED (normal Wi-Fi). */
class AndroidNetworkProvider(context: Context) : NetworkProvider {
    private val cm = context.applicationContext.getSystemService(ConnectivityManager::class.java)

    override fun current(): NetworkKind {
        val network = cm.activeNetwork ?: return NetworkKind.None
        val caps = cm.getNetworkCapabilities(network) ?: return NetworkKind.None
        if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)) return NetworkKind.None
        return if (caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)) NetworkKind.Unmetered else NetworkKind.Metered
    }
}

/** Download settings kept on the device only. */
class SharedPrefsDownloadPrefs(context: Context) : DownloadPrefs {
    private val prefs = context.applicationContext.getSharedPreferences("download_settings", Context.MODE_PRIVATE)

    override var requireWifi: Boolean
        get() = prefs.getBoolean(KEY_REQUIRE_WIFI, false)
        set(value) {
            prefs.edit().putBoolean(KEY_REQUIRE_WIFI, value).apply()
        }

    private companion object {
        const val KEY_REQUIRE_WIFI = "require_wifi"
    }
}
