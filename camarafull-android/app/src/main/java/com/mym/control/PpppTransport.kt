package com.mym.control

import android.net.Network
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.SocketException
import java.net.SocketTimeoutException
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class DiscoveredSession(
    val socket: DatagramSocket,
    val uid: ByteArray,
    val ip: String,
    val port: Int,
    val localPort: Int,
    val rawPayload: ByteArray = uid,
    val rawPacket: ByteArray = ByteArray(0)
) {
    val uidHex: String get() = Tnp.hex(uid)
    val uidText: String get() = Tnp.printable(uid)
}

data class DiscoveredCamera(
    val uid: ByteArray,
    val ip: String,
    val port: Int,
    val lastSeen: Long,
    val rawPayload: ByteArray
) {
    val uidHex: String get() = Tnp.hex(uid)
    val uidText: String get() = Tnp.printable(uid)
}

object PpppDiscovery {
    private const val DISCOVERY_PORT = 32108

    private fun openSocket(network: Network?, log: (String) -> Unit): DatagramSocket {
        val socket = DatagramSocket(null)
        socket.reuseAddress = true
        socket.broadcast = true
        try {
            socket.receiveBufferSize = 4 * 1024 * 1024
        } catch (_: Throwable) {
        }
        socket.bind(InetSocketAddress(0))
        if (network != null) {
            try {
                network.bindSocket(socket)
            } catch (e: Throwable) {
                log("No se pudo enlazar el socket a la red WiFi: ${e.message}")
            }
        }
        socket.soTimeout = 120
        return socket
    }

    private fun targets(cameraIp: String?): LinkedHashSet<String> {
        val targets = LinkedHashSet<String>()
        targets.add("255.255.255.255")
        if (!cameraIp.isNullOrBlank()) targets.add(cameraIp.trim())
        for (addr in localBroadcasts()) targets.add(addr)
        return targets
    }

    private fun parsePunch(buf: ByteArray, len: Int): Pair<ByteArray, ByteArray>? {
        if (len < 24) return null
        if ((buf[0].toInt() and 0xFF) != Tnp.PPPP_MAGIC || (buf[1].toInt() and 0xFF) != Tnp.TYPE_PUNCH) return null
        val size = Tnp.getU16(buf, 2)
        if (size != len - 4 || size < 20) return null
        val packet = buf.copyOf(len)
        val payload = buf.copyOfRange(4, 4 + size)
        return payload.copyOfRange(0, 20) to payload
    }

