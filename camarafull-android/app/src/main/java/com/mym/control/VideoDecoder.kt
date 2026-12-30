package com.mym.control

import android.graphics.ImageFormat
import android.graphics.Rect
import android.graphics.YuvImage
import android.media.Image
import android.media.ImageReader
import android.media.MediaCodec
import android.media.MediaFormat
import android.view.Surface
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

class VideoDecoder(private val log: (String) -> Unit) {
    private val queue = LinkedBlockingQueue<VideoFrame>(120)
    private val running = AtomicBoolean(false)
    private var worker: Thread? = null
    private var codec: MediaCodec? = null
    private var curWidth = 0
    private var curHeight = 0
    private var curMime = ""
    private var awaitingKey = true
    private var lastSubmittedPtsUs = 0L
    @Volatile
    private var surface: Surface? = null
    @Volatile
    private var configuredSurface: Surface? = null
    @Volatile
    var width: Int = 0
        private set
    @Volatile
    var height: Int = 0
        private set
    @Volatile
    var mime: String = ""
        private set
    @Volatile
    var framesDecoded: Long = 0
        private set
    @Volatile
    var lastDecodedAt: Long = 0
        private set

    fun start() {
        if (running.compareAndSet(false, true)) {
            worker = Thread({ decodeLoop() }, "YiVideoDecoder").also { it.isDaemon = true; it.start() }
        }
    }

    fun setSurface(newSurface: Surface?) {
        if (surface === newSurface) return
        surface = newSurface
        awaitingKey = true
        queue.clear()
    }

    fun resetStream() {
        queue.clear()
        awaitingKey = true
        lastSubmittedPtsUs = 0
    }

    fun enqueue(frame: VideoFrame) {
        if (!running.get() || frame.data.isEmpty()) return
        if (queue.remainingCapacity() == 0) {
            if (frame.keyframe) queue.clear() else queue.poll()
        }
        queue.offer(frame)
    }

    fun stop() {
        if (!running.getAndSet(false)) return
        queue.clear()
        worker?.interrupt()
        worker = null
    }

    private fun decodeLoop() {
        val info = MediaCodec.BufferInfo()
        while (running.get()) {
            val frame = try {
                queue.poll(120, TimeUnit.MILLISECONDS)
            } catch (_: InterruptedException) {
                break
            } ?: continue
            val surface = this.surface
            if (surface == null || !surface.isValid) {
                awaitedSurfaceLoss()
                continue
            }
            if (configuredSurface !== surface) {
                releaseCodec()
                configuredSurface = surface
                awaitingKey = true
                queue.clear()
                continue
            }
            if (awaitingKey) {
                if (!frame.keyframe) continue
                awaitingKey = false
            }
            val w = if (frame.width > 0) frame.width else 1280
            val h = if (frame.height > 0) frame.height else 720
            val codecMime = frame.mime
            if (codec == null || w != curWidth || h != curHeight || codecMime != curMime) {
                if (!configure(surface, frame, w, h)) {
                    awaitingKey = true
                    try {
                        Thread.sleep(400)
                    } catch (_: InterruptedException) {
                        break
                    }
                    continue
                }
            }
            val active = codec ?: continue
            try {
                var inIndex = active.dequeueInputBuffer(20_000)
                var tries = 0
                while (inIndex < 0 && tries < 5 && running.get()) {
                    var outIndex = active.dequeueOutputBuffer(info, 0)
                    while (outIndex >= 0) {
                        active.releaseOutputBuffer(outIndex, true)
                        framesDecoded++
                        lastDecodedAt = System.currentTimeMillis()
                        outIndex = active.dequeueOutputBuffer(info, 0)
                    }
                    inIndex = active.dequeueInputBuffer(10_000)
                    tries++
                }
                if (inIndex >= 0) {
                    val buf = active.getInputBuffer(inIndex)
                    if (buf != null) {
                        buf.clear()
                        val size = minOf(frame.data.size, buf.capacity())
                        buf.put(frame.data, 0, size)
                        var pts = ptsFor(frame)
                        if (pts <= lastSubmittedPtsUs) pts = lastSubmittedPtsUs + 33_333L
                        lastSubmittedPtsUs = pts
                        active.queueInputBuffer(inIndex, 0, size, pts, if (frame.keyframe) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    } else {
                        active.queueInputBuffer(inIndex, 0, 0, 0, 0)
                    }
                }
                var outIndex = active.dequeueOutputBuffer(info, 5_000)
                var guard = 0
                while (outIndex >= 0 || outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                        val fmt = active.outputFormat
                        if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                        if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    } else {
                        active.releaseOutputBuffer(outIndex, true)
                        framesDecoded++
                        lastDecodedAt = System.currentTimeMillis()
                    }
                    outIndex = active.dequeueOutputBuffer(info, 0)
                    if (++guard > 64) break
                }
            } catch (e: Throwable) {
                log("Error de decodificación: ${e.message}")
                releaseCodec()
                awaitingKey = true
                try {
                    Thread.sleep(300)
                } catch (_: InterruptedException) {
                    break
                }
            }
        }
        releaseCodec()
    }

