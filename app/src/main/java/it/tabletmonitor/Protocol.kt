package it.tabletmonitor

import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.EOFException
import java.io.IOException
import java.nio.ByteBuffer

object MsgType {
    const val HELLO = 1
    const val CONFIG = 2
    const val FRAME = 3
    const val KEYFRAME_REQUEST = 4
    const val PING = 5
    const val PONG = 6
    const val BYE = 7
    const val TOUCH = 8
}

/** Why the PC said BYE: the first byte of the message. NONE also for a PC that only closed. */
object ByeReason {
    const val NONE = 0
    const val WRONG_KEY = 1
    const val WRONG_VERSION = 2
    const val START_FAILED = 3
}

class Message(val type: Int, val payload: ByteArray)

const val MAX_PAYLOAD = 8 * 1024 * 1024

/** null if the stream ends, even in the middle of a message. */
fun DataInputStream.readMessage(): Message? = try {
    val length = readInt()
    val type = readUnsignedByte()
    if (length !in 0..MAX_PAYLOAD) throw IOException("Message of $length bytes")
    Message(type, ByteArray(length).also { readFully(it) })
} catch (e: EOFException) {
    null
}

fun DataOutputStream.writeMessage(type: Int, payload: ByteArray = ByteArray(0)) = synchronized(this) {
    writeInt(payload.size)
    writeByte(type)
    write(payload)
    flush()
}

fun helloPayload(width: Int, height: Int, dpi: Int, fps: Int, token: ByteArray): ByteArray =
    ByteBuffer.allocate(17 + token.size)
        .putShort(1).putInt(width).putInt(height).putInt(dpi).putShort(fps.toShort()).put(1.toByte()).put(token)
        .array()
