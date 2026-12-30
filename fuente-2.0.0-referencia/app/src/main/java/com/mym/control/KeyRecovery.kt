package com.mym.control

import android.net.Network
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException

data class RecoveryResult(
    val keys: List<String>,
    val p2pid: String?,
    val ssid: String?,
    val wifiPassword: String?,
    val bindKey: String? = null,
    val did: String? = null,
    val devKey: String? = null,
    val detail: String = ""
)

data class FtpConfig(
    val enabled: Boolean = true,
    val host: String = "",
    val port: Int = 21,
    val user: String = "",
    val pass: String = "",
    val tryCommon: Boolean = true,
    val extraPath: String = ""
)

/**
 * Read-only recovery of the camera's local pairing key (lastP2pPwd) through the stock
 * LAN maintenance FTP service. This never writes to the camera. Many YI IoT bulb
 * cameras expose root FTP with an empty or default maintenance password while in AP mode.
 */
object KeyRecovery {
    private val COMMON_CREDENTIALS = listOf(
        "root" to "",
        "root" to "yunyi666",
        "root" to "12345678",
        "root" to "root",
        "admin" to "12345678",
        "admin" to "yunyi666",
        "anonymous" to ""
    )

    private val FILES = listOf(
        "/etc/jffs2/yi_cfg.ini",
        "/etc/jffs2/yi.conf",
        "/etc/jffs2/anyka_cfg.ini",
        "/etc/jffs2/anyka_conf.ini",
        "/etc/jffs2/yi_config.ini",
        "/etc/jffs2/config.ini",
        "/etc/jffs2/device.conf",
        "/etc/jffs2/p2p.conf",
        "/etc/yi_cfg.ini",
        "/etc/yi.conf",
        "/data/yi_cfg.ini",
        "/data/yi.conf",
        "/etc/jffs2/yi_cfg.ini.bak"
    )

    fun recover(ip: String, network: Network?, log: (String) -> Unit): RecoveryResult? =
        recover(ip, network, FtpConfig(), log)

    fun recover(ip: String, network: Network?, config: FtpConfig, log: (String) -> Unit): RecoveryResult? {
        if (!config.enabled) {
            log("Recuperación FTP desactivada en Ajustes.")
            return null
        }
        val host = config.host.trim().ifEmpty { ip }
        val credentials = ArrayList<Pair<String, String>>()
        if (config.user.isNotBlank()) credentials.add(config.user.trim() to config.pass)
        if (config.tryCommon) {
            for (c in COMMON_CREDENTIALS) {
                if (!credentials.contains(c)) credentials.add(c)
            }
        }
        if (credentials.isEmpty()) {
            log("No hay credenciales FTP configuradas.")
            return null
        }
        for ((user, pass) in credentials) {
            var ftp: FtpClient? = null
            try {
                ftp = FtpClient(host, network, config.port)
                if (!ftp.login(user, pass)) {
                    ftp.close()
                    continue
                }
                log("FTP de mantenimiento accesible (usuario $user). Leyendo configuración…")
                val contents = LinkedHashMap<String, String>()
                val customPath = config.extraPath.trim()
                fun load(path: String) {
                    if (path.isBlank() || contents.containsKey(path)) return
                    val bytes = try {
                        ftp.readFile(path, 256 * 1024)
                    } catch (_: Throwable) {
                        null
                    }
                    if (bytes != null && bytes.isNotEmpty()) {
                        contents[path] = String(bytes, Charsets.ISO_8859_1)
                    }
                }
                if (customPath.isNotEmpty()) load(customPath)
                for (path in FILES) load(path)
                if (parse(contents).keys.isEmpty()) {
                    val names = try {
                        ftp.listDir("/etc/jffs2")
                    } catch (_: Throwable) {
                        emptyList()
                    }
                    var extra = 0
                    for (raw in names) {
                        val name = raw.trim().substringAfterLast('/')
                        val lower = name.lowercase()
                        if (name.isEmpty() || name == "." || name == "..") continue
                        if (!(lower.contains("cfg") || lower.contains("conf") || lower.contains("yi") ||
                                lower.contains("p2p") || lower.contains("anyka"))) continue
                        if (contents.containsKey("/etc/jffs2/$name")) continue
                        load("/etc/jffs2/$name")
                        extra++
                        if (extra >= 8 || parse(contents).keys.isNotEmpty()) break
                    }
                }
                ftp.close()
                if (contents.isEmpty()) {
                    log("FTP abierto pero sin archivos de configuración legibles.")
                    return null
                }
                val parsed = parse(contents)
                val detail = "FTP OK ($user@$host:${config.port}); archivos: " +
                    (contents.keys.joinToString(", ").ifEmpty { "ninguno" })
                if (parsed.keys.isNotEmpty()) {
                    log("Clave local recuperada por FTP (${parsed.keys.size} candidato(s)). $detail")
                } else {
                    log("FTP accesible, pero no se encontró lastP2pPwd en la configuración. $detail")
                }
                return parsed.copy(detail = detail)
            } catch (e: Throwable) {
                try {
                    ftp?.close()
                } catch (_: Throwable) {
                }
                if (e is java.net.ConnectException || e is java.net.NoRouteToHostException) {
                    break
                }
            }
        }
        log("FTP de mantenimiento no disponible en $host:${config.port}.")
        return null
    }