    private fun ptsFor(frame: VideoFrame): Long {
        if (frame.timestampSec > 1_400_000_000) {
            return frame.timestampSec.toLong() * 1_000_000L + (frame.timestampMs % 1000) * 1000L
        }
        return if (frame.timestampSec > 0) frame.timestampSec.toLong() * 1_000_000L
        else System.nanoTime() / 1000L
    }

    private fun configure(surface: Surface, frame: VideoFrame, w: Int, h: Int): Boolean {
        releaseCodec()
        return try {
            val format = MediaFormat.createVideoFormat(frame.mime, w, h)
            format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * 1024 * 1024)
            format.setInteger(MediaFormat.KEY_FRAME_RATE, 15)
            MediaCodecUtil.addCsd(format, frame)
            val created = MediaCodec.createDecoderByType(frame.mime)
            created.configure(format, surface, null, 0)
            created.start()
            codec = created
            curWidth = w
            curHeight = h
            curMime = frame.mime
            width = w
            height = h
            mime = frame.mime
            log("Decodificador listo: ${frame.mime} ${w}x${h}")
            true
        } catch (e: Throwable) {
            log("No se pudo crear el decodificador ${frame.mime} ${w}x${h}: ${e.message}")
            releaseCodec()
            false
        }
    }

    private fun awaitedSurfaceLoss() {
        if (configuredSurface != null) {
            releaseCodec()
            configuredSurface = null
        }
        awaitingKey = true
    }

    private fun releaseCodec() {
        val c = codec ?: return
        codec = null
        try {
            c.stop()
        } catch (_: Throwable) {
        }
        try {
            c.release()
        } catch (_: Throwable) {
        }
    }
}

object MediaCodecUtil {
    private data class Nal(val startCode: ByteArray, val bytes: ByteArray)

    private fun findNals(data: ByteArray): List<Nal> {
        val out = ArrayList<Nal>()
        var i = 0
        var nalStart = -1
        var scLen = 0
        while (i + 3 < data.size) {
            val is4 = data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 0 && data[i + 3].toInt() == 1
            val is3 = !is4 && data[i].toInt() == 0 && data[i + 1].toInt() == 0 && data[i + 2].toInt() == 1
            if (is4 || is3) {
                val len = if (is4) 4 else 3
                if (nalStart >= 0) {
                    val end = i
                    if (end > nalStart + scLen) {
                        out.add(Nal(data.copyOfRange(nalStart, nalStart + scLen), data.copyOfRange(nalStart + scLen, end)))
                    }
                }
                nalStart = i
                scLen = len
                i += len
            } else {
                i++
            }
        }
        if (nalStart >= 0 && nalStart + scLen < data.size) {
            out.add(Nal(data.copyOfRange(nalStart, nalStart + scLen), data.copyOfRange(nalStart + scLen, data.size)))
        }
        return out
    }

    fun addCsd(format: MediaFormat, frame: VideoFrame) {
        try {
            val nals = findNals(frame.data)
            if (nals.isEmpty()) return
            if (frame.isH265) {
                val wanted = listOf(32, 33, 34)
                val found = HashMap<Int, ByteArray>()
                for (n in nals) {
                    if (n.bytes.isEmpty()) continue
                    val type = (n.bytes[0].toInt() ushr 1) and 0x3F
                    if (type in wanted && !found.containsKey(type)) {
                        found[type] = n.startCode + n.bytes
                    }
                }
                if (found.containsKey(32) || found.containsKey(33) || found.containsKey(34)) {
                    val baos = ByteArrayOutputStream()
                    for (t in wanted) found[t]?.let { baos.write(it) }
                    format.setByteBuffer("csd-0", ByteBuffer.wrap(baos.toByteArray()))
                }
            } else {
                var sps: ByteArray? = null
                var pps: ByteArray? = null
                for (n in nals) {
                    if (n.bytes.isEmpty()) continue
                    val type = n.bytes[0].toInt() and 0x1F
                    if (type == 7 && sps == null) sps = n.startCode + n.bytes
                    if (type == 8 && pps == null) pps = n.startCode + n.bytes
                }
                if (sps != null) format.setByteBuffer("csd-0", ByteBuffer.wrap(sps))
                if (pps != null) format.setByteBuffer("csd-1", ByteBuffer.wrap(pps))
            }
        } catch (_: Throwable) {
        }
    }
}

/** Decodes a buffered keyframe + following P frames to a JPEG entirely in software-visible YUV. */
object SnapshotDecoder {
    private val lock = Any()

