package com.mym.control

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.Context
import android.os.Handler
import android.os.Looper
import java.util.UUID

object BleScanner {
    private val YI_SERVICE: UUID = UUID.fromString("0000a201-0000-1000-8000-00805f9b34fb")

    @SuppressLint("MissingPermission")
    fun scan(context: Context, timeoutMs: Long = 8000, log: (String) -> Unit, done: (List<String>) -> Unit) {
        val app = context.applicationContext
        val manager = app.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        val adapter: BluetoothAdapter? = manager?.adapter
        if (adapter == null) {
            log("Este teléfono no tiene Bluetooth.")
            done(emptyList())
            return
        }
        if (!adapter.isEnabled) {
            log("Bluetooth desactivado; actívalo para buscar el anuncio BLE CAM_…")
            done(emptyList())
            return
        }
        val found = LinkedHashMap<String, String>()
        val handler = Handler(Looper.getMainLooper())
        @Suppress("DEPRECATION")
        val callback = object : BluetoothAdapter.LeScanCallback {
            override fun onLeScan(device: android.bluetooth.BluetoothDevice?, rssi: Int, scanRecord: ByteArray?) {
                val dev = device ?: return
                val name = try {
                    dev.name
                } catch (_: Throwable) {
                    null
                } ?: return
                if (name.startsWith("CAM_", ignoreCase = true)) {
                    val line = "$name · ${dev.address} · RSSI $rssi dBm"
                    if (!found.containsKey(dev.address)) {
                        found[dev.address] = line
                        log("BLE: $line · servicio $YI_SERVICE")
                    }
                }
            }
        }
        try {
            log("Escaneando Bluetooth LE durante ${timeoutMs / 1000} s…")
            @Suppress("DEPRECATION")
            adapter.startLeScan(arrayOf(YI_SERVICE), callback)
            handler.postDelayed({
                try {
                    @Suppress("DEPRECATION")
                    adapter.stopLeScan(callback)
                } catch (_: Throwable) {
                }
                val list = found.values.toList()
                log(if (list.isEmpty()) "No se encontraron anuncios BLE CAM_." else "BLE: ${list.size} cámara(s) YI detectada(s).")
                done(list)
            }, timeoutMs)
        } catch (e: Throwable) {
            log("No se pudo escanear BLE: ${e.message}")
            done(emptyList())
        }
    }
}
