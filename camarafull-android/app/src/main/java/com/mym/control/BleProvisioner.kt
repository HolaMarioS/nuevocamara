package com.mym.control

import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.ParcelUuid
import org.json.JSONObject
import java.util.UUID
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Official YI IoT camera BLE provisioning profile (com.yunyi.smartcamera):
 *  - advertisement scan service: 0000A201-...
 *  - GATT service: 0000AE00-..., write: 0000AE01-..., notify: 0000AE02-... (CCCD 2902)
 *  - JSON over UTF-8: {"type":"getInfo"}, {"ssid":"...","pwd":"...","encry":1}
 *  - WiFi response: {"type":"wifi","state":"success"}.
 * This is the same official path used to wake WiFi and join a 2.4 GHz router.
 */
object BleProvisioner {
    val SCAN_SERVICE: UUID = UUID.fromString("0000a201-0000-1000-8000-00805f9b34fb")
    val GATT_SERVICE: UUID = UUID.fromString("0000AE00-0000-1000-8000-00805f9b34fb")
    val WRITE_CHAR: UUID = UUID.fromString("0000AE01-0000-1000-8000-00805f9b34fb")
    val NOTIFY_CHAR: UUID = UUID.fromString("0000AE02-0000-1000-8000-00805f9b34fb")
    val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")

    data class BleDevice(val name: String, val address: String, val rssi: Int)
    data class WifiResult(val ok: Boolean, val state: String, val message: String, val raw: String)

    fun buildWifiJson(ssid: String, password: String): String {
        return JSONObject()
            .put("ssid", ssid)
            .put("pwd", password)
            .put("encry", if (password.isNotEmpty()) 1 else 0)
            .toString()
    }

    fun wifiStateFromResponse(text: String): String? {
        return try {
            val o = JSONObject(text)
            if (o.optString("type", "") == "wifi") o.optString("state", "") else null
        } catch (_: Throwable) {
            null
        }
    }

    private fun adapter(context: Context): BluetoothAdapter? {
        val manager = context.applicationContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
        return manager?.adapter ?: BluetoothAdapter.getDefaultAdapter()
    }

