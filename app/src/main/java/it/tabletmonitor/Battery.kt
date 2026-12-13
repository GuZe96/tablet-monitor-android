package it.tabletmonitor

/** The indicator text; empty if the system does not report the charge. */
fun batteryText(level: Int, scale: Int, charging: Boolean): String = when {
    level < 0 || scale <= 0 -> ""
    else -> (if (charging) "⚡ " else "") + "${level * 100 / scale}%"
}
