package it.tabletmonitor

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryTest {
    @Test
    fun percentuale_e_simbolo_di_ricarica() {
        assertEquals("87%", batteryText(87, 100, charging = false))
        assertEquals("⚡ 50%", batteryText(100, 200, charging = true))
        assertEquals("", batteryText(-1, -1, charging = false)) // il sistema non lo sa
    }
}
