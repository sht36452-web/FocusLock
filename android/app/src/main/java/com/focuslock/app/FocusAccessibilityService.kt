package com.focuslock.app

import android.accessibilityservice.AccessibilityService
import android.os.*
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast

class FocusAccessibilityService : AccessibilityService() {
    companion object { @Volatile var connected=false }
    private val s by lazy { Session(this) }
    private val handler=Handler(Looper.getMainLooper())
    private var foreground=""
    private val check=Runnable { enforce() }
    private var last=-2000L
    private val pulse=object:Runnable {
        override fun run(){
            val was=s.left()>0
            s.schedule()
            if(!was && s.left()>0) enforce()
            handler.postDelayed(this,30000L)
        }
    }
    override fun onServiceConnected(){super.onServiceConnected();connected=true;handler.removeCallbacks(pulse);handler.post(pulse)}
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg=event.packageName?.toString() ?: return
        if(pkg=="com.android.systemui" || pkg=="android") return
        foreground=pkg
        s.schedule()
        enforce()
    }
    private fun enforce() {
        handler.removeCallbacks(check)
        if(s.left()==0L || foreground==packageName || foreground !in s.set("session_blocked")) return
        if(Rules.allowed(foreground,s.str("pass"),s.now(),s.num("until"),s.num("end"))) {
            handler.postDelayed(check,s.passLeft().coerceIn(1L,1000L))
            return
        }
        val tick=SystemClock.elapsedRealtime()
        if(tick-last<500L) {
            handler.postDelayed(check,501L-(tick-last))
            return
        }
        last=tick
        s.p.edit().putLong("attempts",s.num("attempts")+1).putLong("tries",s.num("tries")+1).apply()
        performGlobalAction(GLOBAL_ACTION_HOME)
        Toast.makeText(this,"زمان تمرکز است • برای جزوه از FocusLock دسترسی بگیر",Toast.LENGTH_SHORT).show()
    }
    override fun onInterrupt() {}
    override fun onDestroy() { connected=false; handler.removeCallbacksAndMessages(null); super.onDestroy() }
}