    fun capture(frames: List<VideoFrame>, log: (String) -> Unit): ByteArray? {
        synchronized(lock) {
            if (frames.isEmpty()) return null
            val keyIndex = frames.indexOfLast { it.keyframe }
            if (keyIndex < 0) return null
            val key = frames[keyIndex]
            val chain = frames.subList(keyIndex, minOf(frames.size, keyIndex + 90))
            if (chain.isEmpty()) return null
            val w = if (key.width > 0) key.width else 1280
            val h = if (key.height > 0) key.height else 720
            var reader: ImageReader? = null
            var codec: MediaCodec? = null
            try {
                reader = ImageReader.newInstance(w, h, ImageFormat.YUV_420_888, 3)
                val format = MediaFormat.createVideoFormat(key.mime, w, h)
                format.setInteger(MediaFormat.KEY_MAX_INPUT_SIZE, 2 * 1024 * 1024)
                format.setInteger(MediaFormat.KEY_FRAME_RATE, 15)
                MediaCodecUtil.addCsd(format, key)
                codec = MediaCodec.createDecoderByType(key.mime)
                codec.configure(format, reader.surface, null, 0)
                codec.start()
                val info = MediaCodec.BufferInfo()
                var frameIdx = 0
                var lastPts = 0L
                val deadline = System.currentTimeMillis() + 4500
                var fed = 0
                while (System.currentTimeMillis() < deadline) {
                    if (frameIdx < chain.size) {
                        val inIdx = codec.dequeueInputBuffer(10_000)
                        if (inIdx >= 0) {
                            val buf = codec.getInputBuffer(inIdx)
                            if (buf != null) {
                                val f = chain[frameIdx]
                                buf.clear()
                                val size = minOf(f.data.size, buf.capacity())
                                buf.put(f.data, 0, size)
                                var pts = fed * 66_667L
                                if (pts <= lastPts) pts = lastPts + 33_333L
                                lastPts = pts
                                codec.queueInputBuffer(inIdx, 0, size, pts, if (f.keyframe) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                                fed++
                            }
                        }
                        frameIdx++
                    } else {
                        val inIdx = codec.dequeueInputBuffer(0)
                        if (inIdx >= 0) codec.queueInputBuffer(inIdx, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                    }
                    var outIdx = codec.dequeueOutputBuffer(info, 15_000)
                    var loops = 0
                    while (outIdx >= 0) {
                        codec.releaseOutputBuffer(outIdx, true)
                        outIdx = codec.dequeueOutputBuffer(info, 0)
                        if (++loops > 40) break
                    }
                    val image = reader.acquireLatestImage()
                    if (image != null) {
                        try {
                            val jpeg = yuvToJpeg(image, 86)
                            if (jpeg != null) return jpeg
                        } finally {
                            image.close()
                        }
                    }
                    if (frameIdx >= chain.size && (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM) != 0) break
                }
                return null
            } catch (e: Throwable) {
                log("No se pudo capturar la instantánea: ${e.message}")
                return null
            } finally {
                try {
                    codec?.stop()
                } catch (_: Throwable) {
                }
                try {
                    codec?.release()
                } catch (_: Throwable) {
                }
                try {
                    reader?.close()
                } catch (_: Throwable) {
                }
            }
        }
    }

    private fun yuvToJpeg(image: Image, quality: Int): ByteArray? {
        val w = image.width
        val h = image.height
        val yPlane = image.planes[0]
        val uPlane = image.planes[1]
        val vPlane = image.planes[2]
        val yBuf = yPlane.buffer
        val uBuf = uPlane.buffer
        val vBuf = vPlane.buffer
        val yRowStride = yPlane.rowStride
        val yPixelStride = yPlane.pixelStride
        val uRowStride = uPlane.rowStride
        val uPixelStride = uPlane.pixelStride
        val vRowStride = vPlane.rowStride
        val vPixelStride = vPlane.pixelStride
        val nv21 = ByteArray(w * h * 3 / 2)
        var yIndex = 0
        for (row in 0 until h) {
            var col = 0
            val base = row * yRowStride
            while (col < w) {
                nv21[yIndex++] = yBuf.get(base + col * yPixelStride)
                col++
            }
        }
        var uvIndex = w * h
        val halfH = h / 2
        val halfW = w / 2
        for (row in 0 until halfH) {
            val uBase = row * uRowStride
            val vBase = row * vRowStride
            var col = 0
            while (col < halfW) {
                val u = uBuf.get(uBase + col * uPixelStride)
                val v = vBuf.get(vBase + col * vPixelStride)
                nv21[uvIndex++] = v
                if (uvIndex < nv21.size) nv21[uvIndex++] = u
                col++
            }
        }
        val yuv = YuvImage(nv21, ImageFormat.NV21, w, h, null)
        val out = ByteArrayOutputStream()
        val ok = yuv.compressToJpeg(Rect(0, 0, w, h), quality, out)
        return if (ok) out.toByteArray() else null
    }
}
