package com.focuslock.app

import android.accessibilityservice.AccessibilityService
import android.view.accessibility.*
import android.os.*

class SocialFilter:AccessibilityService(){
    companion object{@Volatile var connected=false}
    private val h=Handler(Looper.getMainLooper())
    private val prefs by lazy{Social.prefs(this)}
    private var seen=""
    private var last=-2000L
    private var scrolling=0
    private var first=0L
    private var warning=-90000L
    private val scan=Runnable{inspect()}
    override fun onServiceConnected(){super.onServiceConnected();connected=true}
    override fun onAccessibilityEvent(e:AccessibilityEvent?){
        val pkg=e?.packageName?.toString()?:return
        if(pkg!=Social.IG && pkg!=Social.YT)return
        if(seen!=pkg){scrolling=0;seen=pkg}
        if(!prefs.getBoolean("filter",false))return
        if(!waiting) {
            waiting=true
            h.postDelayed(scan,180)
        }
        if(e?.eventType==AccessibilityEvent.TYPE_VIEW_SCROLLED && prefs.getBoolean("scroll",false)){
            val now=SystemClock.elapsedRealtime()
            if(now-first>60000L){scrolling=0;first=now}
            if(++scrolling>=24 && now-warning>90000L && applies()){
                warning=now;scrolling=0
                Signals.send(this,"block","اسکرول زیاد","هنوز دنبال جزوه‌ای؟ یک لحظه مکث کن.")
            }
        }
    }
    private var waiting=false
    private fun applies()=prefs.getBoolean("always",false)||SessionMonitor.remaining(this)>0
    private fun inspect(){
        waiting=false
        if(!prefs.getBoolean("filter",false)||!applies())return
        val tick=SystemClock.elapsedRealtime()
        if(tick-last<1200L)return
        val root=runCatching{rootInActiveWindow}.getOrNull()?:return
        var match:String?=null
        val queue=java.util.ArrayDeque<AccessibilityNodeInfo>()
        queue.add(root)
        try{
            if(root.packageName?.toString()!=seen)return
            var remaining=210
            while(queue.isNotEmpty() && remaining-->0){
                val node=queue.removeFirst()
                try{
                    if(node!==root && !node.isVisibleToUser)continue
                    val key=Social.section(seen,node.viewIdResourceName.orEmpty(),node.isSelected)
                    if(key!=null && prefs.getBoolean(key,key=="reels"||key=="shorts")){
                        match=key;break
                    }
                    if(!node.isEditable && !node.isPassword && node.viewIdResourceName?.contains("direct_thread")!=true){
                        for(i in 0 until minOf(node.childCount,36)){
                            if(queue.size>=210)break
                            node.getChild(i)?.let{queue.addLast(it)}
                        }
                    }
                }finally{node.recycle()}
            }
        }catch(_:RuntimeException){return}
        finally{while(queue.isNotEmpty())queue.removeFirst().recycle()}
        val key=match?:return
        last=tick
        val count=prefs.getInt("hits_"+key,0)+1
        prefs.edit().putInt("hits_"+key,count).putLong("lastHit",System.currentTimeMillis()).putString("lastSection",key).apply()
        val home=prefs.getBoolean("home",false)||key.endsWith("Home")
        if(home||!performGlobalAction(GLOBAL_ACTION_BACK))performGlobalAction(GLOBAL_ACTION_HOME)
        if(!Signals.muted(this)){
            val name=Social.sections[key].orEmpty()
            MotionNotice.play(this,"block",name+" محدود است","برگردیم به درس • "+count)
            Signals.send(this,"block","محدودیت "+name,"از مسیر منابع به درس برگرد")
        }
    }
    override fun onInterrupt(){h.removeCallbacks(scan);waiting=false}
    override fun onUnbind(i:android.content.Intent?):Boolean{connected=false;onInterrupt();return super.onUnbind(i)}
    override fun onDestroy(){connected=false;onInterrupt();super.onDestroy()}
}