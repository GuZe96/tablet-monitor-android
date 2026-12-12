package it.tabletmonitor

import android.os.SystemClock
import android.util.Log
import android.view.Surface
import java.io.BufferedInputStream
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
 * Collega -> Hello -> legge il flusso; finché non viene chiusa ritenta ogni secondo nei primi 15
 * (cambio cavo/Wi-Fi), poi ogni 15 secondi.
 */
class Connection(
    private val surface: Surface,
    private val hello: ByteArray,
    private val onSize: (width: Int, height: Int) -> Unit,
    private val onConnected: (Boolean) -> Unit,
) {
    @Volatile private var closed = false
    @Volatile private var socket: Socket? = null
    @Volatile private var lastAlive = SystemClock.elapsedRealtime()
    private val wake = Semaphore(0)
    // scrivere in rete è vietato sul thread dell'interfaccia: i tocchi passano da qui
    private val sender = Executors.newSingleThreadExecutor()
    @Volatile private var live: DataOutputStream? = null
    private val thread = Thread(::run, "connessione").apply { start() }

    fun close() {
        closed = true
        sender.shutdown()
        runCatching { socket?.close() }
        thread.interrupt()
        thread.join(2000) // la surface non deve essere distrutta mentre il decoder la usa
    }

    /** Il PC si è appena fatto vivo: non aspettare il prossimo tentativo. */
    fun retryNow() {
        lastAlive = SystemClock.elapsedRealtime()
        wake.release()
    }

    fun sendTouch(payload: ByteArray) {
        if (closed) return
        sender.execute { live?.let { runCatching { it.send(MsgType.TOUCH, payload) } } }
    }

    /** Due thread scrivono sullo stesso flusso: un messaggio alla volta. */
    private fun DataOutputStream.send(type: Int, payload: ByteArray = ByteArray(0)) =
        synchronized(this) { writeMessage(type, payload) }

    private fun run() {
        while (!closed) {
            var decoder: VideoDecoder? = null
            try {
                Socket().use { s ->
                    socket = s
                    if (closed) return
                    s.tcpNoDelay = true
                    s.connect(InetSocketAddress("127.0.0.1", PORT), 2000)
                    val input = DataInputStream(BufferedInputStream(s.getInputStream(), 1 shl 16))
                    val output = DataOutputStream(s.getOutputStream())
                    output.send(MsgType.HELLO, hello)
                    s.soTimeout = 5000 // il PC manda un ping ogni secondo
                    while (!closed) {
                        val m = input.readMessage() ?: break
                        lastAlive = SystemClock.elapsedRealtime()
                        when (m.type) {
                            MsgType.CONFIG -> {
                                val b = ByteBuffer.wrap(m.payload)
                                val width = b.getInt()
                                val height = b.getInt()
                                decoder?.close()
                                decoder = VideoDecoder(width, height, m.payload.copyOfRange(10, m.payload.size), surface)
                                onSize(width, height)
                                live = output
                                onConnected(true)
                            }
                            MsgType.FRAME -> {
                                val keyframe = m.payload[8].toInt() and 1 == 1
                                if (decoder?.submit(m.payload, 9, keyframe) == false) {
                                    output.send(MsgType.KEYFRAME_REQUEST)
                                }
                            }
                            MsgType.PING -> output.send(MsgType.PONG, m.payload)
                            MsgType.BYE -> break
                        }
                    }
                }
            } catch (e: IOException) {
                Log.d("TabletMonitor", "Non collegato: ${e.message}")
            } catch (e: Exception) {
                Log.w("TabletMonitor", "Errore nel flusso", e)
            } finally {
                live = null
                decoder?.close()
                onConnected(false)
            }
            try {
                val delay = if (SystemClock.elapsedRealtime() - lastAlive < 15_000) 1000L else 15_000L
                wake.tryAcquire(delay, TimeUnit.MILLISECONDS)
            } catch (e: InterruptedException) {
                return
            }
        }
    }

    private companion object {
        const val PORT = 29500
    }
}
