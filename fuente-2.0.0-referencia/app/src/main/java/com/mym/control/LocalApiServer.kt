package com.mym.control

import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean

interface ApiHandler {
    fun isConnected(): Boolean
    fun statusJson(): String
    fun cameraJson(): String
    fun snapshotJpeg(): ByteArray?
    fun ptz(direction: String, durationMs: Int): String
    fun setLightMode(mode: String): String
    fun setLed(on: Boolean): String
    fun setRotation(enabled: Boolean): String
    fun setTracking(enabled: Boolean): String
    fun setResolution(mode: String): String
    fun reboot(): String
    fun reconnect(): String
    fun logLines(limit: Int): List<String>
    fun camerasJson(): String = "{\"ok\":true,\"cameras\":[]}"
    fun diagnosticsJson(): String = "{\"ok\":true,\"steps\":[]}"
    fun scanJson(): String = "{\"ok\":false,\"error\":\"Escaneo no disponible\"}"
    fun acquireVideoForApi(token: String) {}
    fun releaseVideoForApi(token: String) {}
    fun ptzStart(direction: String): String = "{\"ok\":false,\"error\":\"PTZ continuo no disponible\"}"
    fun ptzStop(): String = "{\"ok\":false,\"error\":\"PTZ continuo no disponible\"}"
}

