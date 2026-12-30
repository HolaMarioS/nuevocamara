package com.mym.control

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import javax.crypto.Cipher
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

class ProtocolException(message: String) : Exception(message)
class AuthenticationException(val result: Int, message: String) : Exception(message)
class CameraTimeoutException(message: String) : Exception(message)
class UnsupportedCommandException(command: Int) : Exception("Comando no soportado por la cámara: 0x%04x".format(command))

object Tnp {
    const val PPPP_MAGIC = 0xF1
    const val TYPE_LAN_SEARCH = 0x30
    const val TYPE_PUNCH = 0x41
    const val TYPE_P2P_RDY = 0x42
    const val TYPE_DRW = 0xD0
    const val TYPE_DRW_ACK = 0xD1
    const val TYPE_ALIVE = 0xE0
    const val TYPE_ALIVE_ACK = 0xE1
    const val TYPE_CLOSE = 0xF0

    const val TNP_VERSION = 2
    const val KIND_VIDEO = 1
    const val KIND_AUDIO = 2
    const val KIND_COMMAND = 3

    const val CMD_FIRMWARE_REQ = 0x1300
    const val CMD_FIRMWARE_RESP = 0x1301
    const val CMD_DEVICE_INFO_REQ = 0x0330
    const val CMD_DEVICE_INFO_RESP = 0x0331
    const val CMD_START_VIDEO = 0x2345
    const val CMD_STOP_VIDEO = 0x02FF
    const val CMD_SET_RESOLUTION_REQ = 0x1311
    const val CMD_SET_RESOLUTION_RESP = 0x1312
    const val CMD_LIGHT_MODE_REQ = 0x1380
    const val CMD_LIGHT_MODE_RESP = 0x1381
    const val CMD_SET_ROTATION_REQ = 0x131F
    const val CMD_SET_ROTATION_RESP = 0x1320
    const val CMD_SET_TRACKING_REQ = 0x400B
    const val CMD_SET_TRACKING_RESP = 0x400C
    const val CMD_PTZ_MOVE = 0x4012
    const val CMD_PTZ_STOP = 0x4013
    const val CMD_RESTART = 0x1309
    const val CMD_SET_WIFI_INFO_REQ = 0x1400
    const val CMD_SET_WIFI_INFO_RESP = 0x1401
    const val CMD_SET_NEW_WIFI_REQ = 0x1405
    const val CMD_SET_NEW_WIFI_RESP = 0x1406
    const val CMD_SET_AP_MODE_REQ = 0x5C00
    const val CMD_SET_AP_MODE_RESP = 0x5C01
    const val CMD_LED_REQ = 0x4869
    const val CMD_LED_RESP = 0x4877
    const val CMD_CAMERA_SLEEP_REQ = 0x4868
    const val CMD_CAMERA_SLEEP_RESP = 0x4876
    const val CMD_DEVICE_INFO_ALT_REQ = 0x0300
    const val CMD_DEVICE_INFO_ALT_RESP = 0x0301

    const val CODEC_H264 = 78
    const val CODEC_H265 = 81

    private val BASE64 = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789+/".toCharArray()
    private val NONCE_CHARS = "0123456789abcdefghijklmnopqrstuvwxyzABCDEFGHIJKLMNOPQRSTUVWXYZ".toCharArray()
    private val rng = SecureRandom()

    fun envelope(type: Int, payload: ByteArray = ByteArray(0)): ByteArray {
        val out = ByteArray(4 + payload.size)
        out[0] = PPPP_MAGIC.toByte()
        out[1] = (type and 0xFF).toByte()
        out[2] = ((payload.size ushr 8) and 0xFF).toByte()
        out[3] = (payload.size and 0xFF).toByte()
        System.arraycopy(payload, 0, out, 4, payload.size)
        return out
    }

    fun lanSearch(): ByteArray = envelope(TYPE_LAN_SEARCH)
    fun punch(uid: ByteArray): ByteArray = envelope(TYPE_PUNCH, uid)
    fun p2pReady(uid: ByteArray): ByteArray = envelope(TYPE_P2P_RDY, uid)
    fun alive(): ByteArray = envelope(TYPE_ALIVE)
    fun aliveAck(): ByteArray = envelope(TYPE_ALIVE_ACK)
    fun close(): ByteArray = envelope(TYPE_CLOSE)

