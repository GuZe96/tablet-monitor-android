package it.tabletmonitor

import org.junit.Assert.assertEquals
import org.junit.Test

class BatteryTest {
    @Test
    fun percentage_and_charging_symbol() {
        assertEquals("87%", batteryText(87, 100, charging = false))
        assertEquals("⚡ 50%", batteryText(100, 200, charging = true))
        assertEquals("", batteryText(-1, -1, charging = false)) // the system does not know
    }
}