    @SuppressLint("MissingPermission")
    fun scan(context: Context, timeoutMs: Long = 8000, log: (String) -> Unit): List<BleDevice> {
        val ad = adapter(context) ?: run {
            log("Este teléfono no tiene Bluetooth.")
            return emptyList()
        }
        if (!ad.isEnabled) {
            log("Bluetooth está desactivado. Actívalo para despertar la cámara.")
            return emptyList()
        }
        val found = LinkedHashMap<String, BleDevice>()
        val main = Handler(Looper.getMainLooper())
        val done = CountDownLatch(1)
        val scanner = try { ad.bluetoothLeScanner } catch (e: Throwable) {
            log("Sin permiso o Bluetooth LE no disponible: ${e.message}")
            return emptyList()
        }
        val startLatch = CountDownLatch(1)
        if (scanner != null) {
            val callback = object : ScanCallback() {
                override fun onScanResult(callbackType: Int, result: ScanResult?) {
                    val dev = result?.device ?: return
                    val name = try {
                        dev.name ?: ""
                    } catch (_: Throwable) {
                        ""
                    }
                    val address = dev.address ?: return
                    val label = name.ifBlank { "(sin nombre)" }
                    val prev = found[address]
                    if (prev == null || result.rssi > prev.rssi) {
                        found[address] = BleDevice(label, address, result.rssi)
                        log("BLE: $label · $address · RSSI ${result.rssi} dBm")
                    }
                }

                override fun onScanFailed(errorCode: Int) {
                    log("Escaneo BLE falló (código $errorCode)")
                    done.countDown()
                }
            }
            main.post {
                try {
                    val filters = listOf(
                        ScanFilter.Builder().setServiceUuid(ParcelUuid(SCAN_SERVICE)).build()
                    )
                    val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
                    scanner.startScan(filters, settings, callback)
                    log("Escaneando BLE (servicio 0000a201) durante ${timeoutMs / 1000} s…")
                } catch (e: Throwable) {
                    log("No se pudo iniciar escaneo BLE: ${e.message}")
                    done.countDown()
                } finally {
                    startLatch.countDown()
                }
            }
            try {
                startLatch.await(2, TimeUnit.SECONDS)
            } catch (_: InterruptedException) {
            }
            try {
                done.await(timeoutMs, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
            }
            main.post {
                try {
                    scanner.stopScan(callback)
                } catch (_: Throwable) {
                }
            }
        } else {
            // API 24 fallback (also works on older devices)
            @Suppress("DEPRECATION")
            val cb = object : BluetoothAdapter.LeScanCallback {
                override fun onLeScan(device: BluetoothDevice?, rssi: Int, scanRecord: ByteArray?) {
                    val dev = device ?: return
                    val name = try {
                        dev.name ?: ""
                    } catch (_: Throwable) {
                        ""
                    }
                    val address = dev.address ?: return
                    val label = name.ifBlank { "(sin nombre)" }
                    val prev = found[address]
                    if (prev == null || rssi > prev.rssi) {
                        found[address] = BleDevice(label, address, rssi)
                        log("BLE: $label · $address · RSSI $rssi dBm")
                    }
                }
            }
            try {
                @Suppress("DEPRECATION")
                ad.startLeScan(arrayOf(SCAN_SERVICE), cb)
                Thread.sleep(timeoutMs)
                @Suppress("DEPRECATION")
                ad.stopLeScan(cb)
            } catch (e: Throwable) {
                log("Escaneo BLE falló: ${e.message}")
            }
        }
        val out = found.values.sortedWith(
            compareByDescending<BleDevice> { it.name.startsWith("CAM_", true) || it.name.startsWith("M", false) }
                .thenByDescending { it.rssi }
        )
        if (out.isEmpty()) log("No se encontraron cámaras BLE (servicio 0000a201).")
        return out
    }

    @SuppressLint("MissingPermission")
    fun sendWifi(context: Context, address: String, ssid: String, password: String, timeoutMs: Long = 18000, log: (String) -> Unit): WifiResult {
        val ad = adapter(context) ?: return WifiResult(false, "", "Sin Bluetooth", "")
        if (!ad.isEnabled) return WifiResult(false, "", "Bluetooth desactivado", "")
        val device = try {
            ad.getRemoteDevice(address)
        } catch (e: Throwable) {
            return WifiResult(false, "", "Dirección BLE inválida: ${e.message}", "")
        }
        val queue = LinkedBlockingQueue<String>()
        val notifyReady = CountDownLatch(1)
        val connected = CountDownLatch(1)
        val gattRef = AtomicReference<BluetoothGatt?>(null)
        val writeRef = AtomicReference<BluetoothGattCharacteristic?>(null)
        val notifyRef = AtomicReference<BluetoothGattCharacteristic?>(null)
        val mtuLatch = CountDownLatch(1)
        val discoverStarted = java.util.concurrent.atomic.AtomicBoolean(false)
        fun discoverOnce(g: BluetoothGatt?) {
            if (g == null) return
            if (discoverStarted.compareAndSet(false, true)) {
                try { g.discoverServices() } catch (_: Throwable) {}
            }
        }

        val cb = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt?, status: Int, newState: Int) {
                if (newState == BluetoothProfile.STATE_CONNECTED) {
                    log("BLE conectado a $address; negociando MTU…")
                    gattRef.set(gatt)
                    try {
                        gatt?.requestMtu(512)
                    } catch (_: Throwable) {
                        mtuLatch.countDown()
                    }
                    connected.countDown()
                } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                    connected.countDown()
                }
            }

