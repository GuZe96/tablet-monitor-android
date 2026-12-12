package it.tabletmonitor

/** Il testo dell'indicatore; vuoto se il sistema non dà la carica. */
fun batteryText(level: Int, scale: Int, charging: Boolean): String = when {
    level < 0 || scale <= 0 -> ""
    else -> (if (charging) "⚡ " else "") + "${level * 100 / scale}%"
}
