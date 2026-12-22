package it.tabletmonitor

import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.nio.ByteBuffer
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** The other side is a fake PC on a free port. */
class ConnectionTest {
    private val hello = byteArrayOf(1, 2, 3)
    private val pc = ServerSocket(0, 5, InetAddress.getByName("127.0.0.1")).apply { soTimeout = 10_000 }
    private val events = LinkedBlockingQueue<String>()
    @Volatile private var keepsUp = true
    private val connection = Connection(
        hello, pc.localPort,
        newDecoder = { width, height, csd ->
            events.add("decoder ${width}x$height ${csd.size}")
            object : Decoder {
                override fun submit(data: ByteArray, offset: Int, keyframe: Boolean): Boolean {
                    events.add("frame ${data.size - offset} $keyframe")
                    return keepsUp
                }
                override fun close() { events.add("closed") }
            }
        },
        onSize = { width, height -> events.add("size ${width}x$height") },
        onLive = { events.add("live") },
        onWaiting = { events.add("waiting $it") },
    )

    @After fun end() {
        connection.close()
        pc.close()
    }

    private inner class Tablet(private val socket: Socket = pc.accept()) {
        private val input = DataInputStream(socket.getInputStream())
        private val output = DataOutputStream(socket.getOutputStream())

        init {
            socket.soTimeout = 10_000
            val first = read()!!
            assertEquals(MsgType.HELLO, first.type)
            assertArrayEquals(hello, first.payload)
        }

        fun read() = input.readMessage()
        fun send(type: Int, vararg payload: Byte) = output.writeMessage(type, payload)
        fun close() = socket.close()

        fun startVideo() {
            send(MsgType.CONFIG, *ByteBuffer.allocate(12).putInt(1280).putInt(720).putShort(60).put(7).put(8).array())
            expect("decoder 1280x720 2", "size 1280x720", "live")
        }
    }

    private fun expect(vararg wanted: String) {
        for (event in wanted) assertEquals(event, events.poll(10, TimeUnit.SECONDS))
    }

    @Test fun shows_the_video_and_answers_the_pings() {
        val tablet = Tablet()
        tablet.send(MsgType.PING, 9)
        assertArrayEquals(byteArrayOf(9), tablet.read()!!.payload)
        tablet.startVideo()
        tablet.send(MsgType.FRAME, 0, 0, 0, 0, 0, 0, 0, 0, 1, 5, 5, 5)
        expect("frame 3 true")
    }

    @Test fun a_decoder_that_is_behind_asks_for_a_keyframe() {
        val tablet = Tablet()
        tablet.startVideo()
        keepsUp = false
        tablet.send(MsgType.FRAME, 0, 0, 0, 0, 0, 0, 0, 0, 0, 5)
        assertEquals(MsgType.KEYFRAME_REQUEST, tablet.read()!!.type)
    }

    @Test fun touches_leave_only_while_the_video_is_on() {
        val tablet = Tablet()
        connection.sendTouch(byteArrayOf(1))
        tablet.startVideo()
        connection.sendTouch(byteArrayOf(2))
        val touch = tablet.read()!!
        assertEquals(MsgType.TOUCH, touch.type)
        assertArrayEquals(byteArrayOf(2), touch.payload)
    }

    @Test fun says_why_the_pc_refused_then_tries_again() {
        val tablet = Tablet()
        tablet.send(MsgType.BYE, ByeReason.WRONG_KEY.toByte())
        expect("waiting ${ByeReason.WRONG_KEY}")
        assertNull(tablet.read())
        val again = Tablet()
        again.send(MsgType.BYE) // an unexplained goodbye
        expect("waiting ${ByeReason.NONE}")
    }

    @Test fun comes_back_when_the_pc_disappears_or_goes_silent() {
        val tablet = Tablet()
        tablet.startVideo()
        tablet.close()
        expect("closed", "waiting ${ByeReason.NONE}")
        val silent = Tablet()
        silent.startVideo()
        expect("closed", "waiting ${ByeReason.NONE}") // after 5 seconds without a message
        Tablet().startVideo()
    }
}
