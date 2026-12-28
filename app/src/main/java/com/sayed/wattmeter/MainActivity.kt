package com.sayed.wattmeter

import android.Manifest
import android.app.Activity
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.BatteryManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.app.Notification
import android.app.PendingIntent
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : Activity() {
    private var bg = Color.rgb(8, 12, 20)
    private var panel = Color.rgb(18, 25, 38)
    private var neon = Color.rgb(0, 235, 190)
    private var muted = Color.rgb(145, 160, 178)
    private lateinit var power: TextView
    private lateinit var battery: TextView
    private lateinit var voltage: TextView
    private lateinit var current: TextView
    private lateinit var temp: TextView
    private lateinit var status: TextView
    private lateinit var estimate: TextView
    private lateinit var history: TextView
    private lateinit var health: TextView
    private lateinit var capacity: TextView
    private lateinit var graph: TextView
    private lateinit var daily: TextView
    private var lightMode = false
    private val powerSamples = mutableListOf<Int>()
    private val handler = Handler(Looper.getMainLooper())
    private var lastFullNotified = false
    private var lastLogMinute = -1
    private var estimateStartPct = -1
    private var estimateStartTime = 0L
    private val logs = mutableListOf<String>()
    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent == null) return
            val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
            val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1)
            val pct = (level * 100 / scale).coerceIn(0, 100)
            val mv = intent.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0)
            val c10 = intent.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0)
            val plugged = intent.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0
            val batteryStatus = intent.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
            val isCharging = plugged && (batteryStatus == BatteryManager.BATTERY_STATUS_CHARGING || batteryStatus == BatteryManager.BATTERY_STATUS_FULL)
            val bm = getSystemService(BATTERY_SERVICE) as BatteryManager
            val healthCode = intent.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
            val healthText = when (healthCode) { BatteryManager.BATTERY_HEALTH_GOOD -> "Good"; BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"; BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"; BatteryManager.BATTERY_HEALTH_COLD -> "Cold"; BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"; else -> "Unknown" }
            health.text = healthText
            val chargeUah = if (Build.VERSION.SDK_INT >= 21) bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER) else Int.MIN_VALUE
            val capacityMah = if (chargeUah > 0 && pct > 0) (chargeUah / 1000.0) * 100.0 / pct else 0.0
            capacity.text = if (capacityMah > 0) String.format(Locale.US, "~%.0f mAh", capacityMah) else "Unavailable"
            val ua = if (Build.VERSION.SDK_INT >= 21) bm.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) else 0
            val ma = kotlin.math.abs(ua) / 1000.0
            val watts = mv * ma / 1_000_000.0
            battery.text = "$pct%"
            voltage.text = if (mv > 0) String.format(Locale.US, "%.2f V", mv / 1000.0) else "Unavailable"
            current.text = if (isCharging && ua != Int.MIN_VALUE && ua != 0) String.format(Locale.US, "%.0f mA", ma) else if (plugged) "0 mA" else "--"
            power.text = if (isCharging && ua != Int.MIN_VALUE && ua != 0 && mv > 0) String.format(Locale.US, "%.2f W", watts) else "-- W"
            temp.text = if (c10 > 0) String.format(Locale.US, "%.1f °C", c10 / 10.0) else "Unavailable"
            status.text = when {
                batteryStatus == BatteryManager.BATTERY_STATUS_FULL -> "FULLY CHARGED"
                isCharging -> "CHARGING"
                plugged -> "CONNECTED • NOT CHARGING"
                else -> "NOT CHARGING"
            }
            if (!isCharging || pct >= 100) {
                estimateStartPct = -1
                estimateStartTime = 0L
                estimate.text = if (pct >= 100) "Fully charged" else "Connect charger to estimate"
            } else {
                val now = System.currentTimeMillis()
                if (estimateStartPct < 0 || pct < estimateStartPct) {
                    estimateStartPct = pct
                    estimateStartTime = now
                    estimate.text = "Calculating… wait for battery level to rise"
                } else if (pct > estimateStartPct && estimateStartTime > 0L) {
                    val gained = pct - estimateStartPct
                    val elapsedMinutes = (now - estimateStartTime) / 60000.0
                    val minutesPerPercent = elapsedMinutes / gained
                    val remainingMinutes = (100 - pct) * minutesPerPercent
                    if (remainingMinutes.isFinite() && remainingMinutes >= 0 && remainingMinutes < 24 * 60) {
                        val hours = remainingMinutes.toInt() / 60
                        val mins = remainingMinutes.toInt() % 60
                        estimate.text = if (hours > 0) "About ${hours}h ${mins}m remaining" else "About ${mins}m remaining"
                    } else {
                        estimate.text = "Calculating…"
                    }
                } else {
                    estimate.text = "Calculating… wait for battery level to rise"
                }
            }
            if (pct >= 100 && plugged && !lastFullNotified) {
                notifyFull()
                lastFullNotified = true
            }
            if (pct < 100) lastFullNotified = false
            val minute = System.currentTimeMillis() / 60000
            if (isCharging && minute.toInt() != lastLogMinute) {
                lastLogMinute = minute.toInt()
                val stamp = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date())
                val line = "$stamp  •  $pct%  •  ${if (ua != 0) String.format(Locale.US, "%.2f W", watts) else "-- W"}"
                logs.add(0, line)
                val saved = getSharedPreferences("watt_meter_v11", MODE_PRIVATE).getString("logs", "") ?: ""
                val all = (listOf(line) + saved.lines().filter { it.isNotBlank() }).distinct().take(120)
                getSharedPreferences("watt_meter_v11", MODE_PRIVATE).edit().putString("logs", all.joinToString("\n")).apply()
                if (ua != 0 && mv > 0) { powerSamples.add((watts * 10).toInt()); if (powerSamples.size > 24) powerSamples.removeAt(0); graph.text = powerSamples.joinToString(" ") { "▂▃▄▅▆▇█"[((it / 5).coerceIn(0, 6))].toString() } }
                daily.text = "Today: " + all.count { it.startsWith(SimpleDateFormat("yyyy-MM-dd", Locale.getDefault()).format(Date())) } + " samples today"
                if (logs.size > 12) logs.removeAt(logs.lastIndex)
                history.text = logs.joinToString("\n").ifEmpty { "No charging sessions recorded yet." }
            }
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences("watt_meter_v11", MODE_PRIVATE)
        lightMode = prefs.getBoolean("light_mode", false)
        if (lightMode) { bg = Color.rgb(242, 246, 250); panel = Color.WHITE; neon = Color.rgb(0, 125, 112); muted = Color.rgb(85, 100, 115) }
        createChannel()
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 41)
        }
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 26, 20, 20)
            setBackgroundColor(bg)
        }
        val scroll = ScrollView(this)
        val content = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val brand = label("WATT METER", 25f, neon, true)
        content.addView(brand)
        content.addView(label("LIVE BATTERY MONITOR", 11f, muted, true).apply { letterSpacing = .18f })
        content.addView(space(18))
        val hero = card()
        hero.addView(label("CHARGING POWER", 12f, muted, true))
        power = label("-- W", 48f, neon, true)
        hero.addView(power)
        status = label("CHECKING BATTERY…", 11f, muted, true)
        hero.addView(status)
        content.addView(hero)
        content.addView(space(14))
        val grid = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        val row1 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        battery = metric(row1, "BATTERY", "--")
        voltage = metric(row1, "VOLTAGE", "--")
        val row2 = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        current = metric(row2, "CURRENT", "--")
        temp = metric(row2, "TEMPERATURE", "--")
        grid.addView(row1); grid.addView(space(10)); grid.addView(row2)
        content.addView(grid)
        content.addView(space(14))
        val estimateCard = card()
        estimateCard.addView(label("ESTIMATED TIME", 12f, muted, true))
        estimate = label("Full-charge time: --", 18f, Color.WHITE, true)
        estimateCard.addView(estimate)
        content.addView(estimateCard)
        content.addView(space(14))
        val historyCard = card()
        historyCard.addView(label("CHARGING HISTORY", 13f, neon, true))
        history = label("No charging sessions recorded yet.", 13f, Color.WHITE, false)
        historyCard.addView(history)
        content.addView(historyCard)
        content.addView(space(14))
        val healthCard = card()
        healthCard.addView(label("BATTERY HEALTH & CAPACITY", 13f, neon, true))
        health = label("Health: checking…", 16f, Color.WHITE, true)
        capacity = label("Estimated capacity: checking…", 14f, Color.WHITE, false)
        healthCard.addView(health); healthCard.addView(capacity)
        content.addView(healthCard)
        content.addView(space(14))
        val statsCard = card()
        statsCard.addView(label("CHARGING SPEED GRAPH", 13f, neon, true))
        graph = label("Waiting for charging samples…", 18f, Color.WHITE, true)
        statsCard.addView(graph)
        daily = label("Daily report: collecting data…", 12f, muted, false)
        statsCard.addView(daily)
        content.addView(statsCard)
        val themeButton = android.widget.Button(this).apply { text = if (lightMode) "Switch to dark theme" else "Switch to light theme"; setOnClickListener { getSharedPreferences("watt_meter_v11", MODE_PRIVATE).edit().putBoolean("light_mode", !lightMode).apply(); recreate() } }
        content.addView(themeButton)
        content.addView(space(16))
        content.addView(label("Power is estimated from Android battery sensors. Hardware may not report current; charger-rated wattage is not measured.", 11f, muted, false))
        scroll.addView(content)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        val nav = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            setPadding(4, 10, 4, 6)
            background = GradientDrawable().apply {
                setColor(Color.rgb(12, 18, 29))
                cornerRadius = 18f
                setStroke(1, Color.rgb(35, 55, 68))
            }
        }
        fun navItem(title: String, action: () -> Unit) {
            val item = TextView(this).apply {
                text = title
                textSize = 11f
                gravity = Gravity.CENTER
                setTextColor(neon)
                typeface = Typeface.create("sans-serif", Typeface.BOLD)
                setPadding(5, 8, 5, 8)
                isClickable = true
                isFocusable = true
                setOnClickListener { action() }
            }
            nav.addView(item, LinearLayout.LayoutParams(0, -2, 1f))
        }
        navItem("⌂\nHome") { scroll.smoothScrollTo(0, 0) }
        navItem("▤\nHistory") { scroll.post { scroll.smoothScrollTo(0, historyCard.top) } }
        navItem("▥\nStats") {
            android.widget.Toast.makeText(this, "Live battery stats are shown on Home.", android.widget.Toast.LENGTH_SHORT).show()
        }
        navItem("ⓘ\nAbout") {
            android.app.AlertDialog.Builder(this)
                .setTitle("WATT METER")
                .setMessage("Live Battery Monitor\nVersion 1.1.0\n\nBattery power is estimated using Android battery sensors. Actual charger output may differ.")
                .setPositiveButton("OK", null)
                .show()
        }
        root.addView(nav, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8 })
        setContentView(root)
        val savedLogs = getSharedPreferences("watt_meter_v11", MODE_PRIVATE).getString("logs", "") ?: ""
        logs.addAll(savedLogs.lines().filter { it.isNotBlank() }.take(12))
        history.text = logs.joinToString("\n").ifEmpty { "No charging sessions recorded yet." }
        val sticky = registerReceiver(receiver, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        if (sticky != null) receiver.onReceive(this, sticky)
    }

    private fun label(text: String, size: Float, color: Int, bold: Boolean) = TextView(this).apply {
        this.text = text; textSize = size; setTextColor(color)
        typeface = if (bold) Typeface.create("sans-serif", Typeface.BOLD) else Typeface.create("sans-serif", Typeface.NORMAL)
        setPadding(0, 4, 0, 4)
    }
    private fun card(): LinearLayout = LinearLayout(this).apply {
        orientation = LinearLayout.VERTICAL; setPadding(18, 16, 18, 16)
        background = GradientDrawable().apply { setColor(panel); cornerRadius = 22f; setStroke(1, Color.rgb(35, 55, 68)) }
    }
    private fun space(h: Int) = View(this).apply { layoutParams = LinearLayout.LayoutParams(1, h) }
    private fun metric(parent: LinearLayout, title: String, initial: String): TextView {
        val box = card()
        box.layoutParams = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.WRAP_CONTENT, 1f).apply { marginEnd = 5 }
        box.addView(label(title, 10f, muted, true))
        val value = label(initial, 22f, Color.WHITE, true)
        box.addView(value); parent.addView(box)
        return value
    }
    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(NotificationChannel("watt_full", "Battery alerts", NotificationManager.IMPORTANCE_DEFAULT))
        }
    }
    private fun notifyFull() {
        if (Build.VERSION.SDK_INT >= 33 && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) return
        val nm = getSystemService(NOTIFICATION_SERVICE) as NotificationManager
        val n = if (Build.VERSION.SDK_INT >= 26) Notification.Builder(this, "watt_full") else Notification.Builder(this)
        n.setSmallIcon(android.R.drawable.ic_lock_idle_charging).setContentTitle("WATT METER").setContentText("Battery is fully charged (100%).").setAutoCancel(true)
        nm.notify(1001, n.build())
    }
    override fun onDestroy() {
        try { unregisterReceiver(receiver) } catch (_: Exception) {}
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
