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
        private const val GREEN = 0xFF123D32.toInt()
        private const val EMERALD = 0xFF176B55.toInt()
        private const val GOLD = 0xFFC6A45A.toInt()
        private const val IVORY = 0xFFF6F3E9.toInt()
    }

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

    private val ticker = object : Runnable {
        override fun run() {
            render()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = GREEN
        window.navigationBarColor = GREEN
        window.decorView.layoutDirection = View.LAYOUT_DIRECTION_RTL
        load()
        setContentView(buildScreen())
        render()
        CountdownNotificationReceiver.scheduleAll(this)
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

    private fun load() {
        val p = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        selectedId = p.getString(KEY_SELECTED, "") ?: ""
        val array = try { JSONArray(p.getString(KEY_ITEMS, "[]")) } catch (_: Exception) { JSONArray() }
        for (i in 0 until array.length()) {
            val o = array.optJSONObject(i) ?: continue
            items.add(CountdownItem(o.optString("id"), o.optString("name", "عداد جديد"),
                o.optLong("start"), o.optLong("end")))
        }
        if (items.none { it.id == selectedId }) selectedId = items.firstOrNull()?.id ?: ""
    }

    private fun save() {
        val array = JSONArray()
        items.forEach { item ->
            array.put(JSONObject().put("id", item.id).put("name", item.name)
                .put("start", item.start).put("end", item.end))
        }
        getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_ITEMS, array.toString()).putString(KEY_SELECTED, selectedId).apply()
        CountdownWidgetProvider.refresh(this)
        CountdownNotificationReceiver.scheduleAll(this)
    }

    private fun current(): CountdownItem? = items.firstOrNull { it.id == selectedId }

    private fun buildScreen(): View {
        root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER_HORIZONTAL
            setPadding(dp(20), dp(28), dp(20), dp(24))
            setBackgroundColor(IVORY)
            layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        val brand = TextView(this).apply {
            text = "COUNTDOWN"
            textSize = 12f
            letterSpacing = 0.22f
            setTextColor(GOLD)
            typeface = Typeface.DEFAULT_BOLD
        }
        root.addView(brand, matchWrap())
        title = TextView(this).apply {
            textSize = 26f
            setTextColor(GREEN)
            typeface = Typeface.DEFAULT_BOLD
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(8))
        }
        root.addView(title, matchWrap())
        dateLine = TextView(this).apply {
            textSize = 13f
            setTextColor(0xFF68766F.toInt())
            gravity = Gravity.CENTER
        }
        root.addView(dateLine, matchWrap())
        values = TextView(this).apply {
            textSize = 27f
            typeface = Typeface.create("sans-serif", Typeface.BOLD)
            setTextColor(Color.WHITE)
            gravity = Gravity.CENTER
            background = rounded(GREEN, 22)
            setPadding(dp(8), dp(28), dp(8), dp(28))
            letterSpacing = 0.02f
        }
        val vp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(116))
        vp.setMargins(0, dp(26), 0, dp(18))
        root.addView(values, vp)
        progress = ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal).apply {
            max = 1000
            progressTintList = android.content.res.ColorStateList.valueOf(EMERALD)
            progressBackgroundTintList = android.content.res.ColorStateList.valueOf(0xFFDCD8CC.toInt())
        }
        root.addView(progress, LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(8)))
        progressText = TextView(this).apply {
            textSize = 13f
            setTextColor(GREEN)
            gravity = Gravity.CENTER
            setPadding(0, dp(8), 0, dp(18))
        }
        root.addView(progressText, matchWrap())
        status = TextView(this).apply {
            textSize = 12f
            setTextColor(0xFF68766F.toInt())
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, dp(18))
        }
        root.addView(status, matchWrap())

        addButton(root, "اختيار عداد", GREEN) { chooseCounter() }
        addButton(root, "إنشاء عداد جديد", EMERALD) { createCounter() }
        addButton(root, "تغيير المدة أو تاريخ النهاية", GREEN) { chooseDurationOrEnd() }
        addButton(root, "تعديل الاسم", GREEN) { renameCounter() }
        addButton(root, "تحديد تاريخ ووقت البداية", GREEN) { chooseStart() }
        addButton(root, "ابدأ من اللحظة الحالية", EMERALD) { resetStartToNow() }
        addButton(root, "الإحصائيات", GREEN) { showStats() }
        addButton(root, "إعدادات التنبيهات", EMERALD) { showNotificationSettings() }
        addButton(root, "حذف العداد الحالي", 0xFF8A453C.toInt()) { deleteCounter() }
        val widgetHint = TextView(this).apply {
            text = "لإضافة الويدجيت: اضغط مطولاً على الشاشة الرئيسية ثم «الأدوات» واختر Countdown."
            textSize = 12f
            setTextColor(0xFF68766F.toInt())
            gravity = Gravity.CENTER
            setPadding(dp(6), dp(20), dp(6), 0)
        }
        root.addView(widgetHint, matchWrap())
        return ScrollView(this).apply {
            isFillViewport = true
            clipToPadding = false
            addView(root)
        }
    }

    private fun addButton(parent: LinearLayout, label: String, color: Int, action: () -> Unit) {
        val button = Button(this).apply {
            text = label
            isAllCaps = false
            setTextColor(Color.WHITE)
            textSize = 14f
            typeface = Typeface.create("sans-serif-medium", Typeface.NORMAL)
            letterSpacing = 0.01f
            elevation = 0f
            stateListAnimator = null
            background = rounded(color, 14)
            setOnClickListener { action() }
        }
        val lp = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, dp(48))
        lp.setMargins(0, dp(4), 0, dp(4))
        parent.addView(button, lp)
    }

    private fun render() {
        val item = current()
        if (item == null) {
            title.text = "عدادك الشخصي"
            values.text = "أنشئ عدادك الأول"
            dateLine.text = "اختر المدة وتاريخ البداية والنهاية"
            progress.progress = 0
            progressText.text = "لا يوجد عداد محدد"
            status.text = "يمكنك إنشاء أكثر من عداد وتبديلها متى شئت"
            return
        }
        val now = System.currentTimeMillis()
        val total = (item.end - item.start).coerceAtLeast(1L)
        val remaining = (item.end - now).coerceAtLeast(0L)
        val elapsed = (now - item.start).coerceIn(0L, total)
        val pct = (elapsed.toDouble() / total * 100.0).coerceIn(0.0, 100.0)
        val days = TimeUnit.MILLISECONDS.toDays(remaining)
        val hours = TimeUnit.MILLISECONDS.toHours(remaining) % 24
        val mins = TimeUnit.MILLISECONDS.toMinutes(remaining) % 60
        val secs = TimeUnit.MILLISECONDS.toSeconds(remaining) % 60
        title.text = item.name
        values.text = String.format(Locale.US, "%d\n%02d : %02d : %02d", days, hours, mins, secs)
        val fmt = SimpleDateFormat("yyyy/MM/dd  HH:mm", Locale.getDefault())
        dateLine.text = "البداية: ${fmt.format(Date(item.start))}\nالنهاية: ${fmt.format(Date(item.end))}"
        progress.progress = (pct * 10).toInt()
        progressText.text = "نسبة الإنجاز  ${String.format(Locale.getDefault(), "%.1f", pct)}%"
        status.text = if (now < item.start) "لم يبدأ العد بعد" else if (remaining > 0) "العداد نشط • الوقت محسوب من ساعة الهاتف" else "اكتمل العد التنازلي"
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
        val edit = EditText(this).apply { hint = "اسم العداد" }
        AlertDialog.Builder(this).setTitle("إنشاء عداد جديد").setMessage("لن تُفرض مدة أو نقطة نهاية. اختر المدة في الخطوة التالية.")
            .setView(edit)
            .setPositiveButton("متابعة") { _, _ ->
                val name = edit.text.toString().trim().ifBlank { "عداد جديد" }
                val now = System.currentTimeMillis()
                val item = CountdownItem(UUID.randomUUID().toString(), name, now, now)
                items.add(item)
                selectedId = item.id
                chooseDurationOrEnd(isCreating = true)
            }.setNegativeButton("إلغاء", null).show()
    }

    private fun resetStartToNow() {
        val item = current() ?: return
        val duration = (item.end - item.start).coerceAtLeast(60_000L)
        item.start = System.currentTimeMillis()
        item.end = item.start + duration
        save()
        render()
        Toast.makeText(this, "تم ضبط البداية على وقت الهاتف الحالي", Toast.LENGTH_SHORT).show()
    }

    private fun showStats() {
        val item = current() ?: return
        val now = System.currentTimeMillis()
        val total = (item.end - item.start).coerceAtLeast(1L)
        val elapsed = (now - item.start).coerceIn(0L, total)
        val remaining = (item.end - now).coerceAtLeast(0L)
        val pct = elapsed.toDouble() / total * 100.0
        fun days(ms: Long) = TimeUnit.MILLISECONDS.toDays(ms)
        val active = items.count { System.currentTimeMillis() >= it.start && System.currentTimeMillis() < it.end }
        val upcoming = items.count { System.currentTimeMillis() < it.start }
        val completed = items.count { System.currentTimeMillis() >= it.end }
        val message = "ملخص جميع العدادات\n" +
            "إجمالي العدادات: ${items.size}\nالنشطة: $active • القادمة: $upcoming • المكتملة: $completed\n\n" +
            "إحصائيات «${item.name}»\n" +
            "المدة الإجمالية: ${days(total)} يوم\n" +
            "الأيام المنقضية: ${days(elapsed)} يوم\n" +
            "الأيام المتبقية: ${days(remaining)} يوم\n" +
            "الإنجاز: ${String.format(Locale.getDefault(), "%.1f", pct)}%\n\n" +
            "الوقت المنقضي: ${elapsed / 3_600_000} ساعة\n" +
            "الوقت المتبقي: ${remaining / 3_600_000} ساعة"
        AlertDialog.Builder(this).setTitle("الإحصائيات")
            .setMessage(message).setPositiveButton("إغلاق", null).show()
    }

    private fun showNotificationSettings() {
        val prefs = getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val enabled = prefs.getBoolean("notifications_enabled", false)
        val options = arrayOf(if (enabled) "إيقاف التنبيهات" else "تفعيل التنبيهات")
        AlertDialog.Builder(this).setTitle("تنبيهات العدادات")
            .setMessage("عند التفعيل ستصلك تنبيهات عند الوصول إلى منتصف المدة، وعند بقاء 7 أيام أو يوم واحد، وعند انتهاء العداد. قد يؤخر Android بعض التنبيهات لتوفير البطارية.")
            .setItems(options) { _, _ ->
                if (enabled) {
                    prefs.edit().putBoolean("notifications_enabled", false).apply()
                    Toast.makeText(this, "تم إيقاف التنبيهات", Toast.LENGTH_SHORT).show()
                } else if (Build.VERSION.SDK_INT >= 33 &&
                    checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
                    val alreadyAsked = prefs.getBoolean("notification_permission_requested", false)
                    if (alreadyAsked && !shouldShowRequestPermissionRationale(android.Manifest.permission.POST_NOTIFICATIONS)) {
                        openNotificationSettings()
                    } else {
                        prefs.edit().putBoolean("notification_permission_requested", true).apply()
                        requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS), 501)
                    }
                } else {
                    prefs.edit().putBoolean("notifications_enabled", true).apply()
                    CountdownNotificationReceiver.scheduleAll(this)
                    Toast.makeText(this, "تم تفعيل التنبيهات", Toast.LENGTH_SHORT).show()
                }
            }.setNegativeButton("إغلاق", null).show()
    }

    private fun openNotificationSettings() {
        try {
            val intent = if (Build.VERSION.SDK_INT >= 26) {
                android.content.Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                    .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE, packageName)
            } else {
                android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    android.net.Uri.parse("package:$packageName"))
            }
            startActivity(intent)
        } catch (_: Exception) {
            startActivity(android.content.Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                android.net.Uri.parse("package:$packageName")))
        }
    }

    override fun onRequestPermissionsResult(requestCode: Int, permissions: Array<out String>, grantResults: IntArray) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == 501) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean("notifications_enabled", true).apply()
                CountdownNotificationReceiver.scheduleAll(this)
                Toast.makeText(this, "تم تفعيل التنبيهات", Toast.LENGTH_SHORT).show()
            } else {
                Toast.makeText(this, "لم يتم منح إذن الإشعارات؛ يمكنك تفعيله من إعدادات الهاتف", Toast.LENGTH_LONG).show()
            }
        }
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

    private fun chooseDurationOrEnd(isCreating: Boolean = false) {
        val item = current() ?: return
        val previousId = items.firstOrNull { it.id != item.id }?.id ?: ""
        val cancelCreation = {
            if (isCreating && item.end <= item.start) {
                items.removeAll { it.id == item.id }
                selectedId = previousId
                save()
                render()
            }
        }
        val options = arrayOf("7 أيام", "15 يوماً", "30 يوماً", "60 يوماً", "90 يوماً", "100 يوم", "180 يوماً", "سنة كاملة", "مدة مخصصة بالأيام", "تحديد تاريخ النهاية يدوياً")
        val presetDays = longArrayOf(7, 15, 30, 60, 90, 100, 180)
        AlertDialog.Builder(this).setTitle("المدة أو النهاية")
            .setItems(options) { _, which ->
                when (which) {
                    in 0..6 -> { item.end = addCalendarDays(item.start, presetDays[which]); save(); render() }
                    7 -> {
                        item.end = Calendar.getInstance().apply { timeInMillis = item.start; add(Calendar.YEAR, 1) }.timeInMillis
                        save(); render()
                    }
                    8 -> {
                        val input = EditText(this).apply { hint = "عدد الأيام"; inputType = android.text.InputType.TYPE_CLASS_NUMBER }
                        AlertDialog.Builder(this).setTitle("مدة مخصصة بالأيام").setView(input)
                            .setPositiveButton("تطبيق") { _, _ ->
                                val d = input.text.toString().toLongOrNull()
                                if (d != null && d in 1..100000) { item.end = addCalendarDays(item.start, d); save(); render() }
                                else Toast.makeText(this, "أدخل مدة صحيحة بين يوم و100000 يوم", Toast.LENGTH_LONG).show()
                            }.setNegativeButton("إلغاء") { _, _ -> cancelCreation() }.show()
                    }
                    9 -> chooseDateTime(item, false) { cancelCreation() }
                }
            }.setNegativeButton(if (isCreating) "إلغاء الإنشاء" else "إغلاق") { _, _ -> cancelCreation() }
            .setOnCancelListener { cancelCreation() }.show()
    }

    private fun addCalendarDays(start: Long, days: Long): Long {
        return Calendar.getInstance().apply { timeInMillis = start; add(Calendar.DAY_OF_YEAR, days.toInt()) }.timeInMillis
    }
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
                val proposedEnd = if (isStart) item.end else chosenTime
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

    private fun rounded(color: Int, radius: Int) = GradientDrawable().apply {
        setColor(color); cornerRadius = dp(radius).toFloat()
    }
    private fun matchWrap() = LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT)
    private fun dp(value: Int): Int = (value * resources.displayMetrics.density).toInt()
}