    fun drwAck(channel: Int, sequence: Int): ByteArray {
        val payload = byteArrayOf(
            0xD1.toByte(), (channel and 0xFF).toByte(),
            0x00, 0x01,
            ((sequence ushr 8) and 0xFF).toByte(), (sequence and 0xFF).toByte()
        )
        return envelope(TYPE_DRW_ACK, payload)
    }

    fun drw(channel: Int, sequence: Int, data: ByteArray): ByteArray {
        val payload = ByteArray(4 + data.size)
        payload[0] = 0xD1.toByte()
        payload[1] = (channel and 0xFF).toByte()
        payload[2] = ((sequence ushr 8) and 0xFF).toByte()
        payload[3] = (sequence and 0xFF).toByte()
        System.arraycopy(data, 0, payload, 4, data.size)
        return envelope(TYPE_DRW, payload)
    }

    fun base64(bytes: ByteArray): String {
        val sb = StringBuilder(((bytes.size + 2) / 3) * 4)
        var i = 0
        while (i < bytes.size) {
            val b0 = bytes[i].toInt() and 0xFF
            val b1 = if (i + 1 < bytes.size) bytes[i + 1].toInt() and 0xFF else 0
            val b2 = if (i + 2 < bytes.size) bytes[i + 2].toInt() and 0xFF else 0
            sb.append(BASE64[b0 ushr 2])
            sb.append(BASE64[((b0 and 0x03) shl 4) or (b1 ushr 4)])
            if (i + 1 < bytes.size) sb.append(BASE64[((b1 and 0x0F) shl 2) or (b2 ushr 6)]) else sb.append('=')
            if (i + 2 < bytes.size) sb.append(BASE64[b2 and 0x3F]) else sb.append('=')
            i += 3
        }
        return sb.toString()
    }

    fun randomNonce(prefix: String, length: Int = 15): String {
        val sb = StringBuilder(length)
        sb.append(prefix.take(7))
        while (sb.length < length) sb.append(NONCE_CHARS[rng.nextInt(NONCE_CHARS.size)])
        return sb.toString()
    }

    fun randomAlnum(length: Int): String {
        val sb = StringBuilder(length)
        repeat(length) { sb.append(NONCE_CHARS[rng.nextInt(NONCE_CHARS.size)]) }
        return sb.toString()
    }

    /** auth = nonce + "," + Base64(HMAC-SHA1(key, "user=xiaoyiuser&nonce="+nonce))[0:15], padded to 32 bytes. */
    fun authentication(key: String, nonce: String): ByteArray {
        val mac = Mac.getInstance("HmacSHA1")
        mac.init(SecretKeySpec(key.toByteArray(Charsets.UTF_8), "HmacSHA1"))
        val digest = mac.doFinal(("user=xiaoyiuser&nonce=" + nonce).toByteArray(Charsets.UTF_8))
        val b64 = base64(digest)
        val text = (nonce + "," + b64.substring(0, minOf(15, b64.length))).toByteArray(Charsets.US_ASCII)
        val out = ByteArray(32)
        System.arraycopy(text, 0, out, 0, minOf(32, text.size))
        return out
    }

    fun buildCommandBody(command: Int, number: Int, key: String, nonce: String, data: ByteArray): ByteArray {
        val out = ByteArray(40 + data.size)
        putU16(out, 0, command)
        putU16(out, 2, number)
        putU16(out, 4, 0)
        putU16(out, 6, data.size)
        val auth = authentication(key, nonce)
        System.arraycopy(auth, 0, out, 8, 32)
        System.arraycopy(data, 0, out, 40, data.size)
        return out
    }

    fun buildTnpMessage(kind: Int, body: ByteArray, version: Int = TNP_VERSION, ability: Int = 0): ByteArray {
        val out = ByteArray(8 + body.size)
        out[0] = version.toByte()
        out[1] = (kind and 0xFF).toByte()
        out[2] = (ability and 0xFF).toByte()
        out[3] = 0
        putU32(out, 4, body.size)
        System.arraycopy(body, 0, out, 8, body.size)
        return out
    }