    fun find(
        cameraIp: String?,
        network: Network?,
        timeoutMs: Long,
        log: (String) -> Unit
    ): DiscoveredSession? {
        val socket = try {
            openSocket(network, log)
        } catch (e: Throwable) {
            log("No se pudo abrir UDP para descubrimiento: ${e.message}")
            return null
        }
        try {
            val targets = targets(cameraIp)
            log("Buscando cámara PPPP en UDP 32108 (" + targets.joinToString(", ") + ")")
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastSend = 0L
            val search = Tnp.lanSearch()
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (now - lastSend >= 600) {
                    lastSend = now
                    for (t in targets) {
                        try {
                            val addr = InetAddress.getByName(t)
                            socket.send(DatagramPacket(search, search.size, addr, DISCOVERY_PORT))
                        } catch (_: Throwable) {
                        }
                    }
                }
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val parsed = parsePunch(buf, dp.length) ?: continue
                val ip = dp.address.hostAddress ?: continue
                if (!isPrivateV4(ip)) continue
                val session = DiscoveredSession(
                    socket, parsed.first, ip, dp.port, socket.localPort,
                    rawPayload = parsed.second, rawPacket = buf.copyOf(dp.length)
                )
                log("Respuesta de cámara: IP=$ip puerto=${dp.port} UID=${Tnp.printable(parsed.first)} (${Tnp.hex(parsed.first)})")
                return session
            }
            log("Sin respuesta al descubrimiento PPPP (32108).")
            try {
                socket.close()
            } catch (_: Throwable) {
            }
            return null
        } catch (e: Throwable) {
            log("Descubrimiento PPPP falló: ${e.message}")
            try {
                socket.close()
            } catch (_: Throwable) {
            }
            return null
        }
    }

    /** Finds every camera that answers LanSearch on this network (used by the multi-camera bridge). */
    fun findAll(
        cameraIp: String?,
        network: Network?,
        timeoutMs: Long,
        log: (String) -> Unit
    ): List<DiscoveredCamera> {
        val found = LinkedHashMap<String, DiscoveredCamera>()
        val socket = try {
            openSocket(network, log)
        } catch (e: Throwable) {
            log("No se pudo abrir UDP para escaneo: ${e.message}")
            return emptyList()
        }
        try {
            val targets = targets(cameraIp)
            log("Escaneando cámaras PPPP en UDP 32108 (" + timeoutMs / 1000 + " s)…")
            val deadline = System.currentTimeMillis() + timeoutMs
            var lastSend = 0L
            val search = Tnp.lanSearch()
            val buf = ByteArray(4096)
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                if (now - lastSend >= 700) {
                    lastSend = now
                    for (t in targets) {
                        try {
                            val addr = InetAddress.getByName(t)
                            socket.send(DatagramPacket(search, search.size, addr, DISCOVERY_PORT))
                        } catch (_: Throwable) {
                        }
                    }
                }
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                val parsed = parsePunch(buf, dp.length) ?: continue
                val ip = dp.address.hostAddress ?: continue
                if (!isPrivateV4(ip)) continue
                val uid = parsed.first
                val rec = DiscoveredCamera(uid, ip, dp.port, System.currentTimeMillis(), parsed.second)
                val key = rec.uidHex + "@" + ip
                if (!found.containsKey(key)) {
                    found[key] = rec
                    log("Cámara encontrada: $ip:${dp.port} UID=${Tnp.printable(uid)}")
                }
            }
        } catch (e: Throwable) {
            log("Escaneo PPPP falló: ${e.message}")
        } finally {
            try {
                socket.close()
            } catch (_: Throwable) {
            }
        }
        return found.values.toList()
    }

    private fun localBroadcasts(): List<String> {
        val out = ArrayList<String>()
        try {
            val ifaces = NetworkInterface.getNetworkInterfaces() ?: return out
            for (nif in ifaces) {
                try {
                    if (!nif.isUp || nif.isLoopback) continue
                    for (ia in nif.interfaceAddresses) {
                        val addr = ia.address
                        if (addr is java.net.Inet4Address && !addr.isLoopbackAddress) {
                            val b = ia.broadcast
                            if (b != null) out.add(b.hostAddress ?: continue)
                        }
                    }
                } catch (_: Throwable) {
                }
            }
        } catch (_: Throwable) {
        }
        return out
    }

    fun isPrivateV4(ip: String): Boolean {
        val parts = ip.split('.')
        if (parts.size != 4) return false
        val b = IntArray(4) { parts[it].toIntOrNull() ?: return false }
        if (b.any { it !in 0..255 }) return false
        return b[0] == 10 || (b[0] == 172 && b[1] in 16..31) || (b[0] == 192 && b[1] == 168) || b[0] == 127
    }
}

