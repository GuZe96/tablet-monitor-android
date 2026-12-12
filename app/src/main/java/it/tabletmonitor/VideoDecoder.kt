package it.tabletmonitor

import android.media.MediaCodec
import android.media.MediaFormat
import android.os.SystemClock
import android.util.Log
import android.view.Surface

/** H.264 Annex B -> Surface. submit() va chiamato sempre dallo stesso thread. */
class VideoDecoder(width: Int, height: Int, csd: ByteArray, surface: Surface) {
    private val codec = MediaCodec.createDecoderByType(MediaFormat.MIMETYPE_VIDEO_AVC)

    @Volatile private var closed = false
    private var waitingKeyframe = false
    private val output: Thread

    init {
        val format = MediaFormat.createVideoFormat(MediaFormat.MIMETYPE_VIDEO_AVC, width, height)
        format.setByteBuffer("csd-0", java.nio.ByteBuffer.wrap(csd))
        format.setInteger(MediaFormat.KEY_LOW_LATENCY, 1)
        format.setInteger(MediaFormat.KEY_PRIORITY, 0) // tempo reale
        codec.configure(format, surface, null, 0)
        codec.start()
        Log.i(TAG, "Decoder ${codec.name} ${width}x$height")
        output = Thread(::render, "render").apply { start() }
    }

    /**
     * false se il frame è stato scartato perché il decoder è indietro: serve un keyframe.
     * Il tempo di ingresso fa da timestamp, così render() misura quanto impiega il decoder.
     */
    fun submit(data: ByteArray, offset: Int, keyframe: Boolean): Boolean {
        if (waitingKeyframe && !keyframe) return true // già richiesto
        val index = codec.dequeueInputBuffer(if (keyframe) 500_000 else 50_000)
        if (index < 0) {
            waitingKeyframe = true
            return false
        }
        waitingKeyframe = false
        val buffer = codec.getInputBuffer(index)!!
        buffer.clear()
        buffer.put(data, offset, data.size - offset)
        codec.queueInputBuffer(index, 0, data.size - offset, SystemClock.elapsedRealtimeNanos() / 1000, 0)
        return true
    }

    private fun render() {
        val info = MediaCodec.BufferInfo()
        var frames = 0
        var totalUs = 0L
        var since = SystemClock.elapsedRealtime()
        try {
            while (!closed) {
                val index = codec.dequeueOutputBuffer(info, 10_000)
                if (index >= 0) {
                    codec.releaseOutputBuffer(index, true) // subito sullo schermo
                    frames++
                    totalUs += SystemClock.elapsedRealtimeNanos() / 1000 - info.presentationTimeUs
                }
                val now = SystemClock.elapsedRealtime()
                if (now - since >= 5000 && frames > 0) {
                    Log.i(TAG, "${frames * 1000 / (now - since)} fps, decodifica ${"%.1f".format(totalUs / 1000.0 / frames)} ms")
                    frames = 0
                    totalUs = 0
                    since = now
                }
            }
        } catch (e: IllegalStateException) {
            if (!closed) Log.w(TAG, "Decoder fermo", e)
        }
    }

    fun close() {
        closed = true
        output.join(500)
        runCatching { codec.stop() }
        codec.release()
    }

    private companion object {
        const val TAG = "TabletMonitor"
    }
}