    fun parseCommandReply(body: ByteArray, ability: Int, version: Int = TNP_VERSION): CommandReply? {
        if (body.size < 40) return null
        val command = getU16(body, 0)
        val number = getU16(body, 2)
        val extra = getU16(body, 4)
        val size = getU16(body, 6)
        val result = getU32signed(body, 8)
        val start = 40 + extra
        if (start < 0 || start + size > body.size) return null
        return CommandReply(command, number, result, body.copyOfRange(start, start + size), ability, version)
    }

    fun parseVideoFrame(body: ByteArray, channel: Int, key: String, decryptMedia: Boolean = true): VideoFrame? {
        if (body.size < 24) return null
        val codec = getU16(body, 0)
        val flags = body[2].toInt() and 0xFF
        val live = body[3].toInt() and 0xFF
        val online = body[4].toInt() and 0xFF
        val useCount = body[5].toInt() and 0xFF
        val sequence = getU16(body, 6)
        val width = getU16(body, 8)
        val height = getU16(body, 10)
        val seconds = getU32signed(body, 12)
        val day = body[16].toInt() and 0xFF
        val millis = getU32signed(body, 20)
        var data = body.copyOfRange(24, body.size)
        // Keyframe por canal/flag oficial + respaldo: si el NAL es un IDR/IRAP real
        // (algunas cámaras entregan el I-frame por un canal distinto sin marcar flags).
        val keyframe = channel == 2 || channel == 4 ||
            ((channel == 6 || channel == 7) && (flags and 1) == 1) ||
            nalLooksLikeKeyframe(data, codec)
        // AP/factory mode disables media encryption; stock station mode AES-encrypts I-frame bytes 4..35.
        if (keyframe && key.length == 15 && data.size >= 36 && decryptMedia) {
            try {
                val dec = decryptIFrame(data, key)
                if (looksLikeNal(dec, 4) || !looksLikeNal(data, 4)) {
                    data = dec
                }
            } catch (_: Throwable) {
                // Keep raw bytes if the device uses a different media key.
            }
        }
        return VideoFrame(
            data = data,
            sequence = sequence,
            width = width,
            height = height,
            timestampSec = seconds,
            timestampMs = millis,
            keyframe = keyframe,
            channel = channel,
            codec = codec,
            flags = flags,
            live = live,
            onlineCount = online,
            useCount = useCount,
            day = day
        )
    }

    /** Comprueba en el primer NAL (Annex B) si es un IDR H.264 (tipo 5) o IRAP H.265 (16..21). */
    private fun nalLooksLikeKeyframe(data: ByteArray, codec: Int): Boolean {
        var i = 0
        while (i + 3 < data.size) {
            val b0 = data[i].toInt() and 0xFF
            val b1 = data[i + 1].toInt() and 0xFF
            val b2 = data[i + 2].toInt() and 0xFF
            if (b0 == 0 && b1 == 0 && b2 == 1) {
                val off = i + 3
                if (off >= data.size) return false
                val h = data[off].toInt() and 0xFF
                return if (codec == Tnp.CODEC_H265) {
                    ((h ushr 1) and 0x3F) in 16..21
                } else {
                    (h and 0x1F) == 5
                }
            }
            if (b0 == 0 && b1 == 0 && b2 == 0 && i + 4 < data.size && (data[i + 3].toInt() and 0xFF) == 1) {
                val off = i + 4
                if (off >= data.size) return false
                val h = data[off].toInt() and 0xFF
                return if (codec == Tnp.CODEC_H265) {
                    ((h ushr 1) and 0x3F) in 16..21
                } else {
                    (h and 0x1F) == 5
                }
            }
            i++
        }
        return false
    }

    private fun looksLikeNal(data: ByteArray, off: Int): Boolean {
        if (off >= data.size) return false
        if (hasAnnexBStart(data, off)) return true
        val b = data[off].toInt() and 0xFF
        if ((b and 0x80) != 0) return false
        val h264 = b and 0x1F
        if (h264 in 1..12) return true
        val h265 = (b ushr 1) and 0x3F
        return h265 in 0..40
    }

