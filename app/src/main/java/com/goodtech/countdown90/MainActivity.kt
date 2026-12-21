package com.goodtech.countdown90

import android.app.Activity
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    companion object {
        private const val END_TIME = 1805436000000L
        private const val PURPLE = 0xFF5B35A8.toInt()
        private const val TILE = 0xFF7652C5.toInt()
    }

    private val handler = Handler(Looper.getMainLooper())
    private lateinit var daysValue: TextView
    private lateinit var hoursValue: TextView
    private lateinit var minutesValue: TextView
    private lateinit var secondsValue: TextView
    private lateinit var status: TextView

    private val ticker = object : Runnable {
        override fun run() {
            renderCountdown()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = PURPLE
        window.navigationBarColor = PURPLE
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        setContentView(buildScreen())
        renderCountdown()
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun buildScreen(): View {
        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(28), dp(20), dp(24))
            setBackgroundColor(0xFFF4F0FB.toInt())
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        val title = TextView(this).apply {
            text = "تحدّي 90 يوماً"
            textSize = 25f
            setTextColor(PURPLE)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
        }
        root.addView(title, matchWrap())

        val subtitle = TextView(this).apply {
            text = "الوقت المتبقي حتى نهاية التحدّي"
            textSize = 15f
            setTextColor(0xFF655A73.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(26))
        }
        root.addView(subtitle, matchWrap())

        val tiles = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER
            layoutDirection = View.LAYOUT_DIRECTION_LTR
        }
        daysValue = addTile(tiles, "يوم", "0")
        hoursValue = addTile(tiles, "ساعة", "00")
        minutesValue = addTile(tiles, "دقيقة", "00")
        secondsValue = addTile(tiles, "ثانية", "00")
        root.addView(tiles, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(112)
        ))

        status = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF655A73.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(24), 0, dp(8))
        }
        root.addView(status, matchWrap())

        val date = TextView(this).apply {
            text = "موعد النهاية: 19 آذار 2027 — الساعة 09:00 صباحاً"
            textSize = 13f
            setTextColor(PURPLE)
            gravity = Gravity.CENTER
            setPadding(0, dp(4), 0, dp(28))
        }
        root.addView(date, matchWrap())

        val refresh = Button(this).apply {
            text = "تحديث الويدجيت"
            setTextColor(Color.WHITE)
            background = rounded(PURPLE, 18)
            setOnClickListener {
                CountdownWidgetProvider.refresh(this@MainActivity)
                status.text = "تم إرسال تحديث للويدجيت"
            }
        }
        root.addView(refresh, LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT, dp(52)
        ))

        val hint = TextView(this).apply {
            text = "لإظهار العدّاد على الشاشة الرئيسية: اضغط مطولاً على مساحة فارغة، ثم اختر «الأدوات» وابحث عن «عداد 90 يوماً» وأضفه."
            textSize = 13f
            setTextColor(0xFF655A73.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(8), dp(22), dp(8), 0)
        }
        root.addView(hint, matchWrap())
        return root
    }

    private fun addTile(parent: LinearLayout, label: String, initial: String): TextView {
        val box = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            background = rounded(TILE, 14)
            setPadding(dp(4), dp(8), dp(4), dp(8))
        }
        val value = TextView(this).apply {
            text = initial
            textSize = 25f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            includeFontPadding = false
        }
        val caption = TextView(this).apply {
            text = label
            textSize = 11f
            setTextColor(0xFFEDE5FF.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(7), 0, 0)
        }
        box.addView(value, matchWrap())
        box.addView(caption, matchWrap())
        val params = LinearLayout.LayoutParams(0, LinearLayout.LayoutParams.MATCH_PARENT, 1f)
        params.setMargins(dp(3), 0, dp(3), 0)
        parent.addView(box, params)
        return value
    }

    private fun renderCountdown() {
        val remaining = (END_TIME - System.currentTimeMillis()).coerceAtLeast(0L)
        val days = TimeUnit.MILLISECONDS.toDays(remaining)
        val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60
        daysValue.text = days.toString()
        hoursValue.text = String.format(Locale.US, "%02d", hours)
        minutesValue.text = String.format(Locale.US, "%02d", minutes)
        secondsValue.text = String.format(Locale.US, "%02d", seconds)
        status.text = if (remaining > 0) "العدّاد يعمل ويتحدّث كل ثانية" else "انتهى التحدّي"
    }

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color)
        cornerRadius = dp(radius).toFloat()
    }

    private fun matchWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
