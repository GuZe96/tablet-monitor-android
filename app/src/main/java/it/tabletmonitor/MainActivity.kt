package it.tabletmonitor

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.BatteryManager
import android.os.Bundle
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView

class MainActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var video: SurfaceView
    private lateinit var status: TextView
    private lateinit var battery: TextView
    private var connection: Connection? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            battery.text = batteryText(
                intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
                intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
            )
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        saveToken(intent)
        setShowWhenLocked(true) // il PC lo avvia anche con il tablet bloccato
        setTurnScreenOn(true)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        video = SurfaceView(this)
        video.holder.addCallback(this)
        video.setOnTouchListener(TouchSender { connection?.sendTouch(it) })
        status = TextView(this).apply {
            text = "Waiting for the PC…"
            setTextColor(Color.GRAY)
            textSize = 20f
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK) // copre l'ultima immagine ricevuta
        }
        // non è cliccabile: i tocchi passano al video sotto
        battery = TextView(this).apply {
            setTextColor(Color.WHITE)
            textSize = 12f
            setBackgroundColor(0x80000000.toInt())
            setPadding(12, 2, 12, 2)
        }
        val root = FrameLayout(this)
        root.setBackgroundColor(Color.BLACK)
        root.addView(video, FrameLayout.LayoutParams(-1, -1, Gravity.CENTER))
        root.addView(status, FrameLayout.LayoutParams(-1, -1))
        // in alto al centro: negli angoli coprirebbe i pulsanti delle finestre o l'orologio di Windows
        root.addView(battery, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        setContentView(root)
    }

    override fun onStart() {
        super.onStart()
        // l'ultimo stato della batteria arriva subito, poi a ogni variazione
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onStop() {
        unregisterReceiver(batteryReceiver)
        super.onStop()
    }

    override fun onWindowFocusChanged(hasFocus: Boolean) {
        super.onWindowFocusChanged(hasFocus)
        window.insetsController?.let {
            it.systemBarsBehavior = WindowInsetsController.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            it.hide(WindowInsets.Type.systemBars())
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        if (saveToken(intent) && connection != null) {
            disconnect()
            connect(video.holder)
        } else {
            connection?.retryNow()
        }
    }

    /** Il PC passa il token con `am start --es token <hex>`. true se è cambiato. */
    private fun saveToken(intent: Intent): Boolean {
        val token = intent.getStringExtra("token") ?: return false
        if (!token.matches(Regex("[0-9A-Fa-f]{32}"))) return false
        val prefs = getPreferences(MODE_PRIVATE)
        if (prefs.getString("token", null) == token) return false
        prefs.edit().putString("token", token).apply()
        return true
    }

    private fun connect(holder: SurfaceHolder) {
        val token = (getPreferences(MODE_PRIVATE).getString("token", null) ?: "0".repeat(32))
            .chunked(2).map { it.toInt(16).toByte() }.toByteArray()
        val display = display!!
        val mode = display.mode
        val hello = helloPayload(
            maxOf(mode.physicalWidth, mode.physicalHeight),
            minOf(mode.physicalWidth, mode.physicalHeight),
            resources.displayMetrics.densityDpi,
            Math.round(mode.refreshRate),
            token,
        )
        connection = Connection(
            holder.surface, hello,
            onSize = { w, h -> runOnUiThread { fit(w, h) } },
            onConnected = { on -> runOnUiThread { status.visibility = if (on) View.GONE else View.VISIBLE } },
        )
    }

    /** Proporzioni del video rispettate, con bande nere. */
    private fun fit(width: Int, height: Int) {
        val root = video.parent as View
        val scale = minOf(root.width.toFloat() / width, root.height.toFloat() / height)
        video.layoutParams = FrameLayout.LayoutParams(
            Math.round(width * scale), Math.round(height * scale), Gravity.CENTER,
        )
    }

    private fun disconnect() {
        connection?.close()
        connection = null
    }

    override fun surfaceCreated(holder: SurfaceHolder) = connect(holder)
    override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {}
    override fun surfaceDestroyed(holder: SurfaceHolder) = disconnect()
}