    private fun hasAnnexBStart(data: ByteArray, off: Int): Boolean {
        if (off + 3 <= data.size && data[off].toInt() == 0 && data[off + 1].toInt() == 0 &&
            ((data[off + 2].toInt() == 1) || (off + 4 <= data.size && data[off + 2].toInt() == 0 && data[off + 3].toInt() == 1))
        ) return true
        return false
    }

    private fun decryptIFrame(data: ByteArray, key: String): ByteArray {
        val aesKey = (key + "0").toByteArray(Charsets.US_ASCII)
        if (aesKey.size != 16 && aesKey.size != 24 && aesKey.size != 32) return data
        val cipher = Cipher.getInstance("AES/ECB/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(aesKey, "AES"))
        val block1 = cipher.doFinal(data, 4, 16)
        val block2 = cipher.doFinal(data, 20, 16)
        val out = data.copyOf()
        System.arraycopy(block1, 0, out, 4, 16)
        System.arraycopy(block2, 0, out, 20, 16)
        return out
    }

    fun putU16(buf: ByteArray, off: Int, v: Int) {
        buf[off] = ((v ushr 8) and 0xFF).toByte()
        buf[off + 1] = (v and 0xFF).toByte()
    }

    fun putU32(buf: ByteArray, off: Int, v: Int) {
        buf[off] = ((v ushr 24) and 0xFF).toByte()
        buf[off + 1] = ((v ushr 16) and 0xFF).toByte()
        buf[off + 2] = ((v ushr 8) and 0xFF).toByte()
        buf[off + 3] = (v and 0xFF).toByte()
    }

    fun getU16(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 8) or (buf[off + 1].toInt() and 0xFF)

    fun getU32signed(buf: ByteArray, off: Int): Int =
        ((buf[off].toInt() and 0xFF) shl 24) or
            ((buf[off + 1].toInt() and 0xFF) shl 16) or
            ((buf[off + 2].toInt() and 0xFF) shl 8) or
            (buf[off + 3].toInt() and 0xFF)

    fun getU32Long(buf: ByteArray, off: Int): Long = getU32signed(buf, off).toLong() and 0xFFFFFFFFL

    fun beInt(v: Int): ByteArray = byteArrayOf(
        ((v ushr 24) and 0xFF).toByte(),
        ((v ushr 16) and 0xFF).toByte(),
        ((v ushr 8) and 0xFF).toByte(),
        (v and 0xFF).toByte()
    )

    fun beShort(v: Int): ByteArray = byteArrayOf(((v ushr 8) and 0xFF).toByte(), (v and 0xFF).toByte())

    fun startVideoPayload(useCount: Int, resolution: Int): ByteArray =
        byteArrayOf((useCount and 0xFF).toByte(), (resolution and 0xFF).toByte(), 1, 0)

    fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02x".format(it.toInt() and 0xFF) }

    fun printable(bytes: ByteArray): String {
        val sb = StringBuilder()
        for (b in bytes) {
            val v = b.toInt() and 0xFF
            if (v in 0x20..0x7E) sb.append(v.toChar()) else sb.append('.')
        }
        return sb.toString()
    }

    fun parseDeviceInfo(data: ByteArray, firmware: String = ""): CameraInfo? {
        if (data.size < 55) return null
        val ifaceVer = data[0].toInt() and 0xFF
        val lossRate = data[1].toInt() and 0xFF
        val tfStat = data[2].toInt() and 0xFF
        val internetLoss = data[3].toInt() and 0xFF
        val hwVer = data[8].toInt() and 0xFF
        val total = getU32Long(data, 40)
        val free = getU32Long(data, 44)
        val closeCam = data[48].toInt() == 1
        val closeLight = data[49].toInt() == 1
        val recordMode = data[52].toInt() and 0xFF
        val flipped = data[54].toInt() == 1
        val isUtcRaw: Int
        val dayNight: Int
        var motionTracking = false
        var presets = 0
        var signalQuality = 0
        if (hwVer == 1) {
            dayNight = data[10].toInt() and 0xFF
            isUtcRaw = data[14].toInt() and 0xFF
        } else {
            isUtcRaw = data[9].toInt() and 0xFF
            dayNight = data[10].toInt() and 0xFF
            if (data.size >= 69) {
                presets = (data[56].toInt() and 0xFF).coerceAtMost(8)
                motionTracking = data[68].toInt() == 1
            }
            if (data.size >= 95) signalQuality = (data[94].toInt() and 0xFF).coerceIn(0, 100)
        }
        return CameraInfo(
            firmware = firmware,
            interfaceVersion = ifaceVer,
            hardwareVersion = hwVer,
            isUtc = isUtcRaw == 1,
            tfStatus = tfStat,
            sdTotalMb = total,
            sdFreeMb = free,
            cameraOff = closeCam,
            ledOff = closeLight,
            flipped = flipped,
            dayNightMode = if (dayNight in 1..3) dayNight else 1,
            recordMode = recordMode,
            motionTracking = motionTracking,
            presetCount = presets,
            lossRate = lossRate,
            internetLossRate = internetLoss,
            signalQuality = signalQuality
        )
    }

    fun parseIdentity(text: String): ByteArray? {
        val parts = text.trim().split('-')
        if (parts.size != 3) return null
        val prefix = parts[0]
        val suffix = parts[2]
        if (prefix.isEmpty() || prefix.length > 8 || suffix.isEmpty() || suffix.length > 8) return null
        val serial = parts[1].toLongOrNull() ?: return null
        if (serial < 0 || serial > 0xFFFFFFFFL) return null
        val uid = ByteArray(20)
        val p = prefix.toByteArray(Charsets.US_ASCII)
        System.arraycopy(p, 0, uid, 0, minOf(p.size, 8))
        putU32(uid, 8, serial.toInt())
        val s = suffix.toByteArray(Charsets.US_ASCII)
        System.arraycopy(s, 0, uid, 12, minOf(s.size, 8))
        return uid
    }
}

data class CommandReply(
    val command: Int,
    val number: Int,
    val result: Int,
    val data: ByteArray,
    val ability: Int,
    val version: Int = Tnp.TNP_VERSION
)

data class VideoFrame(
    val data: ByteArray,
    val sequence: Int,
    val width: Int,
    val height: Int,
    val timestampSec: Int,
    val timestampMs: Int,
    val keyframe: Boolean,
    val channel: Int,
    val codec: Int,
    val flags: Int,
    val live: Int,
    val onlineCount: Int,
    val useCount: Int,
    val day: Int
) {
    val isH265: Boolean get() = codec == Tnp.CODEC_H265
    val mime: String get() = if (isH265) "video/hevc" else "video/avc"
}

data class CameraInfo(
    val firmware: String,
    val interfaceVersion: Int,
    val hardwareVersion: Int,
    val isUtc: Boolean,
    val tfStatus: Int,
    val sdTotalMb: Long,
    val sdFreeMb: Long,
    val cameraOff: Boolean,
    val ledOff: Boolean,
    val flipped: Boolean,
    val dayNightMode: Int,
    val recordMode: Int,
    val motionTracking: Boolean,
    val presetCount: Int,
    val lossRate: Int,
    val internetLossRate: Int,
    val signalQuality: Int
)

data class TnpMessage(val kind: Int, val ability: Int, val body: ByteArray, val version: Int)

/**
 * Reassembles one reliable ordered PPPP channel from 16-bit DRW sequence numbers and
 * splits the byte stream into TNP messages.
 */
class ChannelStream(var expected: Int = 0) {
    private val pending = HashMap<Int, ByteArray>()
    private val queue = ByteQueue()

