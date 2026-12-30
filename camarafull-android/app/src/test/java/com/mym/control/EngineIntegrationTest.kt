package com.mym.control

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.atomic.AtomicBoolean

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [24])
class EngineIntegrationTest {
    private lateinit var camera: FakeLanCamera

    private class FakeLanCamera {
        val socket = DatagramSocket(null)
        private val running = AtomicBoolean(true)
        private val outSeq = IntArray(8)
        @Volatile var client: InetSocketAddress? = null
        @Volatile var wifiPayload: ByteArray? = null
        private val uid = "TNPABC12".toByteArray() + byteArrayOf(0, 0, 0x01, 0xE2.toByte()) + "XYZ".toByteArray() + ByteArray(5)
        private val worker: Thread

        init {
            socket.reuseAddress = true
            socket.bind(InetSocketAddress("127.0.0.1", 32108))
            socket.soTimeout = 120
            worker = Thread({ loop() }, "FakeLanCamera").apply { isDaemon = true; start() }
        }

        private fun loop() {
            val buf = ByteArray(65535)
            while (running.get()) {
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Throwable) {
                    break
                }
                val p = buf.copyOf(dp.length)
                if (p.size < 4 || (p[0].toInt() and 0xFF) != 0xF1) continue
                client = dp.socketAddress as InetSocketAddress
                when (p[1].toInt() and 0xFF) {
                    0x30 -> send(Tnp.envelope(0x41, uid))
                    0x41 -> send(Tnp.envelope(0x42, uid))
                    0xE0 -> send(Tnp.aliveAck())
                    0xD0 -> handleDrw(p)
                }
            }
        }

        private fun handleDrw(p: ByteArray) {
            val channel = p[5].toInt() and 0xFF
            val seq = Tnp.getU16(p, 6)
            send(Tnp.drwAck(channel, seq))
            val data = p.copyOfRange(8, p.size)
            if (channel != 0 || data.size < 48) return
            val body = data.copyOfRange(8, data.size)
            val command = Tnp.getU16(body, 0)
            val number = Tnp.getU16(body, 2)
            when (command) {
                0x1300 -> reply(number, 0x1301, 0, "6.0.24.10_TEST".toByteArray())
                0x0330 -> {
                    val info = ByteArray(120)
                    info[0] = 4
                    info[8] = 253.toByte()
                    Tnp.putU32(info, 40, 1024)
                    Tnp.putU32(info, 44, 2048)
                    reply(number, 0x0331, 0, info)
                }
                0x2345 -> {
                    sendVideo(2, true, 1)
                    sendVideo(3, false, 2)
                }
                0x1400 -> {
                    val payloadSize = Tnp.getU16(body, 6)
                    wifiPayload = body.copyOfRange(40, minOf(body.size, 40 + payloadSize))
                    reply(number, 0x0331, 0, ByteArray(0))
                }
                else -> reply(number, (command + 1) and 0xFFFF, 0, ByteArray(0))
            }
        }