            override fun onMtuChanged(gatt: BluetoothGatt?, mtu: Int, status: Int) {
                log("BLE MTU=$mtu (estado $status)")
                mtuLatch.countDown()
                discoverOnce(gatt)
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt?, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS || gatt == null) {
                    log("BLE discoverServices falló: $status")
                    notifyReady.countDown()
                    return
                }
                val services = gatt.services ?: emptyList()
                var service: BluetoothGattService? = try {
                    gatt.getService(GATT_SERVICE)
                } catch (_: Throwable) {
                    null
                }
                var write: BluetoothGattCharacteristic? = null
                var notify: BluetoothGattCharacteristic? = null
                if (service != null) {
                    write = try { service.getCharacteristic(WRITE_CHAR) } catch (_: Throwable) { null }
                    notify = try { service.getCharacteristic(NOTIFY_CHAR) } catch (_: Throwable) { null }
                    if (write == null) write = service.characteristics.firstOrNull { (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0 }
                    if (notify == null) notify = service.characteristics.firstOrNull { (it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0 }
                }
                if (write == null || notify == null) {
                    // Fallback: any service exposing AE01/AE02 or a writable+notifiable pair
                    for (s in services) {
                        if (write == null) write = s.characteristics.firstOrNull { it.uuid == WRITE_CHAR || (it.properties and (BluetoothGattCharacteristic.PROPERTY_WRITE or BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE)) != 0 }
                        if (notify == null) notify = s.characteristics.firstOrNull { it.uuid == NOTIFY_CHAR || (it.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0 }
                    }
                }
                log("BLE GATT: servicios=${services.size} write=${write?.uuid} notify=${notify?.uuid}")
                if (write == null) {
                    notifyReady.countDown()
                    return
                }
                writeRef.set(write)
                notifyRef.set(notify)
                if (notify != null) {
                    try {
                        gatt.setCharacteristicNotification(notify, true)
                        val desc = notify.getDescriptor(CCCD)
                        if (desc != null) {
                            val value = if ((notify.properties and BluetoothGattCharacteristic.PROPERTY_INDICATE) != 0)
                                BluetoothGattDescriptor.ENABLE_INDICATION_VALUE else BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                            desc.value = value
                            gatt.writeDescriptor(desc)
                        } else {
                            notifyReady.countDown()
                        }
                    } catch (e: Throwable) {
                        log("BLE notify error: ${e.message}")
                        notifyReady.countDown()
                    }
                } else {
                    notifyReady.countDown()
                }
            }

            override fun onDescriptorWrite(gatt: BluetoothGatt?, descriptor: BluetoothGattDescriptor?, status: Int) {
                if (descriptor?.uuid == CCCD) {
                    log("BLE CCCD write status=$status")
                    notifyReady.countDown()
                }
            }

            override fun onCharacteristicChanged(gatt: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?) {
                val value = characteristic?.value ?: return
                val text = String(value, Charsets.UTF_8)
                log("BLE RX: $text")
                queue.offer(text)
            }

            override fun onCharacteristicWrite(gatt: BluetoothGatt?, characteristic: BluetoothGattCharacteristic?, status: Int) {
                if (status != BluetoothGatt.GATT_SUCCESS) log("BLE write status=$status")
            }
        }

        var gatt: BluetoothGatt? = null
        try {
            gatt = if (Build.VERSION.SDK_INT >= 23) {
                device.connectGatt(context.applicationContext, false, cb, BluetoothDevice.TRANSPORT_LE)
            } else {
                device.connectGatt(context.applicationContext, false, cb)
            }
            if (gatt == null) return WifiResult(false, "", "No se pudo abrir GATT", "")
            if (!connected.await(8, TimeUnit.SECONDS)) return WifiResult(false, "", "Tiempo agotado conectando BLE", "")
            // Give requestMtu a moment, then discover services even if onMtuChanged is not delivered.
            try {
                mtuLatch.await(1200, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
            }
            // If onMtuChanged wasn't called, discover manually.
            if (mtuLatch.count > 0) {
                discoverOnce(gatt)
            }
            if (!notifyReady.await(6, TimeUnit.SECONDS)) {
                log("BLE: no se pudo habilitar notificación; se intenta escribir igualmente.")
            }
            val write = writeRef.get() ?: return WifiResult(false, "", "La cámara no expone característica de escritura BLE", "")
            // getInfo first
            writeJson(gatt, write, "{\"type\":\"getInfo\"}", log)
            try {
                val info = queue.poll(2500, TimeUnit.MILLISECONDS)
                if (info != null) log("BLE getInfo: $info")
            } catch (_: InterruptedException) {
            }
            queue.clear()
            val encry = if (password.isNotEmpty()) 1 else 0
            val json = buildWifiJson(ssid, password)
            log("BLE TX WiFi: ssid=$ssid encry=$encry bytes=${json.toByteArray().size}")
            if (!writeJson(gatt, write, json, log)) {
                return WifiResult(false, "", "No se pudo escribir la configuración WiFi por BLE", "")
            }
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastRaw = ""
            while (System.currentTimeMillis() < deadline) {
                val text = try {
                    queue.poll(500, TimeUnit.MILLISECONDS)
                } catch (_: InterruptedException) {
                    null
                } ?: continue
                lastRaw = text
                val st = wifiStateFromResponse(text)
                if (st != null) {
                    val state = st
                    if (state == "success") {
                        return WifiResult(true, state, "WiFi aceptado por la cámara (BLE)", text)
                    }
                    return WifiResult(false, state, "La cámara rechazó el WiFi (estado BLE: $state)", text)
                }
            }
            return WifiResult(false, "", "Sin respuesta WiFi por BLE tras ${timeoutMs / 1000} s", lastRaw)
        } catch (e: SecurityException) {
            return WifiResult(false, "", "Permiso Bluetooth denegado: ${e.message}", "")
        } catch (e: Throwable) {
            return WifiResult(false, "", "Error BLE: ${e.message}", "")
        } finally {
            try {
                gatt?.disconnect()
            } catch (_: Throwable) {
            }
            try {
                gatt?.close()
            } catch (_: Throwable) {
            }
        }
    }

    @SuppressLint("MissingPermission")
    private fun writeJson(gatt: BluetoothGatt, ch: BluetoothGattCharacteristic, json: String, log: (String) -> Unit): Boolean {
        return try {
            val noResp = (ch.properties and BluetoothGattCharacteristic.PROPERTY_WRITE_NO_RESPONSE) != 0
            ch.writeType = if (noResp) BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE else BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            ch.value = json.toByteArray(Charsets.UTF_8)
            val ok = gatt.writeCharacteristic(ch)
            log("BLE writeCharacteristic(${json.take(80)}) -> $ok")
            ok
        } catch (e: Throwable) {
            log("BLE write error: ${e.message}")
            false
        }
    }
}
