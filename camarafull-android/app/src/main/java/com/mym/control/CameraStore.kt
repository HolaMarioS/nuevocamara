package com.mym.control

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

data class LinkedCamera(
    val id: String,
    val name: String,
    val did: String = "",
    val uidText: String = "",
    val uidHex: String = "",
    val cameraSsid: String = "",
    val ip: String = "",
    val port: Int = 0,
    val p2pKey: String = "",
    val homeSsid: String = "",
    val lastSeen: Long = 0,
    val status: String = "",
    val active: Boolean = false
)

/** Persistent list of cameras linked to the user's home WiFi (filled by the multi-camera bridge). */
object CameraStore {
    private const val PREFS = "mym_cameras_v1"
    private const val KEY_LIST = "cameras"
    private val lock = Any()

    private fun prefs(context: Context) = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun load(context: Context): List<LinkedCamera> {
        synchronized(lock) {
            val raw = prefs(context).getString(KEY_LIST, "") ?: ""
            if (raw.isBlank()) return emptyList()
            return try {
                val arr = JSONArray(raw)
                val out = ArrayList<LinkedCamera>(arr.length())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    out.add(
                        LinkedCamera(
                            id = o.optString("id"),
                            name = o.optString("name"),
                            did = o.optString("did"),
                            uidText = o.optString("uidText"),
                            uidHex = o.optString("uidHex"),
                            cameraSsid = o.optString("cameraSsid"),
                            ip = o.optString("ip"),
                            port = o.optInt("port"),
                            p2pKey = o.optString("p2pKey"),
                            homeSsid = o.optString("homeSsid"),
                            lastSeen = o.optLong("lastSeen"),
                            status = o.optString("status"),
                            active = o.optBoolean("active")
                        )
                    )
                }
                out
            } catch (_: Throwable) {
                emptyList()
            }
        }
    }

    private fun saveLocked(context: Context, list: List<LinkedCamera>) {
        val arr = JSONArray()
        for (c in list) {
            val o = JSONObject()
            o.put("id", c.id)
            o.put("name", c.name)
            o.put("did", c.did)
            o.put("uidText", c.uidText)
            o.put("uidHex", c.uidHex)
            o.put("cameraSsid", c.cameraSsid)
            o.put("ip", c.ip)
            o.put("port", c.port)
            o.put("p2pKey", c.p2pKey)
            o.put("homeSsid", c.homeSsid)
            o.put("lastSeen", c.lastSeen)
            o.put("status", c.status)
            o.put("active", c.active)
            arr.put(o)
        }
        prefs(context).edit().putString(KEY_LIST, arr.toString()).commit()
    }

    fun upsert(context: Context, camera: LinkedCamera): List<LinkedCamera> {
        synchronized(lock) {
            val list = load(context).toMutableList()
            val idx = list.indexOfFirst { it.id == camera.id }
            if (idx >= 0) {
                val old = list[idx]
                list[idx] = camera.copy(
                    p2pKey = camera.p2pKey.ifBlank { old.p2pKey },
                    name = camera.name.ifBlank { old.name },
                    cameraSsid = camera.cameraSsid.ifBlank { old.cameraSsid }
                )
            } else {
                list.add(camera)
            }
            saveLocked(context, list)
            return list
        }
    }

    fun remove(context: Context, id: String): List<LinkedCamera> {
        synchronized(lock) {
            val list = load(context).filterNot { it.id == id }
            saveLocked(context, list)
            return list
        }
    }

    fun markActive(context: Context, id: String, active: Boolean): List<LinkedCamera> {
        synchronized(lock) {
            val list = load(context).map { it.copy(active = active && it.id == id) }
            saveLocked(context, list)
            return list
        }
    }

    fun updateStatus(context: Context, id: String, status: String, ip: String? = null, port: Int? = null): List<LinkedCamera> {
        synchronized(lock) {
            val list = load(context).map {
                if (it.id == id) it.copy(
                    status = status,
                    ip = ip ?: it.ip,
                    port = port ?: it.port,
                    lastSeen = System.currentTimeMillis()
                ) else it
            }
            saveLocked(context, list)
            return list
        }
    }
}
