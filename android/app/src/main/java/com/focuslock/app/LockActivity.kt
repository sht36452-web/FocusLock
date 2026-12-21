package com.focuslock.app

import android.app.Activity
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.TextView

class LockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val prefs = getSharedPreferences(FocusAccessibilityService.PREFS, MODE_PRIVATE)
        val minutes = ((prefs.getLong(FocusAccessibilityService.END, 0L) -
            System.currentTimeMillis()).coerceAtLeast(0L) / 60000L)

        setContentView(TextView(this).apply {
            text = "FOCUSLOCK\n\nالان وقت تمرکز است.\n\nزمان باقی‌مانده: $minutes دقیقه\n\nبرای دسترسی درسی به تلگرام از Study Access استفاده کن."
            textSize = 22f
            gravity = Gravity.CENTER
            setTextColor(Color.WHITE)
            setPadding(32, 32, 32, 32)
            setBackgroundColor(Color.rgb(16, 24, 32))
        })
    }
}
