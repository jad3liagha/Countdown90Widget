package com.goodtech.countdown90

import android.app.Activity
import android.app.AlertDialog
import android.app.DatePickerDialog
import android.app.TimePickerDialog
import android.content.Context
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.os.Bundle
import android.os.Build
import android.content.pm.PackageManager
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.View
import android.view.WindowInsets
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ProgressBar
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.TimeUnit

data class CountdownItem(val id: String, var name: String, var start: Long, var end: Long)

class MainActivity : Activity() {
    companion object {
        const val PREFS = "countdowns_store"
        const val KEY_ITEMS = "items"
        const val KEY_SELECTED = "selected"
    }

    private var darkMode = false
    private val GREEN get() = if (darkMode) 0xFF0D3028.toInt() else 0xFF123D32.toInt()
    private val EMERALD get() = if (darkMode) 0xFF2A8A6D.toInt() else 0xFF176B55.toInt()
    private val GOLD get() = 0xFFC6A45A.toInt()
    private val IVORY get() = if (darkMode) 0xFF101A16.toInt() else 0xFFF6F3E9.toInt()
    private val SURFACE get() = if (darkMode) 0xFF1B2923.toInt() else Color.WHITE
    private val SURFACE_ALT get() = if (darkMode) 0xFF24342D.toInt() else 0xFFF0F1EA.toInt()
    private val PRIMARY_TEXT get() = if (darkMode) 0xFFF1F2EA.toInt() else GREEN
    private val SECONDARY_TEXT get() = if (darkMode) 0xFFB7C3BA.toInt() else 0xFF69766D.toInt()
    private val MUTED_TEXT get() = if (darkMode) 0xFF9BA99F.toInt() else 0xFF778079.toInt()

    private val handler = Handler(Looper.getMainLooper())
    private var items = mutableListOf<CountdownItem>()
    private var selectedId = ""
    private lateinit var root: LinearLayout
    private lateinit var title: TextView
    private lateinit var dateLine: TextView
    private lateinit var values: TextView
    private lateinit var progress: ProgressBar
    private lateinit var progressText: TextView
    private lateinit var status: TextView
    private lateinit var counterList: LinearLayout

    private val ticker = object : Runnable {
        override fun run() {
            render()
            val now = System.currentTimeMillis()
            handler.postDelayed(this, 1000L - (now % 1000L))
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        darkMode = getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean("dark_mode", false)
        setTheme(if (darkMode) R.style.AppTheme_Dark else R.style.AppTheme)
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 35) {
            window.statusBarColor = Color.TRANSPARENT
            window.navigationBarColor = Color.TRANSPARENT
            window.decorView.systemUiVisibility = if (darkMode) 0 else
                View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR or View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR
        } else {
            window.statusBarColor = GREEN
            window.navigationBarColor = GREEN
        }
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        load()
        setContentView(buildScreen())
        render()
        if (items.isEmpty()) root.post { createCounter() }
    }

    override fun onResume() {
        super.onResume()
        handler.removeCallbacks(ticker)
        handler.post(ticker)
        // Reconcile persisted alarms and widget with the phone's current wall clock.
        CountdownNotificationReceiver.scheduleAll(this)
        CountdownWidgetProvider.refresh(this)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    override fun onDestroy() {
        handler.removeCallbacks(ticker)
        super.onDestroy()
    }

    private fun load() {
        val p = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        selectedId = p.getString(KEY_SELECTED, "") ?: ""
        val array = try { JSONArray(p.getString(KEY_ITEMS, "[]")) } catch (_: Exception) { JSONArray() }
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            val id = o.optString("id")
            val start = o.optLong("start")
            val end = o.optLong("end")
            if (id.isNotBlank() && end > start) {
                items.add(CountdownItem(id, o.optString("name", "عداد جديد"), start, end))
            }
        }
        if (items.none { it.id == selectedId }) selectedId = items.firstOrNull()?.id ?: ""
    }