class LocalApiServer(
    requestedPort: Int,
    private val apiKey: String,
    private val handler: ApiHandler,
    private val log: (String) -> Unit
) {
    private val running = AtomicBoolean(false)
    private var serverSocket: ServerSocket? = null
    private var acceptThread: Thread? = null
    private val pool = Executors.newCachedThreadPool()
    @Volatile
    var port: Int = requestedPort
        private set

    fun start(): Boolean {
        if (running.get()) return true
        var candidate = port
        var bound: ServerSocket? = null
        var lastError: Throwable? = null
        for (i in 0..5) {
            try {
                val s = ServerSocket()
                s.reuseAddress = true
                s.bind(InetSocketAddress("0.0.0.0", candidate))
                bound = s
                port = s.localPort
                break
            } catch (e: Throwable) {
                lastError = e
                candidate++
            }
        }
        if (bound == null) {
            log("No se pudo abrir la API local en el puerto ${port}: ${lastError?.message}")
            return false
        }
        serverSocket = bound
        running.set(true)
        acceptThread = Thread({ acceptLoop(bound) }, "YiApiAccept").also { it.start() }
        log("API local escuchando en 0.0.0.0:$port (requiere API key)")
        return true
    }

    fun stop() {
        running.set(false)
        try {
            serverSocket?.close()
        } catch (_: Throwable) {
        }
        serverSocket = null
        acceptThread?.interrupt()
        acceptThread = null
        pool.shutdownNow()
    }

    private fun acceptLoop(server: ServerSocket) {
        while (running.get()) {
            try {
                val client = server.accept()
                pool.execute { handleClient(client) }
            } catch (e: SocketException) {
                if (running.get()) log("API local detenida: ${e.message}")
                break
            } catch (_: Throwable) {
            }
        }
    }

    private fun handleClient(client: Socket) {
        try {
            client.soTimeout = 8000
            client.tcpNoDelay = true
            val input = BufferedInputStream(client.getInputStream())
            val output = client.getOutputStream()
            val requestLine = readLine(input) ?: return
            val parts = requestLine.split(' ')
            if (parts.size < 2) {
                respondJson(output, 400, "{\"ok\":false,\"error\":\"Solicitud inválida\"}")
                return
            }
            val method = parts[0].uppercase()
            val rawTarget = parts[1]
            val path = rawTarget.substringBefore('?')
            val query = rawTarget.substringAfter('?', "")
            val headers = HashMap<String, String>()
            var headerCount = 0
            while (headerCount < 100) {
                val line = readLine(input) ?: break
                if (line.isEmpty()) break
                val idx = line.indexOf(':')
                if (idx > 0) headers[line.substring(0, idx).trim().lowercase()] = line.substring(idx + 1).trim()
                headerCount++
            }
            if (method == "OPTIONS") {
                respond(output, 204, "text/plain", ByteArray(0))
                return
            }
            val contentLength = headers["content-length"]?.toIntOrNull()?.coerceIn(0, 1_048_576) ?: 0
            val body = if (contentLength > 0) readExactly(input, contentLength) else ByteArray(0)
            val bodyText = String(body, Charsets.UTF_8)

            if (path == "/" || path == "/api" || path == "/api/v1/health") {
                if (method != "GET") {
                    respondJson(output, 405, "{\"ok\":false,\"error\":\"Método no permitido\"}")
                    return
                }
                val json = "{\"ok\":true,\"service\":\"mym-camarafull-api\",\"version\":\"2.0.0\"," +
                    "\"connected\":${handler.isConnected()}," +
                    "\"apiKeyRequired\":true," +
                    "\"endpoints\":[\"GET /api/v1/status\",\"GET /api/v1/camera\",\"GET /api/v1/snapshot.jpg\"," +
                    "\"POST /api/v1/ptz\",\"POST /api/v1/light\",\"POST /api/v1/led\",\"POST /api/v1/rotation\"," +
                    "\"POST /api/v1/tracking\",\"POST /api/v1/resolution\",\"POST /api/v1/reboot\",\"POST /api/v1/reconnect\"]}"
                respondJson(output, 200, json)
                return
            }
            if (path == "/favicon.ico") {
                respond(output, 204, "text/plain", ByteArray(0))
                return
            }
            if (!isAuthorized(headers)) {
                output.write(
                    ("HTTP/1.1 401 Unauthorized\r\n" +
                        "Content-Type: application/json; charset=utf-8\r\n" +
                        "WWW-Authenticate: Bearer realm=\"yi-local\"\r\n" +
                        "Access-Control-Allow-Origin: *\r\n" +
                        "Connection: close\r\n" +
                        "Content-Length: 0\r\n\r\n").toByteArray(Charsets.UTF_8)
                )
                output.flush()
                return
            }
            when {
                path == "/api/v1/status" && method == "GET" -> respondJson(output, 200, handler.statusJson())
                path == "/api/v1/camera" && method == "GET" -> respondJson(output, 200, handler.cameraJson())
                path == "/api/v1/cameras" && method == "GET" -> respondJson(output, 200, handler.camerasJson())
                path == "/api/v1/diagnostics" && method == "GET" -> respondJson(output, 200, handler.diagnosticsJson())
                path == "/api/v1/scan" && method == "POST" -> respondJson(output, 200, handler.scanJson())
                path == "/api/v1/stream.mjpg" || path == "/api/v1/stream" -> {
                    if (method != "GET") {
                        respondJson(output, 405, errorJson("Método no permitido"))
                    } else {
                        val fps = queryParam(query, "fps")?.toIntOrNull()?.coerceIn(1, 4) ?: 1
                        streamMjpeg(output, fps)
                        return
                    }
                }
                path == "/api/v1/snapshot.jpg" || path == "/api/v1/snapshot" -> {
                    if (method != "GET") {
                        respondJson(output, 405, errorJson("Método no permitido"))
                    } else {
                        handler.acquireVideoForApi("api-snapshot")
                        val jpeg = try { handler.snapshotJpeg() } finally { handler.releaseVideoForApi("api-snapshot") }
                        if (jpeg == null) respondJson(output, 503, errorJson("Sin vídeo disponible"))
                        else respond(output, 200, "image/jpeg", jpeg, extraHeaders = "Cache-Control: no-store\r\n")
                    }
                }
                path == "/api/v1/logs" && method == "GET" -> {
                    val limit = queryParam(query, "limit")?.toIntOrNull()?.coerceIn(1, 300) ?: 80
                    val lines = handler.logLines(limit)
                    val sb = StringBuilder("{\"ok\":true,\"lines\":[")
                    lines.forEachIndexed { i, line ->
                        if (i > 0) sb.append(',')
                        sb.append(jsonString(line))
                    }
                    sb.append("]}")
                    respondJson(output, 200, sb.toString())
                }
                method == "POST" && path == "/api/v1/ptz" -> {
                    val direction = JsonUtil.string(bodyText, "direction")
                        ?: JsonUtil.int(bodyText, "direction")?.let { dirToName(it) } ?: ""
                    val duration = (JsonUtil.int(bodyText, "duration_ms") ?: JsonUtil.int(bodyText, "duration") ?: 250).coerceIn(50, 500)
                    respondJson(output, 200, handler.ptz(direction, duration))
                }
                method == "POST" && path == "/api/v1/ptz/start" -> {
                    val direction = JsonUtil.string(bodyText, "direction")
                        ?: JsonUtil.int(bodyText, "direction")?.let { dirToName(it) } ?: ""
                    respondJson(output, 200, handler.ptzStart(direction))
                }
                method == "POST" && path == "/api/v1/ptz/stop" -> respondJson(output, 200, handler.ptzStop())
                method == "POST" && path == "/api/v1/light" -> {
                    val mode = JsonUtil.string(bodyText, "mode") ?: JsonUtil.int(bodyText, "mode")?.toString() ?: ""
                    respondJson(output, 200, handler.setLightMode(mode))
                }
                method == "POST" && path == "/api/v1/led" -> {
                    val on = JsonUtil.bool(bodyText, "on") ?: JsonUtil.bool(bodyText, "enabled")
                    if (on == null) respondJson(output, 400, errorJson("Falta 'on' (true/false)"))
                    else respondJson(output, 200, handler.setLed(on))
                }
                method == "POST" && path == "/api/v1/rotation" -> {
                    val enabled = JsonUtil.bool(bodyText, "enabled") ?: JsonUtil.bool(bodyText, "on")
                    if (enabled == null) respondJson(output, 400, errorJson("Falta 'enabled' (true/false)"))
                    else respondJson(output, 200, handler.setRotation(enabled))
                }
                method == "POST" && path == "/api/v1/tracking" -> {
                    val enabled = JsonUtil.bool(bodyText, "enabled") ?: JsonUtil.bool(bodyText, "on")
                    if (enabled == null) respondJson(output, 400, errorJson("Falta 'enabled' (true/false)"))
                    else respondJson(output, 200, handler.setTracking(enabled))
                }
                method == "POST" && path == "/api/v1/resolution" -> {
                    val mode = JsonUtil.string(bodyText, "mode") ?: JsonUtil.int(bodyText, "mode")?.toString() ?: ""
                    respondJson(output, 200, handler.setResolution(mode))
                }
                method == "POST" && path == "/api/v1/reboot" -> respondJson(output, 200, handler.reboot())
                method == "POST" && path == "/api/v1/reconnect" -> respondJson(output, 200, handler.reconnect())
                else -> respondJson(output, 404, errorJson("Ruta no encontrada"))
            }
        } catch (_: SocketTimeoutException) {
        } catch (e: Throwable) {
            try {
                respondJson(client.getOutputStream(), 500, errorJson("Error interno: ${e.message ?: e.javaClass.simpleName}"))
            } catch (_: Throwable) {
            }
        } finally {
            try {
                client.close()
            } catch (_: Throwable) {
            }
        }
    }

    private fun streamMjpeg(output: OutputStream, fps: Int) {
        handler.acquireVideoForApi("api-mjpeg")
        try {
            val first = handler.snapshotJpeg()
            if (first == null) {
                respondJson(output, 503, errorJson("Sin vídeo disponible"))
                return
            }
            val head = "HTTP/1.1 200 OK\r\n" +
                "Content-Type: multipart/x-mixed-replace; boundary=frame\r\n" +
                "Cache-Control: no-store\r\n" +
                "Pragma: no-cache\r\n" +
                "Access-Control-Allow-Origin: *\r\n" +
                "Connection: close\r\n\r\n"
            output.write(head.toByteArray(Charsets.ISO_8859_1))
            var jpeg: ByteArray? = first
            val deadline = System.currentTimeMillis() + 180_000
            while (jpeg != null && System.currentTimeMillis() < deadline) {
                val part = "--frame\r\nContent-Type: image/jpeg\r\nContent-Length: ${jpeg.size}\r\n\r\n"
                output.write(part.toByteArray(Charsets.ISO_8859_1))
                output.write(jpeg)
                output.write("\r\n".toByteArray(Charsets.ISO_8859_1))
                output.flush()
                try {
                    Thread.sleep((1000 / fps.coerceAtLeast(1)).toLong())
                } catch (_: InterruptedException) {
                    break
                }
                jpeg = handler.snapshotJpeg()
            }
        } catch (_: Throwable) {
            // Client disconnected or camera stopped streaming.
        } finally {
            handler.releaseVideoForApi("api-mjpeg")
        }
    }

    private fun isAuthorized(headers: Map<String, String>): Boolean {
        if (apiKey.isEmpty()) return false
        val direct = headers["x-api-key"]
        if (direct != null && constantTimeEquals(direct, apiKey)) return true
        val auth = headers["authorization"]
        if (auth != null && auth.startsWith("Bearer ", ignoreCase = true)) {
            return constantTimeEquals(auth.substring(7).trim(), apiKey)
        }
        return false
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        val x = a.toByteArray(Charsets.UTF_8)
        val y = b.toByteArray(Charsets.UTF_8)
        var diff = x.size xor y.size
        val n = minOf(x.size, y.size)
        for (i in 0 until n) diff = diff or (x[i].toInt() xor y[i].toInt())
        return diff == 0
    }

    private fun dirToName(v: Int): String = when (v) {
        1 -> "up"; 2 -> "down"; 3 -> "left"; 4 -> "right"; else -> "stop"
    }

    private fun queryParam(query: String, name: String): String? {
        for (pair in query.split('&')) {
            val idx = pair.indexOf('=')
            if (idx > 0 && pair.substring(0, idx) == name) return pair.substring(idx + 1)
        }
        return null
    }

    private fun readLine(input: InputStream): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (out.size() == 0) null else out.toString("ISO-8859-1")
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes[bytes.size - 1] == '\r'.code.toByte()) bytes.size - 1 else bytes.size
                return String(bytes, 0, len, Charsets.ISO_8859_1)
            }
            out.write(b)
            if (out.size() > 16_384) return null
        }
    }

    private fun readExactly(input: InputStream, length: Int): ByteArray {
        val out = ByteArray(length)
        var total = 0
        while (total < length) {
            val n = input.read(out, total, length - total)
            if (n < 0) break
            total += n
        }
        return if (total == length) out else out.copyOf(total)
    }

    private fun errorJson(message: String): String = "{\"ok\":false,\"error\":${jsonString(message)}}"

    private fun respondJson(output: OutputStream, code: Int, json: String) {
        respond(output, code, "application/json; charset=utf-8", json.toByteArray(Charsets.UTF_8))
    }

    private fun respond(
        output: OutputStream,
        code: Int,
        contentType: String,
        body: ByteArray,
        extraHeaders: String = ""
    ) {
        val reason = when (code) {
            200 -> "OK"; 204 -> "No Content"; 400 -> "Bad Request"; 401 -> "Unauthorized";
            404 -> "Not Found"; 405 -> "Method Not Allowed"; 500 -> "Internal Server Error";
            503 -> "Service Unavailable"; else -> "OK"
        }
        val head = "HTTP/1.1 $code $reason\r\n" +
            "Content-Type: $contentType\r\n" +
            "Content-Length: ${body.size}\r\n" +
            "Access-Control-Allow-Origin: *\r\n" +
            "Access-Control-Allow-Headers: X-API-Key, Authorization, Content-Type\r\n" +
            "Access-Control-Allow-Methods: GET, POST, OPTIONS\r\n" +
            "Cache-Control: no-store\r\n" +
            extraHeaders +
            "Connection: close\r\n\r\n"
        output.write(head.toByteArray(Charsets.ISO_8859_1))
        if (body.isNotEmpty()) output.write(body)
        output.flush()
    }

    companion object {
        fun jsonString(s: String): String {
            val sb = StringBuilder("\"")
            for (ch in s) {
                when (ch) {
                    '\\' -> sb.append("\\\\")
                    '"' -> sb.append("\\\"")
                    '\n' -> sb.append("\\n")
                    '\r' -> sb.append("\\r")
                    '\t' -> sb.append("\\t")
                    else -> if (ch.code < 0x20) sb.append("\\u%04x".format(ch.code)) else sb.append(ch)
                }
            }
            sb.append('"')
            return sb.toString()
        }
    }
}

object JsonUtil {
    private fun findValue(body: String, name: String): String? {
        val regex = Regex("\"" + Regex.escape(name) + "\"\\s*:\\s*(\"[^\"]*\"|-?\\d+(?:\\.\\d+)?|true|false|null)")
        return regex.find(body)?.groupValues?.get(1)
    }

    fun string(body: String, name: String): String? {
        val v = findValue(body, name) ?: return null
        if (v == "null") return null
        return if (v.startsWith("\"")) v.substring(1, v.length - 1) else v
    }

    fun int(body: String, name: String): Int? = findValue(body, name)?.toIntOrNull()

    fun bool(body: String, name: String): Boolean? {
        return when (findValue(body, name)) {
            "true" -> true
            "false" -> false
            else -> null
        }
    }
}
