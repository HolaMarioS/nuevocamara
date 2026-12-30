package com.mym.control

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.OutputStream
import java.net.HttpURLConnection
import java.net.URL

class LocalApiServerTest {
    private class Handler : ApiHandler {
        @Volatile var lastDirection = ""
        @Volatile var lastDuration = 0
        override fun isConnected() = true
        override fun statusJson() = "{\"ok\":true,\"state\":\"streaming\"}"
        override fun cameraJson() = "{\"ok\":true,\"deviceId\":\"A007\"}"
        override fun snapshotJpeg(): ByteArray = byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)
        override fun ptz(direction: String, durationMs: Int): String {
            lastDirection = direction
            lastDuration = durationMs
            return "{\"ok\":true,\"direction\":\"$direction\"}"
        }
        override fun setLightMode(mode: String) = "{\"ok\":true}"
        override fun setLed(on: Boolean) = "{\"ok\":true}"
        override fun setRotation(enabled: Boolean) = "{\"ok\":true}"
        override fun setTracking(enabled: Boolean) = "{\"ok\":true}"
        override fun setResolution(mode: String) = "{\"ok\":true}"
        override fun reboot() = "{\"ok\":true}"
        override fun reconnect() = "{\"ok\":true}"
        override fun logLines(limit: Int) = listOf("line1", "line2")
    }

    @Test
    fun apiRequiresKeyAndRoutesCommands() {
        val handler = Handler()
        val server = LocalApiServer(0, "s3cr3tkey", handler) { }
        assertTrue(server.start())
        try {
            val base = "http://127.0.0.1:${server.port}"
            // public health
            var c = open("$base/api/v1/health", null, null)
            assertEquals(200, c.responseCode)
            val health = c.inputStream.readBytes().toString(Charsets.UTF_8)
            c.disconnect()
            assertTrue(health.contains("mym-camarafull-api"))
            // protected without key
            c = open("$base/api/v1/status", null, null)
            assertEquals(401, c.responseCode)
            c.disconnect()
            // protected with header
            c = open("$base/api/v1/status", null, "X-API-Key: s3cr3tkey")
            assertEquals(200, c.responseCode)
            val status = c.inputStream.readBytes().toString(Charsets.UTF_8)
            c.disconnect()
            assertTrue(status.contains("streaming"))
            // bearer snapshot
            c = open("$base/api/v1/snapshot.jpg", null, "Authorization: Bearer s3cr3tkey")
            assertEquals(200, c.responseCode)
            assertEquals("image/jpeg", c.contentType)
            val jpeg = c.inputStream.readBytes()
            c.disconnect()
            assertEquals(5, jpeg.size)
            assertEquals(0xFF.toByte(), jpeg[0])
            // post ptz
            c = open("$base/api/v1/ptz", "{\"direction\":\"up\", \"duration_ms\": 300}", "X-API-Key: s3cr3tkey")
            assertEquals(200, c.responseCode)
            c.inputStream.readBytes()
            c.disconnect()
            assertEquals("up", handler.lastDirection)
            assertEquals(300, handler.lastDuration)
            // invalid key
            c = open("$base/api/v1/camera", null, "X-API-Key: wrong")
            assertEquals(401, c.responseCode)
            c.disconnect()
        } finally {
            server.stop()
        }
    }

    private fun open(url: String, body: String?, headers: String?): HttpURLConnection {
        val c = URL(url).openConnection() as HttpURLConnection
        c.connectTimeout = 3000
        c.readTimeout = 3000
        c.requestMethod = if (body != null) "POST" else "GET"
        headers?.let {
            val idx = it.indexOf(':')
            c.setRequestProperty(it.substring(0, idx).trim(), it.substring(idx + 1).trim())
        }
        if (body != null) {
            c.doOutput = true
            c.setRequestProperty("Content-Type", "application/json")
            c.outputStream.use { out: OutputStream -> out.write(body.toByteArray(Charsets.UTF_8)) }
        }
        return c
    }
}
