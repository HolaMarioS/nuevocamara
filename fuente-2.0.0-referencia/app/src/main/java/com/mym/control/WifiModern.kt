package com.mym.control

import android.annotation.SuppressLint
import android.annotation.TargetApi
import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.net.wifi.WifiNetworkSpecifier
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/** Android 10+ Wi-Fi AP connection using WifiNetworkSpecifier (kept in its own class so Android 7 never loads it). */
@TargetApi(29)
object WifiModern {
    @SuppressLint("MissingPermission")
    fun connect(app: Context, ssid: String, password: String, timeoutMs: Long, log: (String) -> Unit): Network? {
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        try {
            val specBuilder = WifiNetworkSpecifier.Builder().setSsid(ssid)
            if (password.isNotEmpty()) specBuilder.setWpa2Passphrase(password)
            val specifier = specBuilder.build()
            val request = NetworkRequest.Builder()
                .addTransportType(NetworkCapabilities.TRANSPORT_WIFI)
                .removeCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                .setNetworkSpecifier(specifier)
                .build()
            val networkRef = AtomicReference<Network?>(null)
            val latch = CountDownLatch(1)
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    networkRef.set(network)
                    latch.countDown()
                }

                override fun onUnavailable() {
                    latch.countDown()
                }
            }
            log("Solicitando conexión WiFi a $ssid (acepta el aviso del sistema)…")
            cm.requestNetwork(request, callback, timeoutMs.toInt())
            WifiAssistant.heldCallback = callback
            WifiAssistant.heldRequest = request
            val ok = latch.await(timeoutMs + 2000, TimeUnit.MILLISECONDS)
            val net = networkRef.get()
            if (ok && net != null) {
                log("Conectado a la WiFi de la cámara $ssid.")
                return net
            }
            log("La conexión WiFi a $ssid no se completó.")
            return null
        } catch (e: Throwable) {
            log("No se pudo conectar a la WiFi $ssid: ${e.message}")
            return null
        }
    }
}