    fun reset(startAt: Int = 0) {
        pending.clear()
        queue.clear()
        expected = startAt and 0xFFFF
    }

    fun feed(sequence: Int, data: ByteArray): List<TnpMessage> {
        val seq = sequence and 0xFFFF
        val distance = (seq - expected) and 0xFFFF
        if (distance >= 0x8000) return emptyList() // duplicate / already delivered
        if (distance > 2048) {
            // Large loss: drop the partial stream and resume at the newest fragment.
            pending.clear()
            queue.clear()
            expected = seq
        }
        if (!pending.containsKey(seq)) pending[seq] = data
        while (pending.containsKey(expected)) {
            val chunk = pending.remove(expected)!!
            queue.append(chunk)
            expected = (expected + 1) and 0xFFFF
        }
        return drainMessages()
    }

    private fun drainMessages(): List<TnpMessage> {
        val out = ArrayList<TnpMessage>()
        while (queue.size >= 8) {
            val head = queue.peek(8)
            val version = head[0].toInt() and 0xFF
            val kind = head[1].toInt() and 0xFF
            val ability = head[2].toInt() and 0xFF
            val size = Tnp.getU32signed(head, 4)
            if (version !in 1..3 || kind !in 1..3 || size < 0 || size > 8 * 1024 * 1024) {
                queue.clear()
                throw ProtocolException("Cabecera TNP inválida (v=$version tipo=$kind tamaño=$size)")
            }
            if (queue.size < 8 + size) break
            queue.consume(8)
            val body = queue.take(size)
            out.add(TnpMessage(kind, ability, body, version))
        }
        return out
    }

