package it.tabletmonitor

import android.os.SystemClock
import android.util.Log
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.Executors
import java.util.concurrent.Semaphore
import java.util.concurrent.TimeUnit

/**
 * Connect -> Hello -> read the stream; until closed it retries every second for the first 15
 * (cable/Wi-Fi switch), then every 15 seconds.
 */
class Connection(
    private val hello: ByteArray,
    private val port: Int = 29500,
    private val newDecoder: (width: Int, height: Int, csd: ByteArray) -> Decoder,
    private val onSize: (width: Int, height: Int) -> Unit,
    private val onLive: () -> Unit,
    /** Called at every failed attempt, with one of [ByeReason]. */
    private val onWaiting: (reason: Int) -> Unit,
) {
    @Volatile private var closed = false
    @Volatile private var socket: Socket? = null
    @Volatile private var lastAlive = SystemClock.elapsedRealtime()
    private val wake = Semaphore(0)
    // network writes are forbidden on the UI thread: touches go through here
    private val sender = Executors.newSingleThreadExecutor()
    @Volatile private var live: DataOutputStream? = null
    private val thread = Thread(::run, "connection").apply { start() }

    fun close() {
        closed = true
        sender.shutdown()
        runCatching { socket?.close() }
        thread.interrupt()
        thread.join(2000) // the surface must not be destroyed while the decoder is using it
    }

    /** The PC has just shown up: do not wait for the next attempt. */
    fun retryNow() {
        lastAlive = SystemClock.elapsedRealtime()
        wake.release()
    }

    fun sendTouch(payload: ByteArray) {
        if (closed) return
        sender.execute { live?.let { runCatching { it.send(MsgType.TOUCH, payload) } } }
    }

    /** Two threads write to the same stream: one message at a time. */
    private fun DataOutputStream.send(type: Int, payload: ByteArray = ByteArray(0)) =
        synchronized(this) { writeMessage(type, payload) }

    private fun run() {
        while (!closed) {
            var decoder: Decoder? = null
            var bye = ByeReason.NONE
            try {
                Socket().use { s ->
                    socket = s
                    if (closed) return
                    s.tcpNoDelay = true
                    s.connect(InetSocketAddress("127.0.0.1", port), 2000)
                    val input = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 16))
                    val output = DataOutputStream(BufferedOutputStream(s.getOutputStream()))
                    output.send(MsgType.HELLO, hello)
                    s.soTimeout = 5000 // the PC sends a ping every second
                    while (!closed) {
                        val m = input.readMessage() ?: break
                        // not before the video: a PC that refuses would be called every second for ever
                        if (live != null) lastAlive = SystemClock.elapsedRealtime()
                        when (m.type) {
                            MsgType.CONFIG -> {
                                val b = ByteBuffer.wrap(m.payload)
                                val width = b.getInt()
                                val height = b.getInt()
                                decoder?.close()
                                decoder = newDecoder(width, height, m.payload.copyOfRange(10, m.payload.size))
                                onSize(width, height)
                                live = output
                                onLive()
                            }
                            MsgType.FRAME -> {
                                val keyframe = m.payload[8].toInt() and 1 == 1
                                if (decoder?.submit(m.payload, 9, keyframe) == false) {
                                    output.send(MsgType.KEYFRAME_REQUEST)
                                }
                            }
                            MsgType.PING -> output.send(MsgType.PONG, m.payload)
                            MsgType.BYE -> {
                                bye = m.payload.firstOrNull()?.toInt() ?: ByeReason.NONE
                                break
                            }
                        }
                    }
                }
            } catch (e: IOException) {
                Log.d("TabletMonitor", "Not connected: ${e.message}")
            } catch (e: Exception) {
                Log.w("TabletMonitor", "Stream error", e)
            } finally {
                live = null
                decoder?.close()
                onWaiting(bye)
            }
            try {
                val delay = if (SystemClock.elapsedRealtime() - lastAlive < 15_000) 1000L else 15_000L
                wake.tryAcquire(delay, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                return
            }
        }
    }
}
