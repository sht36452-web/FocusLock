package com.focuslock.app

import android.accessibilityservice.AccessibilityService
import android.os.*
import android.view.accessibility.AccessibilityEvent


class FocusAccessibilityService : AccessibilityService() {
    companion object { @Volatile var connected=false; var recheck:(()->Unit)?=null }
    private val s by lazy { Session(this) }
    private val handler=Handler(Looper.getMainLooper())
    private var foreground=""
    private val meter by lazy{SocialMeter(this){pkg->
        if(foreground==pkg){
            foreground=""
            performGlobalAction(GLOBAL_ACTION_HOME)
            if(!Signals.muted(this)){
                val reason=if(Social.inWindow(Social.prefs(this),pkg))"زمان ممنوع این شبکه" else "پایان سهمیه روزانه"
                val detail=Social.apps[pkg].orEmpty()+" • بررسی قانون در بخش شبکه‌ها"
                MotionNotice.play(this,"block",reason,detail)
                Signals.send(this,"block",reason,detail)
            }
        }
    }}
    private val check=Runnable { enforce() }
    private val exams by lazy { CalendarStore(this) }
    private var protectedIds=setOf<String>()
    private val hits=mutableListOf<Long>()
    private var warned=-1800000L
    private var last=-2000L
    private val pulse=object:Runnable {
        override fun run(){
            val was=s.left()>0
            s.schedule()
            val now=System.currentTimeMillis()
            val list=exams.all()
            val ids=list.filter{it.live(now)}.map{it.id}.toSet()
            if(ids!=protectedIds || (!was && s.left()>0)) {
                enforce()
                SessionMonitor.refresh(this@FocusAccessibilityService)
            }
            protectedIds=ids
            val next=list.map{it.from}.filter{it>now}.minOrNull()
            handler.postDelayed(this,((next?: (now+30000))-now).coerceIn(100L,30000L))
        }
    }
    override fun onServiceConnected(){super.onServiceConnected();connected=true;SessionMonitor.link(this,true);SessionMonitor.refresh(this);recheck={handler.removeCallbacks(pulse);handler.post(pulse);enforce()};handler.removeCallbacks(pulse);handler.post(pulse)}
    override fun onAccessibilityEvent(event:AccessibilityEvent?) {
        if(event?.eventType!=AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return
        val pkg=event.packageName?.toString() ?: return
        if(pkg=="com.android.systemui" || pkg=="android"){return}
        foreground=pkg
        s.schedule()
        enforce()
        meter.change(foreground)
    }
    private fun enforce() {
        handler.removeCallbacks(check)
        if(foreground==packageName || foreground.isBlank()) return
        val now=System.currentTimeMillis()
        if(foreground==getSystemService(android.telecom.TelecomManager::class.java)?.defaultDialerPackage)return
        val rules=Exams.blocked(exams.all(),now,foreground)
        val study=rules.singleOrNull()?.let{exams.remaining(it,foreground)}?:0L
        if(study>0)handler.postDelayed(check,minOf(1000L,study))
        if(rules.isNotEmpty() && study==0L){
            val ms=SystemClock.elapsedRealtime()
            if(ms-last<500L){handler.postDelayed(check,501L-(ms-last));return}
            last=ms
            val e=rules.first()
            val key="hits_"+e.id
            exams.prefs.edit().putInt(key,exams.prefs.getInt(key,0)+1).apply()
            hits.removeAll{ms-it>600000L}
            hits.add(ms)
            val repeat=hits.size>=3 && ms-warned>=1800000L
            performGlobalAction(GLOBAL_ACTION_HOME)
            foreground=""
            if(repeat)warned=ms
            Signals.blocked(this)
            return
        }
        if(s.left()==0L || foreground !in s.set("session_blocked")) return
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
        foreground=""
        meter.stop()
        Signals.blocked(this)
    }
    override fun onInterrupt() {}
    private fun disconnect(){
        if(!connected)return
        connected=false
        meter.stop()
        recheck=null
        handler.removeCallbacksAndMessages(null)
        foreground=""
        SessionMonitor.link(this,false)
    }
    override fun onUnbind(intent:android.content.Intent?):Boolean{
        disconnect()
        return super.onUnbind(intent)
    }
    override fun onDestroy(){disconnect();super.onDestroy()}
}