    internal fun parse(files: Map<String, String>): RecoveryResult {
        val keys = ArrayList<String>()
        var p2pid: String? = null
        var devKey: String? = null
        var ssid: String? = null
        var wifiPassword: String? = null
        var bindKey: String? = null
        var did: String? = null
        var inWireless = false
        for ((path, text) in files) {
            val lines = text.split('\n')
            for (raw in lines) {
                val line = raw.trimEnd('\r').trim()
                if (line.startsWith("[") && line.endsWith("]")) {
                    inWireless = line.substring(1, line.length - 1).trim().equals("wireless", ignoreCase = true)
                    continue
                }
                val eq = line.indexOf('=')
                if (eq <= 0 || line.startsWith("#") || line.startsWith(";")) continue
                val k = line.substring(0, eq).trim().lowercase()
                val v = line.substring(eq + 1).trim().trim('"')
                when {
                    k == "lastp2ppwd" || k == "p2ppwd" || k == "p2p_pwd" || k == "p2pwd" ||
                        (k.contains("p2p") && (k.contains("pwd") || k.contains("pass")) && !k.contains("time")) ||
                        (k.contains("last") && k.contains("pwd") && !k.contains("time")) -> {
                        if (isPrintableKey(v)) addKey(keys, v)
                    }
                    k == "p2pid" -> {
                        if (p2pid == null && v.isNotBlank()) p2pid = v
                    }
                    k == "dev_key" -> {
                        if (v.isNotBlank()) devKey = v
                    }
                    k == "dev_id" || k == "did" || k == "device_id" -> {
                        if (did == null && v.isNotBlank()) did = v
                    }
                    k == "bindkey" || k == "bind_key" || k == "ap_bindkey" || k == "qr_bindkey" -> {
                        if (bindKey == null && v.isNotBlank()) bindKey = v
                    }
                    path.endsWith("anyka_cfg.ini") || path.endsWith("anyka_conf.ini") -> {
                        if (inWireless && k == "ssid" && v.isNotBlank()) ssid = v
                        if (inWireless && (k == "password" || k == "psk" || k == "passwd") && v.isNotBlank()) wifiPassword = v
                    }
                    (k == "devicepwd" || k == "device_pwd" || k == "viewpwd" || k == "view_pwd" ||
                        k == "localpwd" || k == "local_pwd") && v.length == 15 && isPrintableKey(v) -> {
                        addKey(keys, v)
                    }
                }
            }
        }
        if (keys.isEmpty() && devKey != null && isPrintableKey(devKey)) {
            addKey(keys, devKey)
        }
        return RecoveryResult(keys, p2pid, ssid, wifiPassword, bindKey, did, devKey)
    }

    private fun isPrintableKey(v: String): Boolean =
        v.length in 8..32 && v.all { it.code in 33..126 }

    private fun addKey(list: MutableList<String>, key: String) {
        if (key.isNotEmpty() && !list.contains(key)) list.add(key)
    }

    private class FtpClient(host: String, private val network: Network?, private val port: Int = 21) {
        private val host: String = host
        private val control = Socket()
        private lateinit var reader: java.io.BufferedReader
        private lateinit var writer: OutputStreamWriter