    private class ByteQueue {
        private var data = ByteArray(8192)
        private var start = 0
        private var end = 0
        val size: Int get() = end - start

        private fun ensure(extra: Int) {
            if (end + extra <= data.size) return
            if (start > 0) {
                System.arraycopy(data, start, data, 0, end - start)
                end -= start
                start = 0
            }
            if (end + extra > data.size) {
                var cap = data.size
                while (cap < end + extra) cap *= 2
                data = data.copyOf(cap)
            }
        }

        fun append(bytes: ByteArray) {
            ensure(bytes.size)
            System.arraycopy(bytes, 0, data, end, bytes.size)
            end += bytes.size
        }

        fun peek(n: Int): ByteArray = data.copyOfRange(start, start + n)

        fun consume(n: Int) {
            start += n
            if (start == end) {
                start = 0
                end = 0
            }
        }

        fun take(n: Int): ByteArray {
            val out = data.copyOfRange(start, start + n)
            consume(n)
            return out
        }

        fun clear() {
            start = 0
            end = 0
        }
    }
}

/** Orders interleaved I/P frames by shared frame sequence and recovers on the next keyframe. */
class FrameOrder {
    private var nextSequence = -1
    private val pending = ArrayList<VideoFrame>()

    fun reset() {
        nextSequence = -1
        pending.clear()
    }

    fun offer(frame: VideoFrame, maxBuffered: Int = 16): List<VideoFrame> {
        val out = ArrayList<VideoFrame>()
        if (frame.keyframe) {
            out.add(frame)
            nextSequence = (frame.sequence + 1) and 0xFFFF
            // Keep only buffered P frames that directly follow this keyframe; drop older generations.
            pending.removeAll {
                val d = (it.sequence - frame.sequence) and 0xFFFF
                d !in 1..maxBuffered
            }
            drain(out)
            return out
        }
        if (nextSequence < 0) {
            pending.removeAll { it.sequence == frame.sequence }
            pending.add(frame)
            if (pending.size > maxBuffered) pending.removeAt(0)
            return out
        }
        val distance = (frame.sequence - nextSequence) and 0xFFFF
        if (distance == 0) {
            out.add(frame)
            nextSequence = (nextSequence + 1) and 0xFFFF
            drain(out)
        } else if (distance in 1..maxBuffered) {
            pending.removeAll { it.sequence == frame.sequence }
            pending.add(frame)
            if (pending.size > maxBuffered) pending.removeAt(0)
        }
        return out
    }

    private fun drain(out: MutableList<VideoFrame>) {
        while (true) {
            val idx = pending.indexOfFirst { it.sequence == nextSequence }
            if (idx < 0) break
            val f = pending.removeAt(idx)
            out.add(f)
            nextSequence = (nextSequence + 1) and 0xFFFF
        }
    }
}
