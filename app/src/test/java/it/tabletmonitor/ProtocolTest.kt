package it.tabletmonitor

import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Test

// Stessi vettori di pc/TabletMonitor.Tests/ProtocolTests.cs (docs/vettori-protocollo.md).
class ProtocolTest {
    private val ping1 = "00000008050000000000000001"
    private val helloHex = "000100000a000000064000000140003c01000102030405060708090a0b0c0d0e0f"

    private fun bytes(hex: String) = hex.chunked(2).map { it.toInt(16).toByte() }.toByteArray()
    private fun ByteArray.hex() = joinToString("") { "%02x".format(it) }
    private fun read(hex: String) = DataInputStream(bytes(hex).inputStream()).readMessage()

    @Test fun scriveUnPing() {
        val out = ByteArrayOutputStream()
        DataOutputStream(out).writeMessage(MsgType.PING, bytes("0000000000000001"))
        assertEquals(ping1, out.toByteArray().hex())
    }

    @Test fun leggeUnPing() {
        val m = read(ping1)!!
        assertEquals(MsgType.PING, m.type)
        assertEquals("0000000000000001", m.payload.hex())
    }

    @Test fun codificaHello() =
        assertEquals(helloHex, helloPayload(2560, 1600, 320, 60, bytes("000102030405060708090a0b0c0d0e0f")).hex())

    @Test fun lunghezzaOltre8MiBRifiutata() {
        assertThrows(IOException::class.java) { read("0080000105") }
        assertThrows(IOException::class.java) { read("ffffffff05") }
    }

    @Test fun flussoTroncatoDaNull() {
        for (hex in listOf("", "000000", "00000008050000")) assertNull(read(hex))
    }
}
