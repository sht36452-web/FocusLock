package com.focuslock.app

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.accessibility.AccessibilityEvent

class FocusAccessibilityService : AccessibilityService() {
    companion object {
        const val PREFS = "focuslock_prefs"
        const val BLOCKED = "blocked"
        const val ACTIVE = "active"
        const val END = "end"
        const val HOURS = "hours"
        const val TG_END = "telegram_end"
        const val SESSION_BLOCKED = "session_blocked"
        const val TG_PACKAGE = "telegram_package"
    }

    private val handler = Handler(Looper.getMainLooper())
    private var foreground: String? = null
    private var lastLocked = 0L
    private val recheck = Runnable { enforce() }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        if (event?.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg = event.packageName?.toString() ?: return
        if (pkg == "com.android.systemui") return
        foreground = pkg
        enforce()
    }

    private fun enforce() {
        handler.removeCallbacks(recheck)
        val prefs = getSharedPreferences(PREFS, MODE_PRIVATE)
        val now = System.currentTimeMillis()
        if (!prefs.getBoolean(ACTIVE, false)) return
        val end = prefs.getLong(END, 0)
        if (now >= end) {
            prefs.edit().putBoolean(ACTIVE, false).remove(TG_END).apply()
            return
        }
        val pkg = foreground ?: return
        if (pkg == packageName || pkg !in (prefs.getStringSet(SESSION_BLOCKED, emptySet()) ?: emptySet())) return
        val accessEnd = prefs.getLong(TG_END, 0)
        if (pkg == prefs.getString(TG_PACKAGE, null) && now < accessEnd) {
            handler.postDelayed(recheck, (minOf(accessEnd, end) - now).coerceAtLeast(1))
            return
        }
        if (now - lastLocked < 500) return
        lastLocked = now
        try {
            startActivity(Intent(this, LockActivity::class.java).addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP))
        } catch (_: Exception) {
            performGlobalAction(GLOBAL_ACTION_HOME)
        }
    }

    override fun onInterrupt() = Unit
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }
}
