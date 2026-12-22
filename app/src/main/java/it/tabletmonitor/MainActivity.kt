package it.tabletmonitor

import android.app.Activity
import android.content.ActivityNotFoundException
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.graphics.Color
import android.net.ConnectivityManager
import android.net.Network
import android.net.wifi.WifiManager
import android.os.BatteryManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Size
import android.view.Gravity
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowInsets
import android.view.WindowInsetsController
import android.widget.Button
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView

class MainActivity : Activity(), SurfaceHolder.Callback {
    private lateinit var video: SurfaceView
    private lateinit var status: View
    private lateinit var refused: TextView
    private lateinit var battery: TextView
    private var connection: Connection? = null
    private var videoSize: Size? = null

    private val batteryReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            battery.text = batteryText(
                intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1),
                intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1),
                intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
            )
        }
    }

    private var wifiLock: WifiManager.WifiLock? = null

    /** Android turns Wireless debugging off when Wi-Fi drops; turn it back on (needs WRITE_SECURE_SETTINGS). */
    private fun keepAdbWifiOn() {
        try {
            if (Settings.Global.getInt(contentResolver, "adb_wifi_enabled", 1) == 0) {
                Settings.Global.putInt(contentResolver, "adb_wifi_enabled", 1)
            }
        } catch (e: SecurityException) {
            // permission not granted: nothing to do
        }
    }

    private val adbWifiObserver = object : ContentObserver(Handler(Looper.getMainLooper())) {
        private var last = -60_000L

        // without Wi-Fi the system turns it off again at once: insisting would go on for ever
        override fun onChange(selfChange: Boolean) {
            val now = SystemClock.elapsedRealtime()
            if (now - last < 60_000) return
            last = now
            keepAdbWifiOn()
        }
    }

    private val networkCallback = object : ConnectivityManager.NetworkCallback() {
        override fun onAvailable(network: Network) = keepAdbWifiOn()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // recreated by the system, the intent is an old one: another PC may have given its key since
        if (savedInstanceState == null) saveToken(intent)
        // keeps Wi-Fi out of power saving while the app is open
        wifiLock = (applicationContext.getSystemService(WIFI_SERVICE) as WifiManager)
            .createWifiLock(WifiManager.WIFI_MODE_FULL_LOW_LATENCY, "TabletMonitor").apply { acquire() }
        keepAdbWifiOn()
        contentResolver.registerContentObserver(Settings.Global.getUriFor("adb_wifi_enabled"), false, adbWifiObserver)
        (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).registerDefaultNetworkCallback(networkCallback)
        setShowWhenLocked(true) // the PC starts it even with the tablet locked
        setTurnScreenOn(true)
        video = SurfaceView(this)
        video.holder.addCallback(this)
        video.setOnTouchListener(TouchSender { connection?.sendTouch(it) })
        status = waitingScreen()
        // not clickable: touches go through to the video below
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
        // top centre: in the corners it would cover the window buttons or the Windows clock
        root.addView(battery, FrameLayout.LayoutParams(-2, -2, Gravity.TOP or Gravity.CENTER_HORIZONTAL))
        // on Android 16 and later the tablet can turn the app to portrait: the video must be fitted again
        root.addOnLayoutChangeListener { _, left, top, right, bottom, oldLeft, oldTop, oldRight, oldBottom ->
            if (right - left != oldRight - oldLeft || bottom - top != oldBottom - oldTop) root.post { fit() }
        }
        setContentView(root)
    }

    /** Shown until the PC streams: says what to do, and covers the last image received. */
    private fun waitingScreen() = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL
        gravity = Gravity.CENTER
        isClickable = true // touches must not reach the hidden video
        setBackgroundColor(Color.BLACK)
        setPadding(48, 48, 48, 48)
        fun line(content: Int, size: Float, color: Int) = TextView(context).apply {
            setText(content)
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, 32)
        }.also(::addView)
        line(R.string.waiting, 30f, Color.WHITE)
        refused = line(R.string.wrong_key, 18f, 0xFFFFB74D.toInt()).apply {
            visibility = View.GONE
            accessibilityLiveRegion = View.ACCESSIBILITY_LIVE_REGION_POLITE
        }
        line(R.string.steps, 18f, Color.LTGRAY)
        addView(Button(context).apply {
            setText(R.string.open_developer_options)
            setOnClickListener { openDeveloperOptions() }
        }, LinearLayout.LayoutParams(-2, -2))
        line(R.string.no_developer_options, 14f, Color.GRAY)
    }

    private fun showWaiting(reason: Int) {
        val text = when (reason) {
            ByeReason.WRONG_KEY -> R.string.wrong_key
            ByeReason.WRONG_VERSION -> R.string.wrong_version
            ByeReason.START_FAILED -> R.string.start_failed
            else -> null
        }
        refused.visibility = if (text == null) View.GONE else View.VISIBLE
        text?.let(refused::setText)
        status.visibility = View.VISIBLE
        video.keepScreenOn = false // while waiting the tablet may go to sleep
    }

    private fun openDeveloperOptions() {
        try {
            startActivity(Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS))
        } catch (e: ActivityNotFoundException) {
            startActivity(Intent(Settings.ACTION_SETTINGS))
        }
    }

    override fun onStart() {
        super.onStart()
        // the last battery state arrives at once, then at every change
        registerReceiver(batteryReceiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
    }

    override fun onDestroy() {
        contentResolver.unregisterContentObserver(adbWifiObserver)
        (getSystemService(CONNECTIVITY_SERVICE) as ConnectivityManager).unregisterNetworkCallback(networkCallback)
        wifiLock?.release()
        super.onDestroy()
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

    /** The PC passes the token with `am start --es token <hex>`. true if it changed. */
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
            hello,
            newDecoder = { w, h, csd -> VideoDecoder(w, h, csd, holder.surface) },
            onSize = { w, h -> runOnUiThread { videoSize = Size(w, h); fit() } },
            onLive = { runOnUiThread { status.visibility = View.GONE; video.keepScreenOn = true } },
            onWaiting = { reason -> runOnUiThread { showWaiting(reason) } },
        )
    }

    /** Video aspect ratio kept, with black bars. */
    private fun fit() {
        val size = videoSize ?: return
        val root = video.parent as View
        val scale = minOf(root.width.toFloat() / size.width, root.height.toFloat() / size.height)
        video.layoutParams = FrameLayout.LayoutParams(
            Math.round(size.width * scale), Math.round(size.height * scale), Gravity.CENTER,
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