        init {
            if (network != null) {
                try { network.bindSocket(control) } catch (_: Throwable) {}
            }
            control.connect(InetSocketAddress(host, port), 1500)
            control.soTimeout = 3000
            reader = control.getInputStream().reader(Charsets.ISO_8859_1).buffered()
            writer = OutputStreamWriter(control.getOutputStream(), Charsets.ISO_8859_1)
        }

        fun login(user: String, pass: String): Boolean {
            val greet = readReply()
            if (greet.code != 220) return false
            var reply = command("USER $user")
            if (reply.code == 331) reply = command("PASS $pass")
            if (reply.code != 230) return false
            command("TYPE I")
            return true
        }

        fun listDir(path: String): List<String> {
            val pasv = command("PASV")
            if (pasv.code != 227) return emptyList()
            val m = Regex("\\((\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3})\\)").find(pasv.text) ?: return emptyList()
            val nums = m.groupValues.drop(1).map { it.toIntOrNull() ?: return emptyList() }
            if (nums.size != 6) return emptyList()
            val port = nums[4] * 256 + nums[5]
            val data = Socket()
            try {
                if (network != null) { try { network.bindSocket(data) } catch (_: Throwable) {} }
                data.connect(InetSocketAddress(host, port), 2000)
                data.soTimeout = 2500
                val transfer = command("NLST $path")
                if (transfer.code != 150 && transfer.code != 125) return emptyList()
                val text = data.getInputStream().readBytes().toString(Charsets.ISO_8859_1)
                try { data.close() } catch (_: Throwable) {}
                try { readReply() } catch (_: Throwable) {}
                return text.split('\n').map { it.trim() }.filter { it.isNotEmpty() }
            } catch (_: Throwable) {
                return emptyList()
            } finally {
                try { data.close() } catch (_: Throwable) {}
            }
        }

        fun readFile(path: String, maxBytes: Int): ByteArray? {
            val pasv = command("PASV")
            if (pasv.code != 227) return null
            val m = Regex("\\((\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3}),(\\d{1,3})\\)").find(pasv.text)
                ?: return null
            val nums = m.groupValues.drop(1).map { it.toIntOrNull() ?: return null }
            if (nums.size != 6 || nums.any { it > 255 }) return null
            val port = nums[4] * 256 + nums[5]
            if (port <= 0) return null
            val data = Socket()
            try {
                if (network != null) {
                    try { network.bindSocket(data) } catch (_: Throwable) {}
                }
                data.connect(InetSocketAddress(host, port), 2500)
                data.soTimeout = 3500
                val transfer = command("RETR $path")
                if (transfer.code != 150 && transfer.code != 125) return null
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                val input: InputStream = data.getInputStream()
                while (true) {
                    val n = try {
                        input.read(buf)
                    } catch (_: SocketTimeoutException) {
                        break
                    }
                    if (n <= 0) break
                    val take = minOf(n, maxBytes - out.size())
                    if (take > 0) out.write(buf, 0, take)
                    if (out.size() >= maxBytes) break
                }
                try {
                    data.close()
                } catch (_: Throwable) {
                }
                readReply() // 226 transfer complete
                return out.toByteArray()
            } finally {
                try {
                    data.close()
                } catch (_: Throwable) {
                }
            }
        }

        private fun command(text: String): Reply {
            writer.write(text + "\r\n")
            writer.flush()
            return readReply()
        }

        private fun readReply(): Reply {
            val first = reader.readLine() ?: return Reply(0, "")
            if (first.length < 3) return Reply(0, first)
            val code = first.substring(0, 3).toIntOrNull() ?: return Reply(0, first)
            val sb = StringBuilder(first)
            if (first.length > 3 && first[3] == '-') {
                while (true) {
                    val line = reader.readLine() ?: break
                    sb.append('\n').append(line)
                    if (line.startsWith("$code ")) break
                }
            }
            return Reply(code, sb.toString())
        }

        fun close() {
            try {
                command("QUIT")
            } catch (_: Throwable) {
            }
            try {
                control.close()
            } catch (_: Throwable) {
            }
        }

        private data class Reply(val code: Int, val text: String)
    }
}