class PpppTransport(
    private val socket: DatagramSocket,
    val uid: ByteArray,
    val cameraIp: String,
    val cameraPort: Int,
    private val log: (String) -> Unit,
    private val rawPunchPayload: ByteArray = uid,
    private val rawDiscoveryPacket: ByteArray = ByteArray(0)
) {
    constructor(
        socket: DatagramSocket,
        uid: ByteArray,
        cameraIp: String,
        cameraPort: Int,
        log: (String) -> Unit
    ) : this(socket, uid, cameraIp, cameraPort, log, uid, ByteArray(0))

    private data class Waiter(val expected: Int?, val queue: LinkedBlockingQueue<Any>)
    private data class Unacked(var packet: ByteArray, var sentAt: Long, var attempts: Int)

    private val running = AtomicBoolean(false)
    private val connected = AtomicBoolean(false)
    private val channels = Array(8) { ChannelStream() }
    private val sendLock = Any()
    private val waiterLock = Any()
    private val waiters = HashMap<Int, Waiter>()
    private val unacked = HashMap<Long, Unacked>()
    private val outgoingSeq = IntArray(8)
    private var noncePrefix = Tnp.randomNonce("", 7)
    private var commandNumber = 0
    private var lastReceived = 0L
    private var lastSent = 0L
    private var recvThread: Thread? = null
    private var peerAddress: InetAddress? = null
    private var peerPort: Int = cameraPort
    @Volatile
    var tnpVersion: Int = Tnp.TNP_VERSION
        private set
    /** False while the camera is in AP/factory mode (it sends frames unencrypted then). */
    @Volatile
    var decryptMedia: Boolean = true
    @Volatile
    var key: String = ""
        private set
    @Volatile
    var onVideo: ((VideoFrame) -> Unit)? = null
    @Volatile
    var onCommandReply: ((CommandReply) -> Unit)? = null
    @Volatile
    var onClosed: ((String) -> Unit)? = null

    fun setKey(key: String) {
        this.key = key
    }

    /** Sends PunchPkt (with fallbacks) and waits for P2pRdy; then starts the receive loop. */
    fun open(key: String, timeoutMs: Long = 5000, onReady: (() -> Unit)? = null): Boolean {
        this.key = key
        val addr = InetAddress.getByName(cameraIp)
        peerAddress = addr
        peerPort = cameraPort
        val variants = ArrayList<ByteArray>()
        variants.add(Tnp.punch(uid))
        if (!rawPunchPayload.contentEquals(uid) && rawPunchPayload.size >= 20) {
            variants.add(Tnp.punch(rawPunchPayload))
        }
        if (rawDiscoveryPacket.size >= 4) {
            // Echoing the exact camera packet is what some PPPP clients do on the LAN.
            variants.add(rawDiscoveryPacket)
        }
        val buf = ByteArray(4096)
        val deadline = System.currentTimeMillis() + timeoutMs
        var last = 0L
        try {
            socket.soTimeout = 120
            while (System.currentTimeMillis() < deadline) {
                val now = System.currentTimeMillis()
                val elapsed = now - (deadline - timeoutMs)
                val variant = when {
                    elapsed < 1300 || variants.size == 1 -> 0
                    elapsed < 2600 && variants.size > 1 -> 1
                    variants.size > 2 -> 2
                    else -> variants.size - 1
                }
                if (now - last >= 400) {
                    last = now
                    val packet = variants[variant]
                    socket.send(DatagramPacket(packet, packet.size, addr, cameraPort))
                }
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                }
                if (dp.port != cameraPort || dp.address != addr) continue
                val len = dp.length
                if (len >= 4 && (buf[0].toInt() and 0xFF) == Tnp.PPPP_MAGIC) {
                    val type = buf[1].toInt() and 0xFF
                    if (type == Tnp.TYPE_P2P_RDY) {
                        socket.soTimeout = 150
                        lastReceived = System.currentTimeMillis()
                        lastSent = lastReceived
                        connected.set(true)
                        running.set(true)
                        recvThread = Thread({ receiveLoop() }, "PpppRecv").apply { isDaemon = true; start() }
                        log("Sesión PPPP lista con ${cameraIp}:${cameraPort}")
                        onReady?.invoke()
                        return true
                    }
                }
            }
            log("La cámara no confirmó P2P_RDY.")
            return false
        } catch (e: Throwable) {
            log("Error al abrir sesión PPPP: ${e.message}")
            return false
        }
    }

    fun isRunning(): Boolean = running.get() && connected.get()

    fun close(reason: String? = null, notify: Boolean = true) {
        val wasRunning = running.getAndSet(false)
        connected.set(false)
        if (wasRunning) {
            try {
                if (!socket.isClosed) sendRaw(Tnp.close())
            } catch (_: Throwable) {
            }
        }
        try {
            socket.close()
        } catch (_: Throwable) {
        }
        recvThread?.interrupt()
        val error = CameraTimeoutException(reason ?: "Sesión cerrada")
        synchronized(waiterLock) {
            for (w in waiters.values) {
                try {
                    w.queue.offer(error)
                } catch (_: Throwable) {
                }
            }
            waiters.clear()
        }
        if (wasRunning && notify) {
            try {
                onClosed?.invoke(reason ?: "Sesión cerrada")
            } catch (_: Throwable) {
            }
        }
    }

    private fun receiveLoop() {
        val buf = ByteArray(65535)
        try {
            while (running.get()) {
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    tick()
                    continue
                } catch (e: SocketException) {
                    if (running.get()) {
                        close("Conexión UDP cerrada: ${e.message}")
                    }
                    return
                }
                val expectedAddr = peerAddress
                if (expectedAddr != null && (dp.address != expectedAddr || dp.port != peerPort)) {
                    continue
                }
                if (dp.length < 4) continue
                val magic = buf[0].toInt() and 0xFF
                if (magic != Tnp.PPPP_MAGIC) continue
                val type = buf[1].toInt() and 0xFF
                val size = Tnp.getU16(buf, 2)
                if (size != dp.length - 4) {
                    if (!(type == Tnp.TYPE_ALIVE && dp.length == 4)) continue
                }
                lastReceived = System.currentTimeMillis()
                val packet = buf.copyOf(dp.length)
                when (type) {
                    Tnp.TYPE_ALIVE -> sendRaw(Tnp.aliveAck())
                    Tnp.TYPE_ALIVE_ACK -> {
                    }
                    Tnp.TYPE_CLOSE -> {
                        close("La cámara cerró la sesión.", notify = true)
                        return
                    }
                    Tnp.TYPE_DRW_ACK -> handleAck(packet)
                    Tnp.TYPE_DRW -> handleDrw(packet)
                    Tnp.TYPE_PUNCH, Tnp.TYPE_P2P_RDY -> {
                    }
                    else -> log("Paquete PPPP desconocido: 0x%02x".format(type))
                }
                tick()
            }
        } catch (e: Throwable) {
            if (running.get()) close("Recepción PPPP detenida: ${e.message}")
        }
    }

    private fun handleAck(packet: ByteArray) {
        if (packet.size < 8) return
        val marker = packet[4].toInt() and 0xFF
        if (marker != 0xD1) return
        val channel = packet[5].toInt() and 0xFF
        val count = Tnp.getU16(packet, 6)
        if (packet.size != 8 + 2 * count) return
        synchronized(sendLock) {
            for (i in 0 until count) {
                val seq = Tnp.getU16(packet, 8 + 2 * i)
                unacked.remove(keyOf(channel, seq))
            }
        }
    }

    private fun handleDrw(packet: ByteArray) {
        if (packet.size < 8) return
        if ((packet[4].toInt() and 0xFF) != 0xD1) return
        val channel = packet[5].toInt() and 0xFF
        val sequence = Tnp.getU16(packet, 6)
        sendRaw(Tnp.drwAck(channel, sequence))
        if (channel !in 0..7) return
        val payload = packet.copyOfRange(8, packet.size)
        try {
            val messages = channels[channel].feed(sequence, payload)
            for (msg in messages) handleMessage(channel, msg)
        } catch (e: ProtocolException) {
            log("Stream TNP inválido en canal $channel: ${e.message}; reiniciando canal")
            channels[channel].reset((sequence + 1) and 0xFFFF)
        }
    }

    private fun handleMessage(channel: Int, msg: TnpMessage) {
        when (msg.kind) {
            Tnp.KIND_COMMAND -> {
                val reply = Tnp.parseCommandReply(msg.body, msg.ability, msg.version) ?: return
                onCommandReply?.invoke(reply)
                val waiter: Waiter?
                synchronized(waiterLock) { waiter = waiters[reply.number] }
                if (waiter != null) {
                    val exp = waiter.expected
                    if (exp == null || exp == ANY_RESPONSE || exp == reply.command || reply.result != 0) {
                        waiter.queue.offer(reply)
                    }
                }
            }
            Tnp.KIND_VIDEO -> {
                if (channel in 2..7) {
                    val frame = Tnp.parseVideoFrame(msg.body, channel, key, decryptMedia)
                    if (frame != null) onVideo?.invoke(frame)
                }
            }
            Tnp.KIND_AUDIO -> {
                // Audio is intentionally not decoded in v1.x. Frames are still acknowledged.
            }
        }
    }

    private fun tick() {
        val now = System.currentTimeMillis()
        if (running.get() && now - lastReceived > 12_000) {
            close("Sin datos de la cámara durante 12 s.")
            return
        }
        val toResend = ArrayList<Pair<Long, Unacked>>()
        synchronized(sendLock) {
            for ((k, u) in unacked) {
                if (now - u.sentAt >= 300) toResend.add(k to u)
            }
        }
        for ((_, u) in toResend) {
            if (u.attempts >= 12) {
                close("La cámara no confirmó los paquetes enviados.")
                return
            }
            u.attempts += 1
            u.sentAt = now
            sendRaw(u.packet)
        }
        if (running.get() && now - lastSent >= 5000) {
            sendRaw(Tnp.alive())
        }
    }

    private fun sendRaw(packet: ByteArray) {
        synchronized(sendLock) {
            if (socket.isClosed) return
            val addr = peerAddress ?: return
            try {
                socket.send(DatagramPacket(packet, packet.size, addr, peerPort))
                lastSent = System.currentTimeMillis()
            } catch (e: Throwable) {
                if (running.get()) log("Error enviando UDP: ${e.message}")
            }
        }
    }

    private fun sendDrw(channel: Int, data: ByteArray, reliable: Boolean): Int {
        val seq: Int
        synchronized(sendLock) {
            seq = outgoingSeq[channel] and 0xFFFF
            outgoingSeq[channel] = (seq + 1) and 0xFFFF
            val packet = Tnp.drw(channel, seq, data)
            if (reliable) unacked[keyOf(channel, seq)] = Unacked(packet, System.currentTimeMillis(), 0)
            sendRaw(packet)
        }
        return seq
    }

    private fun keyOf(channel: Int, seq: Int): Long = (channel.toLong() shl 16) or (seq.toLong() and 0xFFFFL)

    companion object {
        /** Pass as expectedResponse to accept a reply of any command type (same command number). */
        const val ANY_RESPONSE = -1
    }

    /** Sends an authenticated TNP IO control command and waits for its matching reply if expected. */
    @Throws(Exception::class)
    fun execute(
        command: Int,
        data: ByteArray = ByteArray(0),
        expectedResponse: Int? = null,
        timeoutMs: Long = 5000
    ): CommandReply? {
        if (!isRunning()) throw ProtocolException("La cámara no está conectada.")
        if (key.isEmpty()) throw AuthenticationException(1, "Falta la clave del dispositivo.")
        var attempt = 0
        while (true) {
            val number: Int
            val waiter: Waiter?
            synchronized(waiterLock) {
                commandNumber = (commandNumber + 1) and 0xFFFF
                number = commandNumber
                waiter = if (expectedResponse != null) {
                    Waiter(expectedResponse, LinkedBlockingQueue<Any>(1)).also { waiters[number] = it }
                } else null
            }
            val nonce = Tnp.randomNonce(noncePrefix, 15)
            val body = Tnp.buildCommandBody(command, number, key, nonce, data)
            val message = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body, tnpVersion)
            sendDrw(0, message, reliable = true)
            if (waiter == null) return null
            try {
                val result = waiter.queue.poll(timeoutMs, TimeUnit.MILLISECONDS)
                    ?: throw CameraTimeoutException("Tiempo de espera agotado para el comando 0x%04x".format(command))
                if (result is Throwable) throw result
                val reply = result as CommandReply

                // TNP header version negotiation: older firmware replies with version 1.
                if (reply.version != tnpVersion && reply.version in 1..3 && attempt < 1) {
                    log("La cámara usa cabecera TNP v${reply.version}; reintentando comando.")
                    tnpVersion = reply.version
                    attempt++
                    continue
                }
                if (reply.result == 5 && tnpVersion != 1 && attempt < 1) {
                    log("La cámara rechazó la versión TNP $tnpVersion; probando v1.")
                    tnpVersion = 1
                    attempt++
                    continue
                }
                if (reply.result == 3 && attempt < 1) {
                    log("Nonce rechazado por la cámara; reintentando con nonce nuevo.")
                    attempt++
                    continue
                }
                if (reply.result != 0) {
                    throw AuthenticationException(reply.result, authMessage(reply.result))
                }
                if (reply.ability == 1) throw UnsupportedCommandException(command)
                return reply
            } finally {
                synchronized(waiterLock) { waiters.remove(number) }
            }
        }
    }

    private fun authMessage(result: Int): String = when (result) {
        1 -> "Clave del dispositivo rechazada (resultado 1)."
        2 -> "Clave del dispositivo incorrecta (resultado 2)."
        3 -> "Nonce rechazado (resultado 3)."
        4 -> "Prefijo de sesión nonce no coincide (resultado 4); se necesita una sesión PPPP nueva."
        5 -> "Versión de autenticación/TNP no soportada (resultado 5)."
        else -> "Autenticación rechazada por la cámara (resultado $result)."
    }

    /** Sends a command with no expected reply; used for PTZ stop, LED and restart. */
    fun executeNoWait(command: Int, data: ByteArray = ByteArray(0)) {
        if (!isRunning()) throw ProtocolException("La cámara no está conectada.")
        val number: Int
        synchronized(waiterLock) {
            commandNumber = (commandNumber + 1) and 0xFFFF
            number = commandNumber
        }
        val nonce = Tnp.randomNonce(noncePrefix, 15)
        val body = Tnp.buildCommandBody(command, number, key, nonce, data)
        val message = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body, tnpVersion)
        sendDrw(0, message, reliable = true)
    }
}
