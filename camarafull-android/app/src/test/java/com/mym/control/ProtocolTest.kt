package com.mym.control

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import javax.crypto.Cipher
import javax.crypto.spec.SecretKeySpec

class ProtocolTest {
    private fun hex(s: String): ByteArray {
        val clean = s.replace(" ", "")
        return ByteArray(clean.length / 2) { clean.substring(it * 2, it * 2 + 2).toInt(16).toByte() }
    }

    @Test
    fun authenticationMatchesObservedVector() {
        val auth = Tnp.authentication("123456789012345", "abcdefghijklmno")
        assertEquals(
            "6162636465666768696a6b6c6d6e6f2c47715541674a685a5533786167665000",
            Tnp.hex(auth)
        )
        assertEquals(32, auth.size)
    }

    @Test
    fun commandMessageLayoutMatchesProtocol() {
        val body = Tnp.buildCommandBody(0x0330, 1, "123456789012345", "abcdefghijklmno", byteArrayOf(0, 0, 0, 0))
        assertEquals(0x0330, Tnp.getU16(body, 0))
        assertEquals(1, Tnp.getU16(body, 2))
        assertEquals(0, Tnp.getU16(body, 4))
        assertEquals(4, Tnp.getU16(body, 6))
        assertArrayEquals(hex("6162636465666768696a6b6c6d6e6f2c47715541674a685a5533786167665000"), body.copyOfRange(8, 40))
        val msg = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body)
        assertEquals(2, msg[0].toInt())
        assertEquals(3, msg[1].toInt())
        assertEquals(0, msg[2].toInt())
        assertEquals(body.size, Tnp.getU32signed(msg, 4))
        assertEquals(8 + body.size, msg.size)
    }

    @Test
    fun commandReplyParsing() {
        val body = hex("033100010000000400000000") + ByteArray(28) + hex("deadbeef")
        val reply = Tnp.parseCommandReply(body, 0)
        assertNotNull(reply)
        assertEquals(0x0331, reply!!.command)
        assertEquals(1, reply.number)
        assertEquals(0, reply.result)
        assertArrayEquals(hex("deadbeef"), reply.data)
        assertEquals(0, reply.ability)
        val extra = hex("033100010002000400000000deadbeef") // extension length 2 invalid boundary handled below
        assertNull(Tnp.parseCommandReply(extra, 0))
    }

    @Test
    fun channelReassemblesOutOfOrderAndWraps() {
        val body = "respuesta de camara".toByteArray()
        val msg = Tnp.buildTnpMessage(Tnp.KIND_COMMAND, body)
        val chan = ChannelStream()
        val parts = listOf(msg.copyOfRange(0, 5), msg.copyOfRange(5, 13), msg.copyOfRange(13, msg.size))
        assertTrue(chan.feed(0, parts[0]).isEmpty())
        assertTrue(chan.feed(2, parts[2]).isEmpty())
        assertTrue(chan.feed(0, parts[0]).isEmpty()) // duplicate ignored
        val out = chan.feed(1, parts[1])
        assertEquals(1, out.size)
        assertArrayEquals(body, out[0].body)
        assertEquals(Tnp.KIND_COMMAND, out[0].kind)
        assertEquals(3, chan.expected)

        val dup = chan.feed(1, parts[1])
        assertTrue(dup.isEmpty())
        assertEquals(3, chan.expected)

        // 16-bit wrap: start at 65535, feed 0 then 65535
        val wrap = ChannelStream(65535)
        val m2 = Tnp.buildTnpMessage(Tnp.KIND_VIDEO, ByteArray(30) { it.toByte() })
        assertTrue(wrap.feed(0, m2.copyOfRange(4, m2.size)).isEmpty())
        val wrapped = wrap.feed(65535, m2.copyOfRange(0, 4))
        assertEquals(1, wrapped.size)
        assertEquals(30, wrapped[0].body.size)
        assertEquals(1, wrap.expected)
    }

    @Test
    fun frameOrderMergesKeyframeAfterPFrames() {
        fun frame(seq: Int, key: Boolean) = VideoFrame(
            data = ByteArray(4), sequence = seq, width = 1280, height = 720,
            timestampSec = 100, timestampMs = 0, keyframe = key,
            channel = if (key) 2 else 3, codec = 78, flags = 0, live = 0,
            onlineCount = 1, useCount = 1, day = 1
        )
        val order = FrameOrder()
        assertTrue(order.offer(frame(5, false)).isEmpty())
        assertTrue(order.offer(frame(2, false)).isEmpty())
        assertEquals(listOf(1, 2), order.offer(frame(1, true)).map { it.sequence })
        assertTrue(order.offer(frame(4, false)).isEmpty())
        assertEquals(listOf(3, 4, 5), order.offer(frame(3, false)).map { it.sequence })
    }

    @Test
    fun videoFrameHeaderAndIframeDecryption() {
        val key = "123456789012345"
        val aes = Cipher.getInstance("AES/ECB/NoPadding")
        aes.init(Cipher.ENCRYPT_MODE, SecretKeySpec((key + "0").toByteArray(Charsets.US_ASCII), "AES"))
        val plain = byteArrayOf(0, 0, 0, 1, 0x67, 0x42, 0x00, 0x1F, 0x11, 0x22, 0x33, 0x44, 0x55, 0x66, 0x77, 0x18,
            0, 0, 0, 1, 0x68, 0xCE.toByte(), 0x3C, 0x80.toByte(), 9, 8, 7, 6, 5, 4, 3, 2, 0x2A, 0x2B, 0x2C, 0x2D)
        val encrypted = aes.doFinal(plain.copyOfRange(4, 36))
        val payload = byteArrayOf(9, 8, 7, 6) + encrypted + ByteArray(10) { 0x55 }
        val hdr = ByteArray(24)
        Tnp.putU16(hdr, 0, Tnp.CODEC_H264)
        hdr[2] = 1
        Tnp.putU16(hdr, 6, 42)
        Tnp.putU16(hdr, 8, 1280)
        Tnp.putU16(hdr, 10, 720)
        Tnp.putU32(hdr, 12, 123456)
        Tnp.putU32(hdr, 20, 5000)
        hdr[5] = 1
        val body = hdr + payload
        val frame = Tnp.parseVideoFrame(body, 2, key)
        assertNotNull(frame)
        assertEquals(42, frame!!.sequence)
        assertEquals(1280, frame.width)
        assertEquals(720, frame.height)
        assertTrue(frame.keyframe)
        assertFalse(frame.isH265)
        val decoded = frame.data
        assertEquals(4 + 32 + 10, decoded.size)
        assertArrayEquals(byteArrayOf(9, 8, 7, 6), decoded.copyOfRange(0, 4))
        assertArrayEquals(plain.copyOfRange(4, 8), decoded.copyOfRange(4, 8))
        assertArrayEquals(plain.copyOfRange(32, 36), decoded.copyOfRange(32, 36))
        assertEquals(0x55, decoded[36].toInt() and 0xFF)
    }

    @Test
    fun keyRecoveryParsesIni() {
        val files = mapOf(
            "/etc/jffs2/yi_cfg.ini" to "lastP2pPwd = abcdefghijklmno\nlastUpdateP2pPwdTime=1\n",
            "/etc/jffs2/yi.conf" to "[identity]\np2pid=TNPABC12-123456-XYZ\ndev_key=0011223344556677\n",
            "/etc/jffs2/anyka_cfg.ini" to "[wireless]\nssid=CAM_4SFH05250526\npassword=12345678\n"
        )
        val r = KeyRecovery.parse(files)
        assertEquals(listOf("abcdefghijklmno"), r.keys)
        assertEquals("TNPABC12-123456-XYZ", r.p2pid)
        assertEquals("CAM_4SFH05250526", r.ssid)
        assertEquals("12345678", r.wifiPassword)
        val uid = Tnp.parseIdentity("TNPABC12-123456-XYZ")
        assertNotNull(uid)
        assertEquals(20, uid!!.size)
        assertEquals("TNPABC12", String(uid.copyOfRange(0, 8), Charsets.US_ASCII))
        assertEquals(123456, Tnp.getU32signed(uid, 8))
        assertEquals("XYZ", String(uid.copyOfRange(12, 15), Charsets.US_ASCII))
        assertNull(Tnp.parseIdentity("bad"))
    }

    @Test
    fun ppppEnvelopeAndAckLayout() {
        assertArrayEquals(hex("f1300000"), Tnp.lanSearch())
        assertArrayEquals(hex("f1d10006d10000010142"), Tnp.drwAck(0, 0x0142))
        val drw = Tnp.drw(2, 0x0102, byteArrayOf(0x0A, 0x0B))
        assertEquals(0xF1, drw[0].toInt() and 0xFF)
        assertEquals(0xD0, drw[1].toInt() and 0xFF)
        assertEquals(6, Tnp.getU16(drw, 2))
        assertEquals(0xD1, drw[4].toInt() and 0xFF)
        assertEquals(2, drw[5].toInt() and 0xFF)
        assertEquals(0x0102, Tnp.getU16(drw, 6))
        assertArrayEquals(byteArrayOf(0x0A, 0x0B), drw.copyOfRange(8, 10))
    }

    @Test
    fun jsonExtractionAndEscaping() {
        val body = "{\"direction\":\"up\", \"duration_ms\": 300, \"on\": true}"
        assertEquals("up", JsonUtil.string(body, "direction"))
        assertEquals(300, JsonUtil.int(body, "duration_ms"))
        assertEquals(true, JsonUtil.bool(body, "on"))
        assertEquals(null, JsonUtil.string(body, "missing"))
        assertEquals("\"a\\\"b\\n\"", LocalApiServer.jsonString("a\"b\n"))
    }

    @Test
    fun idrFrameOnAnyChannelIsRecognizedAsKeyframe() {
        fun frame(channel: Int, nalHeader: Int): VideoFrame? {
            val hdr = ByteArray(24)
            Tnp.putU16(hdr, 0, Tnp.CODEC_H264)
            Tnp.putU16(hdr, 6, 7)
            Tnp.putU16(hdr, 8, 1280)
            Tnp.putU16(hdr, 10, 720)
            val payload = byteArrayOf(0, 0, 0, 1, nalHeader.toByte(), 1, 2, 3)
            return Tnp.parseVideoFrame(hdr + payload, channel, "", decryptMedia = false)
        }
        // IDR (NAL tipo 5) por el canal 3, sin flag de keyframe: debe detectarse.
        val idr = frame(3, 0x65)
        assertNotNull(idr)
        assertTrue(idr!!.keyframe)
        // P-frame (NAL tipo 1) por el canal 3: no es keyframe.
        val p = frame(3, 0x41)
        assertNotNull(p)
        assertFalse(p!!.keyframe)
        // El canal 2 sigue siendo keyframe por protocolo.
        assertTrue(frame(2, 0x41)!!.keyframe)
    }
}
