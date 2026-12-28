package com.sayed.wattmeter

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.animation.AlphaAnimation
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView

class SplashActivity : Activity() {
    private val handler = Handler(Looper.getMainLooper())
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = Color.rgb(8, 12, 20)
        window.navigationBarColor = Color.rgb(8, 12, 20)
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(28, 28, 28, 28)
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(Color.rgb(8, 12, 20), Color.rgb(14, 20, 34), Color.rgb(8, 12, 20))
            )
        }
        val logo = ImageView(this).apply {
            setImageResource(R.drawable.ic_watt_meter)
            layoutParams = LinearLayout.LayoutParams(132.dp, 132.dp)
        }
        val title = TextView(this).apply {
            text = "WATT METER"
            textSize = 30f
            setTextColor(Color.rgb(0, 235, 190))
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            letterSpacing = .06f
            gravity = Gravity.CENTER
        }
        val subtitle = TextView(this).apply {
            text = "LIVE BATTERY MONITOR"
            textSize = 12f
            setTextColor(Color.rgb(145, 160, 178))
            letterSpacing = .2f
            gravity = Gravity.CENTER
        }
        val loading = TextView(this).apply {
            text = "MONITOR  •  OPTIMIZE  •  CHARGE SMART"
            textSize = 11f
            setTextColor(Color.LTGRAY)
            gravity = Gravity.CENTER
        }
        root.addView(logo)
        root.addView(title, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 18.dp })
        root.addView(subtitle, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 8.dp })
        root.addView(loading, LinearLayout.LayoutParams(-1, -2).apply { topMargin = 48.dp })
        setContentView(root)
        val fade = AlphaAnimation(0.25f, 1f).apply { duration = 900; repeatCount = 1; repeatMode = AlphaAnimation.REVERSE }
        logo.startAnimation(fade)
        handler.postDelayed({
            startActivity(Intent(this, MainActivity::class.java))
            finish()
        }, 1600)
    }
    private val Int.dp: Int get() = (this * resources.displayMetrics.density).toInt()
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}