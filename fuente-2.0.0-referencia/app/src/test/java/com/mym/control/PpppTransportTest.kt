package com.mym.control

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketTimeoutException
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

class PpppTransportTest {
    private class FakeCamera(
        val dropFirstCommand: Boolean = false,
        val replyVersion: Int = 2,
        val requireRawPunch: Boolean = false,
        val rawPunch: ByteArray? = null
    ) {
        val socket = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        val port: Int get() = socket.localPort
        private val running = Thread.currentThread()
        @Volatile var stop = false
        val commandCount = AtomicInteger(0)
        @Volatile var client: InetSocketAddress? = null
        private var commandDrops = 0
        private val outSeq = IntArray(8)
        private val worker = Thread({ loop() }, "FakeCamera").also { it.isDaemon = true; it.start() }

        init {
            socket.soTimeout = 150
        }

        private fun loop() {
            val buf = ByteArray(65535)
            while (!stop) {
                val dp = DatagramPacket(buf, buf.size)
                try {
                    socket.receive(dp)
                } catch (_: SocketTimeoutException) {
                    continue
                } catch (_: Throwable) {
                    break
                }
                val packet = buf.copyOf(dp.length)
                if (packet.size < 4 || (packet[0].toInt() and 0xFF) != 0xF1) continue
                client = dp.socketAddress as InetSocketAddress
                val type = packet[1].toInt() and 0xFF
                if (type == Tnp.TYPE_PUNCH) {
                    val payload = packet.copyOfRange(4, packet.size)
                    val ok = if (requireRawPunch) rawPunch != null && payload.contentEquals(rawPunch) else payload.size >= 20
                    if (ok) send(Tnp.envelope(Tnp.TYPE_P2P_RDY, payload.copyOfRange(0, minOf(20, payload.size))))
                } else if (type == Tnp.TYPE_DRW) {
                    handleDrw(packet)
                } else if (type == Tnp.TYPE_ALIVE) {
                    send(Tnp.aliveAck())
                }
            }
        }

        private fun handleDrw(packet: ByteArray) {
            if (packet.size < 8) return
            val channel = packet[5].toInt() and 0xFF
            val seq = Tnp.getU16(packet, 6)
            val data = packet.copyOfRange(8, packet.size)
            if (channel == 0 && data.size >= 8 + 40) {
                commandCount.incrementAndGet()
                if (dropFirstCommand && commandDrops++ == 0) return // dropped before ACK: client must retransmit
            }
            // Acknowledge immediately like the real camera.
            send(Tnp.drwAck(channel, seq))
            if (channel == 0 && data.size >= 8 + 40) {
                val body = data.copyOfRange(8, data.size)
                val command = Tnp.getU16(body, 0)
                val number = Tnp.getU16(body, 2)
                val payloadSize = Tnp.getU16(body, 6)
                val payload = body.copyOfRange(40, 40 + payloadSize)
                when (command) {
                    Tnp.CMD_FIRMWARE_REQ -> replyCommand(number, Tnp.CMD_FIRMWARE_RESP, 0, "6.0.24.10_TEST".toByteArray())
                    Tnp.CMD_DEVICE_INFO_REQ -> {
                        val info = ByteArray(120)
                        info[0] = 4
                        info[8] = 253.toByte()
                        Tnp.putU32(info, 40, 1024)
                        Tnp.putU32(info, 44, 2048)
                        replyCommand(number, Tnp.CMD_DEVICE_INFO_RESP, 0, info)
                    }
                    Tnp.CMD_SET_RESOLUTION_REQ -> replyCommand(number, Tnp.CMD_SET_RESOLUTION_RESP, 0, ByteArray(0))
                    Tnp.CMD_START_VIDEO -> {
                        sendVideo(2, keyframe = true, sequence = 10)
                        sendVideo(3, keyframe = false, sequence = 11)
                    }
                    Tnp.CMD_LIGHT_MODE_REQ -> replyCommand(number, Tnp.CMD_LIGHT_MODE_RESP, 0, ByteArray(0))
                    Tnp.CMD_PTZ_MOVE, Tnp.CMD_PTZ_STOP -> {
                        // PTZ sends no response.
                    }
                    else -> {
                        if (command == 0x0330) replyCommand(number, 0x0331, 1, ByteArray(0))
                        else replyCommand(number, command + 1, 0, ByteArray(0))
                    }
                }
            }
        }

        private fun replyCommand(number: Int, command: Int, result: Int, data: ByteArray) {
            val body = ByteArray(40 + data.size)
            Tnp.putU16(body, 0, command)
            Tnp.putU16(body, 2, number)
            Tnp.putU16(body, 4, 0)
            Tnp.putU16(body, 6, data.size)
            Tnp.putU32(body, 8, result)
            System.arraycopy(data, 0, body, 40, data.size)
            val msg = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body, replyVersion)
            val half = msg.size / 2
            sendDrw(0, msg.copyOfRange(0, half))
            sendDrw(0, msg.copyOfRange(half, msg.size))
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
            val msg = Tnp.buildTnpMessage(Tnp.KIND_VIDEO, hdr + payload)
            sendDrw(channel, msg)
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
            stop = true
            socket.close()
        }
    }

    private fun newClient(fake: FakeCamera): DiscoveredSession {
        val socket = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        val uid = "TNPABC12".toByteArray() + ByteArray(4) + "XYZ".toByteArray() + ByteArray(5)
        return DiscoveredSession(socket, uid, "127.0.0.1", fake.port, socket.localPort)
    }

    @Test
    fun fullCommandAndVideoFlowOverLoopback() {
        val fake = FakeCamera()
        val disc = newClient(fake)
        val logs = ArrayList<String>()
        val transport = PpppTransport(disc.socket, disc.uid, disc.ip, disc.port) { logs.add(it) }
        try {
            assertTrue(transport.open("abcdefghijklmno", 3000))
            transport.setKey("abcdefghijklmno")
            val fw = transport.execute(Tnp.CMD_FIRMWARE_REQ, ByteArray(0), Tnp.CMD_FIRMWARE_RESP, 3000)
            assertEquals("6.0.24.10_TEST", String(fw!!.data, Charsets.US_ASCII))
            val infoReply = transport.execute(Tnp.CMD_DEVICE_INFO_REQ, ByteArray(4), Tnp.CMD_DEVICE_INFO_RESP, 3000)
            val info = Tnp.parseDeviceInfo(infoReply!!.data, "6.0.24.10_TEST")
            assertEquals(253, info!!.hardwareVersion)
            assertEquals(1024, info.sdTotalMb)
            assertEquals(2048, info.sdFreeMb)

            val latch = CountDownLatch(2)
            val frames = ArrayList<VideoFrame>()
            transport.onVideo = { f ->
                synchronized(frames) { frames.add(f) }
                latch.countDown()
            }
            transport.execute(Tnp.CMD_START_VIDEO, Tnp.startVideoPayload(1, 1), null, 1000)
            assertTrue(latch.await(3, TimeUnit.SECONDS))
            assertEquals(2, frames.size)
            assertTrue(frames[0].keyframe)
            assertEquals(2, frames[0].channel)
            assertEquals(10, frames[0].sequence)
            assertEquals(1280, frames[0].width)
            assertEquals(720, frames[0].height)
            assertEquals(11, frames[1].sequence)
            assertEquals(3, frames[1].channel)
        } finally {
            transport.close("fin", notify = false)
            fake.stop()
        }
    }

    @Test
    fun lostCommandFragmentIsRetransmitted() {
        val fake = FakeCamera(dropFirstCommand = true)
        val disc = newClient(fake)
        val transport = PpppTransport(disc.socket, disc.uid, disc.ip, disc.port) { }
        try {
            assertTrue(transport.open("abcdefghijklmno", 3000))
            transport.setKey("abcdefghijklmno")
            val reply = transport.execute(Tnp.CMD_FIRMWARE_REQ, ByteArray(0), Tnp.CMD_FIRMWARE_RESP, 4000)
            assertEquals("6.0.24.10_TEST", String(reply!!.data, Charsets.US_ASCII))
            assertTrue("Expected a retransmission", fake.commandCount.get() >= 2)
        } finally {
            transport.close("fin", notify = false)
            fake.stop()
        }
    }

    @Test
    fun authErrorResultIsReported() {
        val fake = object {
            val server = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
            val thread = Thread {
                val buf = ByteArray(4096)
                while (!server.isClosed) {
                    val dp = DatagramPacket(buf, buf.size)
                    try { server.receive(dp) } catch (_: Throwable) { break }
                    val p = buf.copyOf(dp.length)
                    val type = p[1].toInt() and 0xFF
                    if (type == Tnp.TYPE_PUNCH) {
                        val r = Tnp.envelope(Tnp.TYPE_P2P_RDY, p.copyOfRange(4, p.size))
                        server.send(DatagramPacket(r, r.size, dp.address, dp.port))
                    } else if (type == Tnp.TYPE_DRW) {
                        val ch = p[5].toInt() and 0xFF
                        val seq = Tnp.getU16(p, 6)
                        val ack = Tnp.drwAck(ch, seq)
                        server.send(DatagramPacket(ack, ack.size, dp.address, dp.port))
                        val body = p.copyOfRange(16, p.size)
                        val number = Tnp.getU16(body, 2)
                        val rb = ByteArray(44)
                        Tnp.putU16(rb, 0, Tnp.CMD_FIRMWARE_RESP)
                        Tnp.putU16(rb, 2, number)
                        Tnp.putU16(rb, 6, 4)
                        Tnp.putU32(rb, 8, 1)
                        val msg = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, rb)
                        val drw = Tnp.drw(0, 0, msg)
                        server.send(DatagramPacket(drw, drw.size, dp.address, dp.port))
                    }
                }
            }.also { it.isDaemon = true; it.start() }
        }
        val socket = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        val uid = ByteArray(20)
        val transport = PpppTransport(socket, uid, "127.0.0.1", fake.server.localPort) { }
        try {
            assertTrue(transport.open("abcdefghijklmno", 3000))
            transport.setKey("abcdefghijklmno")
            var got = -1
            try {
                transport.execute(Tnp.CMD_FIRMWARE_REQ, ByteArray(0), Tnp.CMD_FIRMWARE_RESP, 3000)
            } catch (e: AuthenticationException) {
                got = e.result
            }
            assertEquals(1, got)
        } finally {
            transport.close("fin", notify = false)
            fake.server.close()
        }
    }

    @Test
    fun negotiatesOlderTnpHeaderVersion() {
        val fake = FakeCamera(replyVersion = 1)
        val disc = newClient(fake)
        val transport = PpppTransport(disc.socket, disc.uid, disc.ip, disc.port) { }
        try {
            assertTrue(transport.open("abcdefghijklmno", 3000))
            transport.setKey("abcdefghijklmno")
            val fw = transport.execute(Tnp.CMD_FIRMWARE_REQ, ByteArray(0), Tnp.CMD_FIRMWARE_RESP, 3000)
            assertEquals("6.0.24.10_TEST", String(fw!!.data, Charsets.US_ASCII))
            assertEquals(1, transport.tnpVersion)
            assertEquals(1, fw.version)
        } finally {
            transport.close("fin", notify = false)
            fake.stop()
        }
    }

    @Test
    fun punchFallsBackToRawDiscoveryPayload() {
        val uid = "TNPRAW01".toByteArray() + byteArrayOf(0, 0, 0, 7) + "RAWPAY".toByteArray() + ByteArray(3)
        val raw = uid + "RAWEX".toByteArray()
        val fake = FakeCamera(requireRawPunch = true, rawPunch = raw)
        val socket = DatagramSocket(InetSocketAddress(InetAddress.getByName("127.0.0.1"), 0))
        val disc = DiscoveredSession(socket, uid, "127.0.0.1", fake.port, socket.localPort, rawPayload = raw)
        val transport = PpppTransport(socket, uid, disc.ip, disc.port, { }, raw, ByteArray(0))
        try {
            assertTrue(transport.open("abcdefghijklmno", 5000))
            transport.setKey("abcdefghijklmno")
            val fw = transport.execute(Tnp.CMD_FIRMWARE_REQ, ByteArray(0), Tnp.CMD_FIRMWARE_RESP, 3000)
            assertEquals("6.0.24.10_TEST", String(fw!!.data, Charsets.US_ASCII))
        } finally {
            transport.close("fin", notify = false)
            fake.stop()
        }
    }

    @Test
    fun port6000Helpers() {
        assertEquals(70, Port6000.XOR_MASK_FOR_TEST.length)
        val json = Port6000.buildApBindJson("MiCasa", "clave123", "BIND")
        assertTrue(json.contains("\"operator\":\"ap_bind\""))
        assertTrue(json.contains("b=BIND&s="))
        val preview = Port6000.parsePreview("{\"did\":\"A007N\",\"tnp_uid\":\"TNPABC-123456-XYZ\",\"state\":\"OK\",\"with_ptz\":\"1\"}")
        assertEquals("A007N", preview.did)
        assertEquals("TNPABC-123456-XYZ", preview.tnpUid)
        assertEquals(true, preview.withPtz)
        assertEquals("OK", preview.state)
        assertTrue(Port6000.buildPreviewJson(123).contains("\"ap_preview\""))
    }
}
