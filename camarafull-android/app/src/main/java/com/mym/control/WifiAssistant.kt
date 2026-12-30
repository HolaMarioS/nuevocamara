package com.mym.control

import android.annotation.SuppressLint
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiConfiguration
import android.net.wifi.WifiManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

data class WifiNetworkInfo(val ssid: String, val rssi: Int, val secured: Boolean)

object WifiAssistant {
    @Volatile
    internal var heldCallback: ConnectivityManager.NetworkCallback? = null
    @Volatile
    internal var heldRequest: NetworkRequest? = null

    fun isLocationEnabled(context: Context): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= 28) {
                val lm = context.getSystemService(Context.LOCATION_SERVICE) as LocationManager
                lm.isLocationEnabled
            } else {
                Settings.Secure.getInt(context.contentResolver, Settings.Secure.LOCATION_MODE, 0) != 0
            }
        } catch (_: Throwable) {
            false
        }
    }

    fun currentSsid(context: Context): String? {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val raw = wm.connectionInfo?.ssid ?: return null
            val s = raw.trim('"')
            if (s.isEmpty() || s == "<unknown ssid>" || s == "0x") null else s
        } catch (_: Throwable) {
            null
        }
    }

    fun currentWifiIp(context: Context): String? {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            val ip = wm.connectionInfo?.ipAddress ?: 0
            if (ip == 0) null else "${ip and 0xff}.${(ip shr 8) and 0xff}.${(ip shr 16) and 0xff}.${(ip shr 24) and 0xff}"
        } catch (_: Throwable) {
            null
        }
    }

    fun currentWifiFrequency(context: Context): Int {
        return try {
            val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            @Suppress("DEPRECATION")
            wm.connectionInfo?.frequency ?: 0
        } catch (_: Throwable) {
            0
        }
    }

    fun localIpv4Addresses(): List<String> {
        val out = ArrayList<String>()
        try {
            val ifaces = java.net.NetworkInterface.getNetworkInterfaces() ?: return out
            for (nif in ifaces) {
                if (!nif.isUp || nif.isLoopback) continue
                for (ia in nif.interfaceAddresses) {
                    val a = ia.address
                    if (a is java.net.Inet4Address && !a.isLoopbackAddress) out.add(a.hostAddress ?: continue)
                }
            }
        } catch (_: Throwable) {
        }
        return out.distinct()
    }

    fun findWifiNetwork(context: Context): Network? {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            val active = cm.activeNetwork
            if (active != null) {
                val caps = cm.getNetworkCapabilities(active)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                ) return active
            }
            for (n in cm.allNetworks) {
                val caps = cm.getNetworkCapabilities(n) ?: continue
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) &&
                    !caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                ) return n
            }
            null
        } catch (_: Throwable) {
            null
        }
    }

    /**
     * Makes the selected WiFi network the process default (API 23+). This is what makes
     * UDP broadcast discovery and FTP work on Android 7 when mobile data is active or a VPN
     * is installed; the camera has no Internet, so Android would otherwise prefer mobile data.
     */
    fun bindProcessToNetwork(context: Context, network: Network?) {
        try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.bindProcessToNetwork(network)
        } catch (_: Throwable) {
        }
    }

    fun connectToAp(context: Context, ssid: String, password: String, timeoutMs: Long = 30000, log: (String) -> Unit): Network? =
        connectToCameraAp(context, ssid, password, timeoutMs, log)

    fun hasVpn(context: Context): Boolean {
        return try {
            val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
            cm.allNetworks.any { n ->
                cm.getNetworkCapabilities(n)?.hasTransport(NetworkCapabilities.TRANSPORT_VPN) == true
            }
        } catch (_: Throwable) {
            false
        }
    }

    /** Asynchronous Wi-Fi scan for the camera AP picker. Requires location permission on Android 7-12. */
    @SuppressLint("MissingPermission")
    fun scan(context: Context, timeoutMs: Long = 9000, done: (List<WifiNetworkInfo>) -> Unit) {
        val app = context.applicationContext
        val wm = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val handler = Handler(Looper.getMainLooper())
        val finished = AtomicReference(false)
        val results = AtomicReference<List<WifiNetworkInfo>>(emptyList())
        var receiver: BroadcastReceiver? = null
        val finish = {
            if (finished.compareAndSet(false, true)) {
                try {
                    receiver?.let { app.unregisterReceiver(it) }
                } catch (_: Throwable) {
                }
                handler.post { done(results.get()) }
            }
        }
        try {
            receiver = object : BroadcastReceiver() {
                override fun onReceive(c: Context?, intent: Intent?) {
                    val list = collectScanResults(wm)
                    if (list.isNotEmpty()) {
                        results.set(list)
                        finish()
                    }
                }
            }
            app.registerReceiver(receiver, IntentFilter(WifiManager.SCAN_RESULTS_AVAILABLE_ACTION))
            @Suppress("DEPRECATION")
            wm.startScan()
            handler.postDelayed({
                results.set(collectScanResults(wm))
                finish()
            }, timeoutMs)
        } catch (e: Throwable) {
            handler.postDelayed({ finish() }, 200)
        }
    }

    @SuppressLint("MissingPermission")
    private fun collectScanResults(wm: WifiManager): List<WifiNetworkInfo> {
        return try {
            @Suppress("DEPRECATION")
            wm.scanResults
                .filter { it.SSID != null && it.SSID.isNotBlank() }
                .map { WifiNetworkInfo(it.SSID, it.level, it.capabilities.contains("WPA") || it.capabilities.contains("WEP")) }
                .distinctBy { it.ssid }
                .sortedWith(compareByDescending<WifiNetworkInfo> { it.ssid.startsWith("CAM_", ignoreCase = true) }.thenByDescending { it.rssi })
        } catch (_: Throwable) {
            emptyList()
        }
    }

    /**
     * Connects the phone to the camera's Wi-Fi AP and returns the Network to bind camera sockets to.
     * Android 10+ uses WifiNetworkSpecifier; Android 7-9 uses the legacy addNetwork path.
     */
    fun connectToCameraAp(
        context: Context,
        ssid: String,
        password: String,
        timeoutMs: Long = 30000,
        log: (String) -> Unit
    ): Network? {
        val app = context.applicationContext
        val cleanSsid = ssid.trim()
        if (cleanSsid.isEmpty()) return findWifiNetwork(app)
        if (currentSsid(app) == cleanSsid) {
            log("Ya conectado a la WiFi $cleanSsid.")
            return findWifiNetwork(app)
        }
        if (Build.VERSION.SDK_INT >= 29) {
            return WifiModern.connect(app, cleanSsid, password, timeoutMs, log)
        }
        return connectLegacy(app, cleanSsid, password, timeoutMs, log)
    }

    @SuppressLint("MissingPermission")
    @Suppress("DEPRECATION")
    private fun connectLegacy(app: Context, ssid: String, password: String, timeoutMs: Long, log: (String) -> Unit): Network? {
        val wm = app.getSystemService(Context.WIFI_SERVICE) as WifiManager
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        try {
            if (!wm.isWifiEnabled) {
                log("Activando WiFi…")
                wm.isWifiEnabled = true
                Thread.sleep(1500)
            }
            val target = WifiConfiguration()
            target.SSID = "\"$ssid\""
            if (password.isEmpty()) {
                target.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.NONE)
            } else {
                target.preSharedKey = "\"$password\""
                target.allowedKeyManagement.set(WifiConfiguration.KeyMgmt.WPA_PSK)
                target.allowedProtocols.set(WifiConfiguration.Protocol.RSN)
                target.allowedProtocols.set(WifiConfiguration.Protocol.WPA)
                target.allowedPairwiseCiphers.set(WifiConfiguration.PairwiseCipher.CCMP)
                target.allowedPairwiseCiphers.set(WifiConfiguration.PairwiseCipher.TKIP)
                target.allowedGroupCiphers.set(WifiConfiguration.GroupCipher.CCMP)
                target.allowedGroupCiphers.set(WifiConfiguration.GroupCipher.TKIP)
            }
            var netId = -1
            val configured = try {
                wm.configuredNetworks ?: emptyList()
            } catch (_: Throwable) {
                emptyList()
            }
            for (c in configured) {
                if (c.SSID != null && c.SSID.trim('"') == ssid) {
                    netId = c.networkId
                    wm.updateNetwork(target.apply { networkId = c.networkId })
                    break
                }
            }
            if (netId == -1) netId = wm.addNetwork(target)
            if (netId == -1) {
                log("Android rechazó la configuración WiFi para $ssid.")
                return null
            }
            log("Conectando a la red de la cámara $ssid…")
            try {
                wm.disconnect()
            } catch (_: Throwable) {
            }
            wm.enableNetwork(netId, true)
            wm.reconnect()

            // Keep this Wi-Fi network requested even when it has no Internet.
            val networkRef = AtomicReference<Network?>(null)
            val latch = CountDownLatch(1)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    networkRef.set(network)
                    latch.countDown()
                }

                override fun onLost(network: Network) {
                    if (networkRef.get() == network) networkRef.set(null)
                }
            }
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .build()
            try {
                cm.requestNetwork(request, callback)
                heldCallback = callback
                heldRequest = request
            } catch (e: Throwable) {
                log("No se pudo solicitar la red WiFi: ${e.message}")
            }

            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                if (currentSsid(app) == ssid) {
                    val net = networkRef.get() ?: findWifiNetwork(app)
                    if (net != null) {
                        log("Conectado a $ssid (IP ${currentWifiIp(app) ?: "?"}).")
                        return net
                    }
                }
                try {
                    latch.await(400, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                }
            }
            log("No se pudo conectar a $ssid. Comprueba la contraseña del AP o conéctate manualmente.")
            return null
        } catch (e: Throwable) {
            log("Error WiFi: ${e.message}")
            return null
        }
    }

    /** Releases the pending Wi-Fi request/specifier held for the camera AP. Keep it until disconnect. */
    fun releaseNetwork(context: Context) {
        val cb = heldCallback
        heldCallback = null
        heldRequest = null
        if (cb != null) {
            try {
                val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
                cm.unregisterNetworkCallback(cb)
            } catch (_: Throwable) {
            }
        }
    }
}
