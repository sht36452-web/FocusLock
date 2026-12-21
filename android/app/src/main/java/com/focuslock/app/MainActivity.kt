package com.focuslock.app

import android.accessibilityservice.AccessibilityServiceInfo
import android.app.Activity
import android.app.AlertDialog
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.provider.Settings
import android.view.accessibility.AccessibilityManager
import android.widget.*
import java.util.concurrent.TimeUnit

class MainActivity : Activity() {
    private val prefs by lazy {
        getSharedPreferences(FocusAccessibilityService.PREFS, MODE_PRIVATE)
    }
    private val chosen = linkedSetOf<String>()
    private val apps = mutableListOf<Pair<String, String>>()
    private lateinit var hours: EditText
    private lateinit var appList: LinearLayout
    private lateinit var status: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        chosen.addAll(prefs.getStringSet(FocusAccessibilityService.BLOCKED, emptySet()) ?: emptySet())

        val root = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(20, 20, 20, 20)
            setBackgroundColor(Color.rgb(16, 24, 32))
        }
        val scroll = ScrollView(this)
        val body = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        scroll.addView(body)
        root.addView(scroll, LinearLayout.LayoutParams(-1, 0, 1f))

        body.addView(label("FOCUSLOCK", 28f))
        body.addView(label("تمرکزت را پس بگیر.", 18f))
        status = label("", 16f)
        body.addView(status)
        body.addView(label("مدت تمرکز (ساعت)"))
        hours = EditText(this).apply {
            setText(prefs.getInt(FocusAccessibilityService.HOURS, 4).toString())
            inputType = 2
            setTextColor(Color.WHITE)
        }
        body.addView(hours)
        body.addView(button("ذخیره تنظیمات") { saveSettings() })
        body.addView(label("برنامه‌های مزاحم را انتخاب کن", 20f))
        appList = LinearLayout(this).apply { orientation = LinearLayout.VERTICAL }
        body.addView(appList)
        loadApps()

        body.addView(label("دسترسی درسی تلگرام", 20f))
        body.addView(label("تلگرام را در فهرست بالا انتخاب کن؛ در جلسه تمرکز با این دکمه‌ها موقتاً آزاد می‌شود."))
        val row = LinearLayout(this).apply { orientation = LinearLayout.HORIZONTAL }
        listOf(5, 10, 15).forEach { mins ->
            row.addView(button("$mins دقیقه") { grantTelegram(mins) },
                LinearLayout.LayoutParams(0, 55, 1f))
        }
        body.addView(row)
        body.addView(button("فعال‌سازی حالت تمرکز") { startFocus() })
        body.addView(button("پایان جلسه") { stopFocus() })
        body.addView(button("تنظیم مجوز دسترس‌پذیری") {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        })
        body.addView(label("محدودیت: این نسخه قفل غیرقابل‌شکست نیست؛ غیرفعال‌کردن Accessibility یا حذف برنامه می‌تواند آن را دور بزند.", 12f))
        setContentView(root)
        refreshStatus()
    }

    private fun label(value: String, size: Float = 16f) = TextView(this).apply {
        text = value
        textSize = size
        setTextColor(Color.WHITE)
        setPadding(0, 10, 0, 10)
    }

    private fun button(value: String, action: () -> Unit) = Button(this).apply {
        text = value
        isAllCaps = false
        setOnClickListener { action() }
    }

    private fun loadApps() {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)
        packageManager.queryIntentActivities(intent, 0)
            .mapNotNull { info ->
                val pkg = info.activityInfo.packageName
                if (pkg == packageName) null
                else pkg to (info.loadLabel(packageManager)?.toString() ?: pkg)
            }
            .distinctBy { it.first }
            .sortedBy { it.second.lowercase() }
            .forEach { (pkg, name) ->
                apps.add(pkg to name)
                appList.addView(CheckBox(this).apply {
                    text = name
                    isChecked = pkg in chosen
                    setTextColor(Color.WHITE)
                    setOnCheckedChangeListener { _, checked ->
                        if (checked) chosen.add(pkg) else chosen.remove(pkg)
                    }
                })
            }
    }

    private fun saveSettings() {
        val value = hours.text.toString().toIntOrNull()?.coerceIn(1, 168) ?: 4
        prefs.edit()
            .putStringSet(FocusAccessibilityService.BLOCKED, chosen.toSet())
            .putInt(FocusAccessibilityService.HOURS, value)
            .apply()
        Toast.makeText(this, "تنظیمات ذخیره شد", Toast.LENGTH_SHORT).show()
    }

    private fun accessibilityEnabled(): Boolean {
        val manager = getSystemService(ACCESSIBILITY_SERVICE) as AccessibilityManager
        return manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
            .any { it.resolveInfo.serviceInfo.packageName == packageName }
    }

    private fun startFocus() {
        if (prefs.getBoolean(FocusAccessibilityService.ACTIVE, false) && prefs.getLong(FocusAccessibilityService.END, 0) > System.currentTimeMillis()) return
        saveSettings()
        if (!accessibilityEnabled()) {
            AlertDialog.Builder(this)
                .setMessage("ابتدا سرویس دسترس‌پذیری FocusLock را فعال کن.")
                .setPositiveButton("تنظیمات") { _, _ ->
                    startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
                }
                .setNegativeButton("بعداً", null)
                .show()
            return
        }
        val duration = prefs.getInt(FocusAccessibilityService.HOURS, 4)
        prefs.edit()
            .putStringSet(FocusAccessibilityService.SESSION_BLOCKED, chosen.toSet())
            .remove(FocusAccessibilityService.TG_END)
            .remove(FocusAccessibilityService.TG_PACKAGE)
            .putBoolean(FocusAccessibilityService.ACTIVE, true)
            .putLong(FocusAccessibilityService.END,
                System.currentTimeMillis() + TimeUnit.HOURS.toMillis(duration.toLong()))
            .apply()
        refreshStatus()
    }

    private fun stopFocus() {
        if (prefs.getBoolean(FocusAccessibilityService.ACTIVE, false) && System.currentTimeMillis() < prefs.getLong(FocusAccessibilityService.END, 0)) {
            Toast.makeText(this, "جلسه تا پایان زمان ادامه دارد", Toast.LENGTH_SHORT).show()
            return
        }
        AlertDialog.Builder(this)
            .setMessage("جلسه تمرکز متوقف شود؟")
            .setPositiveButton("پایان") { _, _ ->
                prefs.edit()
                    .putBoolean(FocusAccessibilityService.ACTIVE, false)
                    .remove(FocusAccessibilityService.TG_END)
                    .apply()
                refreshStatus()
            }
            .setNegativeButton("ادامه", null)
            .show()
    }

    private fun grantTelegram(minutes: Int) {
        val pkg = apps.firstOrNull { it.first in setOf("org.telegram.messenger", "org.telegram.messenger.web") }?.first
        if (pkg == null) {
            Toast.makeText(this, "تلگرام پیدا نشد", Toast.LENGTH_SHORT).show()
            return
        }
        if (!prefs.getBoolean(FocusAccessibilityService.ACTIVE, false)) {
            Toast.makeText(this, "ابتدا تمرکز را فعال کن", Toast.LENGTH_SHORT).show()
            return
        }
        val now = System.currentTimeMillis()
        val end = prefs.getLong(FocusAccessibilityService.END, 0)
        if (now >= end || pkg !in (prefs.getStringSet(FocusAccessibilityService.SESSION_BLOCKED, emptySet()) ?: emptySet())) {
            Toast.makeText(this, "تلگرام در فهرست مسدودسازی جلسه نیست", Toast.LENGTH_SHORT).show()
            return
        }
        if (now < prefs.getLong(FocusAccessibilityService.TG_END, 0)) return
        prefs.edit().putString(FocusAccessibilityService.TG_PACKAGE, pkg)
            .putLong(FocusAccessibilityService.TG_END, minOf(end, now + TimeUnit.MINUTES.toMillis(minutes.toLong()))).apply()
        packageManager.getLaunchIntentForPackage(pkg)?.let { startActivity(it) }
    }

    private fun refreshStatus() {
        val active = prefs.getBoolean(FocusAccessibilityService.ACTIVE, false)
        val endTime = prefs.getLong(FocusAccessibilityService.END, 0L)
        status.text = if (active && endTime > System.currentTimeMillis()) {
            "حالت تمرکز فعال است؛ ${(endTime - System.currentTimeMillis()) / 60000} دقیقه باقی‌مانده"
        } else "حالت تمرکز غیرفعال است"
    }
}