    private fun save() {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("name", item.name)
                .put("start", item.start).put("end", item.end))
        }
        val saved = getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ITEMS, array.toString())
            .putString(KEY_SELECTED, selectedId)
            .commit()
        if (!saved) {
            Toast.makeText(this, "تعذّر حفظ التغييرات. حاول مجدداً.", Toast.LENGTH_LONG).show()
            return
        }
        CountdownWidgetProvider.refresh(this)
        CountdownNotificationReceiver.scheduleAll(this)
    }

    private fun current(): CountdownItem? = items.firstOrNull { it.id == selectedId }

    private fun buildScreen(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(18), dp(18), dp(18), dp(28))
            setBackgroundColor(IVORY)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }

        // Compact brand header
        val header = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(0, dp(4), 0, dp(8))
        }
        val brandMark = TextView(this).apply {
            text = "GT"
            textSize = 15f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            gravity = Gravity.CENTER
            setTextColor(GOLD)
            background = rounded(GREEN, 13)
        }
        header.addView(brandMark, LinearLayout.LayoutParams(dp(42), dp(42)))
        val brandText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(10), 0, 0, 0)
        }
        brandText.addView(TextView(this).apply {
            text = "GoodTech"
            textSize = 16f
            typeface = Typeface.create("sans-serif-bold", Typeface.NORMAL)
            setTextColor(PRIMARY_TEXT)
        }, matchWrap())
        brandText.addView(TextView(this).apply {
            text = "COUNTDOWN  •  وقتك يستحق أن يُحسب"
            textSize = 10f
            letterSpacing = 0.06f
            setTextColor(SECONDARY_TEXT)
        }, matchWrap())
        header.addView(brandText, LinearLayout.LayoutParams(0, -2, 1f))
        val settings = TextView(this).apply {
            text = "⚙"
            textSize = 21f
            gravity = Gravity.CENTER
            setTextColor(PRIMARY_TEXT)
            background = rounded(SURFACE, 14)
            isClickable = true
            isFocusable = true
            contentDescription = "الإعدادات"
            setOnClickListener { showSettings() }
        }
        header.addView(settings, LinearLayout.LayoutParams(dp(46), dp(46)))
        root.addView(header, matchWrap())

        val intro = TextView(this).apply {
            text = "ركّز على ما ينتظرك."
            textSize = 21f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(PRIMARY_TEXT)
            gravity = Gravity.START
            setPadding(0, dp(15), 0, dp(3))
        }
        root.addView(intro, matchWrap())
        root.addView(TextView(this).apply {
            text = "كل لحظة تقرّبك من هدفك."
            textSize = 13f
            setTextColor(SECONDARY_TEXT)
            gravity = Gravity.START
            setPadding(0, 0, 0, dp(12))
        }, matchWrap())

        // Main countdown hero
        val hero = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setPadding(dp(20), dp(22), dp(20), dp(20))
            background = GradientDrawable(
                GradientDrawable.Orientation.TL_BR,
                intArrayOf(GREEN, EMERALD, if (darkMode) 0xFF174B3C.toInt() else 0xFF245F4C.toInt())
            ).apply {
                cornerRadius = dp(26).toFloat()
                setStroke(dp(1), if (darkMode) 0xFF477A65.toInt() else 0xFF3B8068.toInt())
            }
            elevation = dp(3).toFloat()
        }
        hero.addView(TextView(this).apply {
            text = "العدّ التنازلي"
            textSize = 12f
            letterSpacing = 0.08f
            setTextColor(0xFFD8C99F.toInt())
            gravity = Gravity.CENTER
        }, matchWrap())
        title = TextView(this).apply {
            textSize = 22f
            setTextColor(Color.WHITE)
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            gravity = Gravity.CENTER
            maxLines = 2
            setPadding(0, dp(7), 0, dp(5))
        }
        hero.addView(title, matchWrap())
        values = TextView(this).apply {
            textSize = 35f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            setPadding(dp(4), dp(9), dp(4), dp(9))
            letterSpacing = 0.01f
            includeFontPadding = false
        }
        hero.addView(values, matchWrap())
        status = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFFE9E5D8.toInt())
            gravity = Gravity.CENTER
            setPadding(0, dp(3), 0, dp(9))
        }
        hero.addView(status, matchWrap())
        dateLine = TextView(this).apply {
            textSize = 11f
            setTextColor(0xFFD1DCCF.toInt())
            gravity = Gravity.CENTER
            setLineSpacing(dp(3).toFloat(), 1f)
        }
        hero.addView(dateLine, matchWrap())
        root.addView(hero, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(7)
            bottomMargin = dp(13)
        })

        // Progress panel
        val progressCard = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(16), dp(15), dp(16), dp(16))
            background = GradientDrawable().apply {
                setColor(SURFACE)
                cornerRadius = dp(20).toFloat()
                setStroke(dp(1), if (darkMode) 0xFF34463D.toInt() else 0xFFE5E8E0.toInt())
            }
        }
        val progressHeader = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
        }
        progressHeader.addView(TextView(this).apply {
            text = "تقدّم الهدف"
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PRIMARY_TEXT)
        }, LinearLayout.LayoutParams(0, -2, 1f))
        progressText = TextView(this).apply {
            textSize = 13f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(EMERALD)
            gravity = Gravity.END
        }
        progressHeader.addView(progressText, linearWrap())
        progressCard.addView(progressHeader, matchWrap())
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(EMERALD)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(SURFACE_ALT)
        }
        progressCard.addView(progress, LinearLayout.LayoutParams(-1, dp(8)).apply {
            topMargin = dp(13)
        })
        root.addView(progressCard, LinearLayout.LayoutParams(-1, -2).apply {
            bottomMargin = dp(17)
        })

        // Primary action
        val createButton = makeActionButton("＋   إنشاء عدّاد جديد", EMERALD) { createCounter() }.apply {
            textSize = 15f
            typeface = Typeface.create("sans-serif-medium", Typeface.BOLD)
            background = rounded(EMERALD, 17)
            minHeight = dp(58)
            contentDescription = "إنشاء عداد تنازلي جديد"
        }
        root.addView(createButton, LinearLayout.LayoutParams(-1, dp(58)).apply {
            bottomMargin = dp(17)
        })

        addSectionLabel(root, "مساحتك الزمنية")
        counterList = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        root.addView(counterList, matchWrap())

        addSectionLabel(root, "إجراءات سريعة")
        addButtonRow(root, "اختيار عداد", GREEN, { chooseCounter() },
            "تعديل المدة", EMERALD, { chooseDurationOrEnd() })
        addButtonRow(root, "تعديل الاسم", GREEN, { renameCounter() },
            "تاريخ البداية", GREEN, { chooseStart() })
        addButtonRow(root, "ابدأ من الآن", EMERALD, { resetStartToNow() },
            "الإحصائيات", GREEN, { showStats() })
        addButton(root, "إعدادات التنبيهات", GREEN) { showNotificationSettings() }
        addButton(root, "حذف العداد الحالي", 0xFF8A453C.toInt()) { deleteCounter() }

        val widgetHint = TextView(this).apply {
            text = "أضف ويدجيت GoodTech إلى شاشتك الرئيسية لمتابعة عدّادك بنظرة واحدة. يتحدّث تلقائياً وفق قيود نظام Android."
            textSize = 11f
            setTextColor(MUTED_TEXT)
            gravity = Gravity.CENTER
            setPadding(dp(12), dp(16), dp(12), dp(12))
            setLineSpacing(dp(2).toFloat(), 1f)
        }
        root.addView(widgetHint, matchWrap())

        val signature = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            gravity = Gravity.CENTER_VERTICAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
            setPadding(dp(14), dp(12), dp(14), dp(12))
            background = rounded(SURFACE_ALT, 17)
            isClickable = true
            isFocusable = true
            setOnClickListener { showAbout() }
        }
        val mark = TextView(this).apply {
            text = "GT"
            textSize = 16f
            typeface = Typeface.create("sans-serif-black", Typeface.NORMAL)
            setTextColor(GOLD)
            gravity = Gravity.CENTER
            background = rounded(GREEN, 12)
        }
        signature.addView(mark, LinearLayout.LayoutParams(dp(42), dp(42)))
        val signatureText = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(dp(12), 0, 0, 0)
        }
        signatureText.addView(TextView(this).apply {
            text = "GoodTech"
            textSize = 14f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PRIMARY_TEXT)
        }, matchWrap())
        signatureText.addView(TextView(this).apply {
            text = "الإصدار \${BuildConfig.VERSION_NAME}  •  حول التطبيق"
            textSize = 11f
            setTextColor(SECONDARY_TEXT)
        }, matchWrap())
        signature.addView(signatureText, LinearLayout.LayoutParams(0, -2, 1f))
        signature.addView(TextView(this).apply {
            text = "ⓘ"
            textSize = 20f
            setTextColor(EMERALD)
        }, linearWrap())
        root.addView(signature, LinearLayout.LayoutParams(-1, -2).apply {
            topMargin = dp(12)
            bottomMargin = dp(8)
        })

        root.setOnApplyWindowInsetsListener { view, insets ->
            val topInset: Int
            val bottomInset: Int
            if (Build.VERSION.SDK_INT >= 30) {
                val bars = insets.getInsets(WindowInsets.Type.systemBars())
                topInset = bars.top
                bottomInset = bars.bottom
            } else {
                topInset = insets.systemWindowInsetTop
                bottomInset = insets.systemWindowInsetBottom
            }
            view.setPadding(dp(18), dp(18) + topInset, dp(18), dp(28) + bottomInset)
            insets
        }
        return ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root)
        }
    }

    private fun addSectionLabel(parent: LinearLayout, label: String) {
        val text = TextView(this).apply {
            this.text = label
            textSize = 15f
            typeface = Typeface.DEFAULT_BOLD
            setTextColor(PRIMARY_TEXT)
            gravity = Gravity.START
            setPadding(dp(2), dp(9), dp(2), dp(10))
        }
        parent.addView(text, matchWrap())
    }

    private fun addButtonRow(
        parent: LinearLayout,
        firstLabel: String, firstColor: Int, firstAction: () -> Unit,
        secondLabel: String, secondColor: Int, secondAction: () -> Unit
    ) {
        val row = LinearLayout(this).apply {
            orientation = LinearLayout.HORIZONTAL
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val firstParams = LinearLayout.LayoutParams(0, dp(52), 1f)
        firstParams.setMargins(0, dp(4), dp(5), dp(4))
        row.addView(makeActionButton(firstLabel, firstColor, firstAction), firstParams)
        val secondParams = LinearLayout.LayoutParams(0, dp(52), 1f)
        secondParams.setMargins(dp(5), dp(4), 0, dp(4))
        row.addView(makeActionButton(secondLabel, secondColor, secondAction), secondParams)
        parent.addView(row, matchWrap())
    }

    private fun addButton(parent: LinearLayout, label: String, color: Int, action: () -> Unit) {
        val params = LinearLayout.LayoutParams(-1, dp(48))
        params.setMargins(0, dp(4), 0, dp(4))
        parent.addView(makeActionButton(label, color, action), params)
    }

    private fun makeActionButton(label: String, color: Int, action: () -> Unit): Button {
        return Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 13f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            elevation = 0f
            stateListAnimator = null
            minHeight = dp(48)
            background = rounded(color, 14)
            setOnClickListener { action() }
        }
    }


    private fun renderCounterList() {
        if (!::counterList.isInitialized) return
        counterList.removeAllViews()
        if (items.isEmpty()) {
            val empty = TextView(this).apply {
                text = "لا توجد عدّادات بعد. أنشئ عدّادك الأول للبدء."
                textSize = 13f
                gravity = Gravity.CENTER
                setTextColor(MUTED_TEXT)
                setPadding(dp(16), dp(22), dp(16), dp(22))
                background = rounded(SURFACE, 18)
            }
            counterList.addView(empty, matchWrap())
            return
        }

        val now = System.currentTimeMillis()
        items.sortedWith(compareBy<CountdownItem> {
            when {
                now < it.start -> 2
                now < it.end -> 0
                else -> 3
            }
        }.thenBy { it.end }).forEach { item ->
            val total = (item.end - item.start).coerceAtLeast(1L)
            val target = if (now < item.start) item.start else item.end
            val remaining = (target - now).coerceAtLeast(0L)
            val elapsed = (now - item.start).coerceIn(0L, total)
            val percent = (elapsed.toDouble() / total * 100.0).coerceIn(0.0, 100.0)
            val days = TimeUnit.MILLISECONDS.toDays(remaining)
            val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
            val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
            val state = when {
                now < item.start -> "قادم"
                now < item.end -> "جارٍ"
                else -> "مكتمل"
            }

            val card = LinearLayout(this).apply {
                orientation = LinearLayout.VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
                setPadding(dp(15), dp(13), dp(15), dp(13))
                val shape = GradientDrawable().apply {
                    setColor(if (item.id == selectedId) SURFACE else SURFACE_ALT)
                    cornerRadius = dp(18).toFloat()
                    setStroke(dp(1), if (item.id == selectedId) GOLD else if (darkMode) 0xFF34463D.toInt() else 0xFFE3E6DE.toInt())
                }
                background = shape
                isClickable = true
                isFocusable = true
                setOnClickListener {
                    selectedId = item.id
                    save()
                    render()
                }
                setOnLongClickListener {
                    selectedId = item.id
                    save()
                    val actions = arrayOf(
                        "تعديل الاسم",
                        "تغيير المدة أو النهاية",
                        "تغيير تاريخ البداية",
                        "إعادة ضبط البداية إلى الآن",
                        "حذف هذا العداد"
                    )
                    AlertDialog.Builder(this@MainActivity)
                        .setTitle(item.name)
                        .setItems(actions) { _, choice ->
                            when (choice) {
                                0 -> renameCounter()
                                1 -> chooseDurationOrEnd()
                                2 -> chooseStart()
                                3 -> resetStartToNow()
                                4 -> deleteCounter()
                            }
                        }
                        .setNegativeButton("إغلاق", null)
                        .show()
                    true
                }
            }

            val top = LinearLayout(this).apply {
                orientation = LinearLayout.HORIZONTAL
                gravity = Gravity.CENTER_VERTICAL
                layoutDirection = View.LAYOUT_DIRECTION_RTL
            }
            val nameView = TextView(this).apply {
                text = item.name
                textSize = 15f
                maxLines = 1
                ellipsize = android.text.TextUtils.TruncateAt.END
                typeface = Typeface.DEFAULT_BOLD
                setTextColor(PRIMARY_TEXT)
            }
            top.addView(nameView, LinearLayout.LayoutParams(0, -2, 1f))
            val badge = TextView(this).apply {
                text = if (item.id == selectedId) "المحدد • $state" else state
                textSize = 10f
                setTextColor(if (now >= item.end) MUTED_TEXT else EMERALD)
                setPadding(dp(9), dp(5), dp(9), dp(5))
                background = rounded(
                    if (item.id == selectedId) { if (darkMode) 0xFF51452B.toInt() else 0xFFECE4D0.toInt() }
                    else { if (darkMode) 0xFF254238.toInt() else 0xFFE3EEE7.toInt() }, 30
                )
            }
            top.addView(badge, linearWrap())
            card.addView(top, matchWrap())

            val detail = TextView(this).apply {
                text = if (now >= item.end) {
                    "اكتمل العدّاد  •  " + String.format(Locale.US, "%.1f", percent) + "%"
                } else {
                    days.toString() + " يوم  •  " +
                        String.format(Locale.US, "%02d:%02d", hours, minutes) + "  •  " +
                        String.format(Locale.US, "%.1f", percent) + "%"
                }
                textSize = 12f
                setTextColor(SECONDARY_TEXT)
                setPadding(0, dp(8), 0, 0)
            }
            card.addView(detail, matchWrap())

            val miniProgress = ProgressBar(
                this, null, android.R.attr.progressBarStyleHorizontal
            ).apply {
                max = 1000
                progress = (percent * 10.0).toInt()
                progressTintList = android.content.res.ColorStateList.valueOf(EMERALD)
                progressBackgroundTintList = android.content.res.ColorStateList.valueOf(
                    if (darkMode) 0xFF34463D.toInt() else 0xFFE5E9E1.toInt()
                )
                contentDescription = "نسبة إنجاز ${item.name}: ${String.format(Locale.US, "%.1f", percent)} بالمئة"
            }
            val miniProgressParams = LinearLayout.LayoutParams(-1, dp(5)).apply {
                topMargin = dp(11)
            }
            card.addView(miniProgress, miniProgressParams)
            card.contentDescription = "${item.name}. الحالة: $state. " +
                "الإنجاز ${String.format(Locale.US, "%.1f", percent)} بالمئة. " +
                "اضغط لاختيار العداد، أو اضغط مطولاً لعرض الإجراءات."
            card.isSelected = item.id == selectedId

            val params = LinearLayout.LayoutParams(-1, -2)
            params.setMargins(0, 0, 0, dp(9))
            counterList.addView(card, params)
        }
    }

    private fun render() {
        renderCounterList()
        val item = current()
        if (item == null) {
            title.text = "عدادك الشخصي"
            values.text = "أنشئ عدادك الأول"
            dateLine.text = "لا توجد تواريخ محددة بعد"
            progress.progress = 0
            progressText.text = "نسبة الإنجاز  0%"
            status.text = "أنشئ عداداً جديداً للبدء"
            return
        }

        val now = System.currentTimeMillis()
        val total = (item.end - item.start).coerceAtLeast(1L)
        val beforeStart = now < item.start
        val target = if (beforeStart) item.start else item.end
        val remaining = (target - now).coerceAtLeast(0L)
        val elapsed = (now - item.start).coerceIn(0L, total)
        val percent = (elapsed.toDouble() / total * 100.0).coerceIn(0.0, 100.0)

        val days = TimeUnit.MILLISECONDS.toDays(remaining)
        val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
        val minutes = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val seconds = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60

        title.text = item.name
        values.text = if (now >= item.end) "00\n00 : 00 : 00"
            else String.format(Locale.US, "%d\n%02d : %02d : %02d", days, hours, minutes, seconds)

        val formatter = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault()).apply {
            timeZone = java.util.TimeZone.getDefault()
        }
        dateLine.text = "البداية  ${formatter.format(Date(item.start))}\nالنهاية  ${formatter.format(Date(item.end))}"
        progress.progress = (percent * 10.0).toInt()
        progressText.text = "نسبة الإنجاز  ${String.format(Locale.US, "%.1f", percent)}%"
        status.text = when {
            now < item.start -> "يبدأ العد عند ${SimpleDateFormat("HH:mm", Locale.getDefault()).format(Date(item.start))}"
            now < item.end -> "العداد نشط • تتم المزامنة مع ساعة الهاتف"
            else -> "اكتمل العد التنازلي"
        }
    }

    private fun chooseCounter() {
        if (items.isEmpty()) return
        AlertDialog.Builder(this).setTitle("عداداتي")
            .setItems(items.map { it.name }.toTypedArray()) { _, which ->
                selectedId = items[which].id
                save()
                render()
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun createCounter() {
        val edit = EditText(this).apply {
            hint = "اسم العداد"
            textSize = 16f
            setSingleLine(true)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        AlertDialog.Builder(this)
            .setTitle("إنشاء عداد")
            .setMessage("سمِّ العداد، ثم اختر تاريخ البداية والمدة أو تاريخ النهاية.")
            .setView(edit)
            .setPositiveButton("متابعة") { _, _ ->
                val name = edit.text.toString().trim().ifBlank { "عداد جديد" }
                val previousId = selectedId
                val now = System.currentTimeMillis()
                val item = CountdownItem(UUID.randomUUID().toString(), name, now, now)
                items.add(item)
                selectedId = item.id
                chooseDurationOrEnd(isCreating = true, previousSelectedId = previousId)
            }
            .setNegativeButton("إلغاء", null)
            .show()
    }

    private fun resetStartToNow() {
        val item = current() ?: return
        val duration = item.end - item.start
        if (duration <= 0L) {
            Toast.makeText(this, "حدد مدة صحيحة أولاً", Toast.LENGTH_LONG).show()
            chooseDurationOrEnd()
            return
        }
        val newStart = System.currentTimeMillis()
        val newEnd = CountdownDateMath.moveStartKeepingCalendarDuration(
            item.start, item.end, newStart
        )
        if (newEnd <= newStart) {
            Toast.makeText(this, "تعذّر الحفاظ على مدة العداد. لم يتم تغيير البيانات.", Toast.LENGTH_LONG).show()
            return
        }
        item.start = newStart
        item.end = newEnd
        save()
        render()
        Toast.makeText(this, "تم ضبط البداية الآن مع الحفاظ على المدة التقويمية", Toast.LENGTH_SHORT).show()
    }

    private fun showSettings() {
        val options = arrayOf(
            if (darkMode) "تفعيل الوضع الفاتح" else "تفعيل الوضع الداكن",
            "إعدادات التنبيهات",
            "حول التطبيق"
        )
        AlertDialog.Builder(this)
            .setTitle("إعدادات التطبيق")
            .setItems(options) { _, which ->
                when (which) {
                    0 -> {
                        darkMode = !darkMode
                        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                            .putBoolean("dark_mode", darkMode).commit()
                        recreate()
                    }
                    1 -> showNotificationSettings()
                    2 -> showAbout()
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun showStats() {
        val item = current() ?: return
        val now = System.currentTimeMillis()
        val total = (item.end - item.start).coerceAtLeast(1L)
        val elapsed = (now - item.start).coerceIn(0L, total)
        val target = if (now < item.start) item.start else item.end
        val remaining = (target - now).coerceAtLeast(0L)
        val percent = (elapsed.toDouble() / total * 100.0).coerceIn(0.0, 100.0)
        val active = items.count { now >= it.start && now < it.end }
        val upcoming = items.count { now < it.start }
        val completed = items.count { now >= it.end }
        val message = "ملخص العدادات\n" +
            "الإجمالي: ${items.size}\nالنشطة: $active • القادمة: $upcoming • المكتملة: $completed\n\n" +
            "العداد الحالي: ${item.name}\n" +
            "المدة الإجمالية: ${TimeUnit.MILLISECONDS.toDays(total)} يوم\n" +
            "المنقضي: ${TimeUnit.MILLISECONDS.toDays(elapsed)} يوم\n" +
            "المتبقي: ${TimeUnit.MILLISECONDS.toDays(remaining)} يوم\n" +
            "الإنجاز: ${String.format(Locale.US, "%.1f", percent)}%\n\n" +
            "الساعات المنقضية: ${elapsed / 3_600_000L}\n" +
            "الساعات المتبقية: ${remaining / 3_600_000L}"
        AlertDialog.Builder(this)
            .setTitle("الإحصائيات")
            .setMessage(message)
            .setPositiveButton("إغلاق", null)
            .show()
    }

    private fun showNotificationSettings() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        CountdownNotificationReceiver.ensureChannel(this)
        val configured = prefs.getBoolean("notifications_enabled", false)
        val active = configured && CountdownNotificationReceiver.canPostNotifications(this)
        val explanation = "تنبيهات اختيارية عند منتصف المدة، وقبل النهاية بسبعة أيام ويوم واحد، وعند الانتهاء. يمكنك إصلاح إذن الإشعارات من هنا أيضاً. قد يؤخر Android وصولها عند توفير البطارية."

        AlertDialog.Builder(this)
            .setTitle("تنبيهات العدادات")
            .setMessage(explanation)
            .setPositiveButton(if (active) "إيقاف التنبيهات" else "تفعيل أو إصلاح التنبيهات") { _, _ ->
                if (active) {
                    prefs.edit().putBoolean("notifications_enabled", false).commit()
                    CountdownNotificationReceiver.scheduleAll(this)
                    Toast.makeText(this, "تم إيقاف التنبيهات", Toast.LENGTH_SHORT).show()
                } else {
                    val permissionMissing = Build.VERSION.SDK_INT >= 33 &&
                        checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    if (permissionMissing) {
                        val askedBefore = prefs.getBoolean("notification_permission_requested", false)
                        val blocked = askedBefore &&
                            !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)
                        if (blocked) {
                            openNotificationSettings()
                        } else {
                            prefs.edit().putBoolean("notification_permission_requested", true).commit()
                            requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 501)
                        }
                    } else {
                        prefs.edit().putBoolean("notifications_enabled", true).commit()
                        if (!CountdownNotificationReceiver.canPostNotifications(this)) {
                            openNotificationSettings()
                        } else {
                            CountdownNotificationReceiver.scheduleAll(this)
                            Toast.makeText(this, "تم تفعيل التنبيهات", Toast.LENGTH_SHORT).show()
                        }
                    }
                }
            }
            .setNegativeButton("إغلاق", null)
            .show()
    }

    private fun openNotificationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= 26) {
                android.content.Intent(android.provider.Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
                    .putExtra(android.provider.Settings.EXTRA_CHANNEL_ID, CountdownNotificationReceiver.CHANNEL_ID)
            } else {
                android.content.Intent("android.settings.APP_NOTIFICATION_SETTINGS")
                    .putExtra("app_package", packageName)
                    .putExtra("app_uid", applicationInfo.uid)
            }
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }
    }

    override fun onRequestPermissionsResult(
        requestCode: Int, permissions: Array<out String>, grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 501) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean("notifications_enabled", true).commit()
                if (CountdownNotificationReceiver.canPostNotifications(this)) {
                    CountdownNotificationReceiver.scheduleAll(this)
                    Toast.makeText(this, "تم منح الإذن وتفعيل التنبيهات", Toast.LENGTH_SHORT).show()
                } else {
                    openNotificationSettings()
                }
            } else {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
                    .putBoolean("notifications_enabled", false).commit()
                CountdownNotificationReceiver.scheduleAll(this)
                Toast.makeText(this, "لم يُمنح إذن الإشعارات. يمكنك تغييره من إعدادات التطبيق.", Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun showAbout() {
        val message = "Countdown\nالإصدار ${BuildConfig.VERSION_NAME}\n\n" +
            "تطوير: GoodTech\nهوية GoodTech المرئية مضافة داخل التطبيق.\n\n" +
            "التوقيع المرئي هو اعتماد بصري للناشر، وليس شهادة تشفير لملف APK. التوقيع الرسمي باسم GoodTech يحتاج مفتاح توقيع خاصاً محفوظاً بأمان."
        AlertDialog.Builder(this)
            .setTitle("حول التطبيق")
            .setMessage(message)
            .setPositiveButton("حسناً", null)
            .show()
    }

    private fun renameCounter() {
        val item = current() ?: return
        val edit = EditText(this).apply { setText(item.name); selectAll() }
        AlertDialog.Builder(this).setTitle("تعديل الاسم").setView(edit)
            .setPositiveButton("حفظ") { _, _ ->
                item.name = edit.text.toString().trim().ifBlank { item.name }
                save(); render()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun chooseDurationOrEnd(
        isCreating: Boolean = false,
        previousSelectedId: String = ""
    ) {
        val item = current() ?: return
        val cancelCreation = {
            if (isCreating) {
                items.removeAll { it.id == item.id }
                selectedId = previousSelectedId.takeIf { id -> items.any { it.id == id } }
                    ?: items.firstOrNull()?.id.orEmpty()
                save()
                render()
            }
        }
        val options = arrayOf(
            "7 أيام", "15 يوماً", "30 يوماً", "60 يوماً", "90 يوماً",
            "100 يوم", "180 يوماً", "سنة كاملة", "مدة مخصصة بالأيام",
            "تحديد تاريخ النهاية يدوياً"
        )
        val presetDays = longArrayOf(7, 15, 30, 60, 90, 100, 180)

        AlertDialog.Builder(this)
            .setTitle("المدة أو تاريخ النهاية")
            .setItems(options) { _, which ->
                when (which) {
                    in 0..6 -> {
                        item.end = addCalendarDays(item.start, presetDays[which])
                        save()
                        render()
                    }
                    7 -> {
                        item.end = Calendar.getInstance().apply {
                            timeInMillis = item.start
                            add(Calendar.YEAR, 1)
                        }.timeInMillis
                        save()
                        render()
                    }
                    8 -> {
                        val input = EditText(this).apply {
                            hint = "عدد الأيام"
                            inputType = android.text.InputType.TYPE_CLASS_NUMBER
                        }
                        AlertDialog.Builder(this)
                            .setTitle("مدة مخصصة")
                            .setMessage("أدخل عدداً من الأيام بين 1 و100000.")
                            .setView(input)
                            .setPositiveButton("تطبيق") { _, _ ->
                                val days = input.text.toString().toLongOrNull()
                                if (days != null && days in 1..100000) {
                                    item.end = addCalendarDays(item.start, days)
                                    save()
                                    render()
                                } else {
                                    Toast.makeText(this, "أدخل مدة صحيحة", Toast.LENGTH_LONG).show()
                                    cancelCreation()
                                }
                            }
                            .setNegativeButton("إلغاء") { _, _ -> cancelCreation() }
                            .setOnCancelListener { cancelCreation() }
                            .show()
                    }
                    9 -> chooseDateTime(item, false) { cancelCreation() }
                }
            }
            .setNegativeButton(if (isCreating) "إلغاء الإنشاء" else "إغلاق") { _, _ ->
                cancelCreation()
            }
            .setOnCancelListener { cancelCreation() }
            .show()
    }

    private fun addCalendarDays(start: Long, days: Long): Long =
        CountdownDateMath.endAfterCalendarDays(start, days)
    private fun chooseStart() {
        val item = current() ?: return
        chooseDateTime(item, true)
    }

    private fun chooseDateTime(item: CountdownItem, isStart: Boolean, onInvalid: (() -> Unit)? = null) {
        val initial = if (isStart) item.start else item.end
        val cal = Calendar.getInstance().apply { timeInMillis = initial }
        DatePickerDialog(this, { _, year, month, day ->
            val selected = Calendar.getInstance().apply {
                set(year, month, day, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), 0)
                set(Calendar.MILLISECOND, 0)
            }
            TimePickerDialog(this, { _, hour, minute ->
                selected.set(Calendar.HOUR_OF_DAY, hour)
                selected.set(Calendar.MINUTE, minute)
                val chosenTime = selected.timeInMillis
                val proposedStart = if (isStart) chosenTime else item.start
                val proposedEnd = if (isStart) {
                    CountdownDateMath.moveStartKeepingCalendarDuration(
                        item.start, item.end, chosenTime
                    )
                } else chosenTime
                if (proposedEnd <= proposedStart) {
                    Toast.makeText(this, "يجب أن تكون النهاية بعد البداية", Toast.LENGTH_LONG).show()
                    onInvalid?.invoke()
                } else {
                    item.start = proposedStart
                    item.end = proposedEnd
                    save()
                    render()
                }
            }, cal.get(Calendar.HOUR_OF_DAY), cal.get(Calendar.MINUTE), android.text.format.DateFormat.is24HourFormat(this)).show()
        }, cal.get(Calendar.YEAR), cal.get(Calendar.MONTH), cal.get(Calendar.DAY_OF_MONTH)).show()
    }

    private fun deleteCounter() {
        val item = current() ?: return
        AlertDialog.Builder(this).setTitle("حذف العداد؟").setMessage(item.name)
            .setPositiveButton("حذف") { _, _ ->
                items.removeAll { it.id == item.id }
                selectedId = items.firstOrNull()?.id ?: ""
                save(); render()
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun linearWrap() = LinearLayout.LayoutParams(
        LinearLayout.LayoutParams.WRAP_CONTENT, LinearLayout.LayoutParams.WRAP_CONTENT
    )

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