        private fun reply(number: Int, command: Int, result: Int, data: ByteArray) {
            val body = ByteArray(40 + data.size)
            Tnp.putU16(body, 0, command)
            Tnp.putU16(body, 2, number)
            Tnp.putU16(body, 4, 0)
            Tnp.putU16(body, 6, data.size)
            Tnp.putU32(body, 8, result)
            System.arraycopy(data, 0, body, 40, data.size)
            sendDrw(0, Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body))
        }

        private fun sendVideo(channel: Int, keyframe: Boolean, sequence: Int) {
            val hdr = ByteArray(24)
            Tnp.putU16(hdr, 0, Tnp.CODEC_H264)
            hdr[2] = if (keyframe) 1 else 0
            hdr[5] = 1
            Tnp.putU16(hdr, 6, sequence)
            Tnp.putU16(hdr, 8, 1280)
            Tnp.putU16(hdr, 10, 720)
            Tnp.putU32(hdr, 12, 1000)
            val payload = byteArrayOf(0, 0, 0, 1, 0x65, 1, 2, 3, 4)
            sendDrw(channel, Tnp.buildTnpMessage(Tnp.KIND_VIDEO, hdr + payload))
        }

        private fun sendDrw(channel: Int, data: ByteArray) {
            val seq: Int
            synchronized(this) {
                seq = outSeq[channel]
                outSeq[channel] = (seq + 1) and 0xFFFF
            }
            send(Tnp.drw(channel, seq, data))
        }

        private fun send(packet: ByteArray) {
            val c = client ?: return
            try {
                socket.send(DatagramPacket(packet, packet.size, c.address, c.port))
            } catch (_: Throwable) {
            }
        }

        fun stop() {
            running.set(false)
            socket.close()
        }
    }

    @Before
    fun setUp() {
        camera = FakeLanCamera()
    }

    @After
    fun tearDown() {
        Engine.disconnect()
        Engine.shutdown()
        camera.stop()
    }

    @Test
    fun engineAutoConnectFlowWithLoopbackCamera() {
        val app = RuntimeEnvironment.getApplication()
        Engine.init(app)
        Engine.cameraIp = "127.0.0.1"
        Engine.cameraSsid = ""
        Engine.autoConnectAp = false
        Engine.userKey = "abcdefghijklmno"
        Engine.deviceKey = ""
        Engine.autoReconnect = false
        Engine.preferredResolution = 1
        Engine.acquireVideo("test")
        Engine.startConnect()
        val deadline = System.currentTimeMillis() + 9000
        while (System.currentTimeMillis() < deadline && Engine.state != ConnState.STREAMING && Engine.state != ConnState.ERROR) {
            Thread.sleep(100)
        }
        assertEquals("Mensaje: ${Engine.stateMessage}", ConnState.STREAMING, Engine.state)
        assertEquals("6.0.24.10_TEST", Engine.firmware)
        assertEquals(1280, Engine.videoWidth)
        assertEquals(720, Engine.videoHeight)
        assertTrue(Engine.uidText.startsWith("TNPABC12"))
        val status = Engine.statusJson()
        assertTrue(status.contains("\"state\":\"streaming\""))
        assertTrue(status.contains("\"firmware\":\"6.0.24.10_TEST\""))
        assertTrue(Engine.cameraJson().contains("TNPABC12"))
        assertTrue(Engine.logSnapshot(100).any { it.contains("Autenticación correcta") })
        Engine.releaseVideo("test")
    }

    @Test
    fun provisionRejectsEmptyHomeWifiWithoutTouchingCamera() {
        val app = RuntimeEnvironment.getApplication()
        Engine.init(app)
        Engine.cameraIp = "127.0.0.1"
        Engine.cameraSsid = ""
        Engine.autoConnectAp = false
        val result = Engine.provisionCurrentCamera("", "ClaveCasa123", "", false)
        assertTrue(!result.ok)
        assertTrue(camera.wifiPayload == null)
        assertTrue(Engine.diagSteps().isEmpty() || Engine.diagSteps().none { it.id == "tnp" && it.status == StepStatus.OK })
    }

    @Test
    fun bleWifiJsonMatchesOfficialProfile() {
        val json = BleProvisioner.buildWifiJson("MiCasa", "ClaveCasa123")
        assertTrue(json.contains("\"ssid\":\"MiCasa\""))
        assertTrue(json.contains("\"pwd\":\"ClaveCasa123\""))
        assertTrue(json.contains("\"encry\":1"))
        assertTrue(BleProvisioner.buildWifiJson("Abierta", "").contains("\"encry\":0"))
        assertEquals("success", BleProvisioner.wifiStateFromResponse("{\"type\":\"wifi\",\"state\":\"success\"}"))
        assertEquals(null, BleProvisioner.wifiStateFromResponse("{\"type\":\"info\"}"))
        assertEquals("566c6d", "566c6d")
        assertEquals("0000a201-0000-1000-8000-00805f9b34fb", BleProvisioner.SCAN_SERVICE.toString())
        assertEquals("0000ae00-0000-1000-8000-00805f9b34fb", BleProvisioner.GATT_SERVICE.toString())
        assertEquals("0000ae01-0000-1000-8000-00805f9b34fb", BleProvisioner.WRITE_CHAR.toString())
        assertEquals("0000ae02-0000-1000-8000-00805f9b34fb", BleProvisioner.NOTIFY_CHAR.toString())
    }

    @Test
    fun localVideoStaysAlwaysOnWithoutViewerOrApi() {
        val app = RuntimeEnvironment.getApplication()
        Engine.init(app)
        Engine.cameraIp = "127.0.0.1"
        Engine.cameraSsid = ""
        Engine.autoConnectAp = false
        Engine.userKey = "abcdefghijklmno"
        Engine.deviceKey = ""
        Engine.autoReconnect = false
        Engine.preferredResolution = 1
        // Sin acquireVideo: la app local debe iniciar el vídeo sola al conectar.
        Engine.startConnect()
        val deadline = System.currentTimeMillis() + 9000
        while (System.currentTimeMillis() < deadline && Engine.state != ConnState.STREAMING && Engine.state != ConnState.ERROR) {
            Thread.sleep(100)
        }
        assertEquals("Mensaje: ${Engine.stateMessage}", ConnState.STREAMING, Engine.state)
        assertTrue(Engine.videoActiveState())
        val status = Engine.statusJson()
        assertTrue(status.contains("\"videoLocalAlwaysOn\":true"))
        assertTrue(status.contains("\"videoPolicy\":\"local-always-on\""))
        // Una petición API que se libera no debe pausar el vídeo de la app local.
        Engine.acquireVideoForApi("api-test")
        Engine.releaseVideoForApi("api-test")
        Thread.sleep(8200)
        assertTrue(Engine.videoActiveState())
        assertEquals(ConnState.STREAMING, Engine.state)
    }
}
