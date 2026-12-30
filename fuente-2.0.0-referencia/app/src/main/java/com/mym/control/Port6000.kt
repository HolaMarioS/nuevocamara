package com.mym.control

import android.net.Network
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

data class ApPreview(
    val did: String?,
    val tnpUid: String?,
    val state: String?,
    val operatorName: String?,
    val withPtz: Boolean?,
    val isWhite: Boolean?,
    val raw: String
)

/**
 * Local AP-mode helper service used by YI IoT firmware on TCP 6000:
 *   ap_preview -> returns did / tnp_uid / capabilities
 *   ap_bind    -> configures the camera to join a home WiFi AP
 * It is optional: the main provisioning path is the authenticated TNP command 0x1400.
 */
object Port6000 {
    private const val XOR_MASK = "89JFSjo8HUbhou5776NJOMp9i90ghg7Y78G78t68899y79HY7g7y87y9ED45Ew30O0jkkl"
    const val XOR_MASK_FOR_TEST = XOR_MASK

    fun xorPassword(password: String): ByteArray {
        val src = password.toByteArray(Charsets.UTF_8)
        val key = XOR_MASK.toByteArray(Charsets.UTF_8)
        return ByteArray(src.size) { i -> (src[i].toInt() xor key[i % key.size].toInt()).toByte() }
    }

    fun jsonEscape(s: String): String {
        val sb = StringBuilder()
        for (c in s) {
            when (c) {
                '\\' -> sb.append("\\\\")
                '"' -> sb.append("\\\"")
                '\n' -> sb.append("\\n")
                '\r' -> sb.append("\\r")
                '\t' -> sb.append("\\t")
                else -> if (c.code < 0x20) sb.append("\\u%04x".format(c.code)) else sb.append(c)
            }
        }
        return sb.toString()
    }

    fun buildPreviewJson(timeSec: Long): String =
        "{\"operator\":\"ap_preview\",\"time\":$timeSec}"

    fun buildApBindJson(ssid: String, password: String, bindKey: String): String {
        val s = Tnp.base64(ssid.toByteArray(Charsets.UTF_8))
        val p = Tnp.base64(xorPassword(password))
        val data = "b=${bindKey}&s=$s&p=$p"
        return "{\"operator\":\"ap_bind\",\"data\":\"${jsonEscape(data)}\"}"
    }

    fun parsePreview(text: String): ApPreview {
        fun str(name: String): String? {
            val m = Regex("\"" + Regex.escape(name) + "\"\\s*:\\s*\"([^\"]*)\"").find(text)
            return m?.groupValues?.get(1)
        }
        fun boolOrNum(name: String): Boolean? {
            val m = Regex("\"" + Regex.escape(name) + "\"\\s*:\\s*\"?(true|false|1|0)\"?").find(text) ?: return null
            return m.groupValues[1] == "true" || m.groupValues[1] == "1"
        }
        return ApPreview(
            did = str("did"),
            tnpUid = str("tnp_uid"),
            state = str("state"),
            operatorName = str("operator"),
            withPtz = boolOrNum("with_ptz"),
            isWhite = boolOrNum("is_white"),
            raw = text
        )
    }

    fun sendJson(ip: String, port: Int, json: String, network: Network?, timeoutMs: Int = 3500): String? {
        val socket = Socket()
        try {
            if (network != null) {
                try {
                    network.bindSocket(socket)
                } catch (_: Throwable) {
                }
            }
            socket.connect(InetSocketAddress(ip, port), 1800)
            socket.soTimeout = timeoutMs
            socket.getOutputStream().apply {
                write(json.toByteArray(Charsets.UTF_8))
                flush()
            }
            val input: InputStream = socket.getInputStream()
            val out = java.io.ByteArrayOutputStream()
            val buf = ByteArray(4096)
            var idle = 0
            while (out.size() < 65536) {
                val n = try {
                    input.read(buf)
                } catch (_: SocketTimeoutException) {
                    break
                }
                if (n < 0) break
                if (n == 0) {
                    if (++idle > 4) break
                } else {
                    idle = 0
                    out.write(buf, 0, n)
                    // Most responses are a single JSON document; stop once braces are balanced.
                    val text = out.toString("UTF-8")
                    if (text.trim().endsWith("}")) break
                }
            }
            return out.toString("UTF-8").trim()
        } catch (_: Throwable) {
            return null
        } finally {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun probe(ip: String, port: Int, network: Network?, timeoutMs: Int = 1200): Boolean {
        val socket = Socket()
        return try {
            if (network != null) {
                try {
                    network.bindSocket(socket)
                } catch (_: Throwable) {
                }
            }
            socket.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        } catch (_: Throwable) {
            false
        } finally {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
    }

    fun preview(ip: String, network: Network?): ApPreview? {
        val text = sendJson(ip, 6000, buildPreviewJson(System.currentTimeMillis() / 1000), network, 2500)
            ?: return null
        return parsePreview(text)
    }

    fun bindWifi(ip: String, ssid: String, password: String, bindKey: String, network: Network?): String? {
        val json = buildApBindJson(ssid, password, bindKey)
        return sendJson(ip, 6000, json, network, 4500)
    }
}
