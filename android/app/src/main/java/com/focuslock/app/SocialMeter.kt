package com.focuslock.app

import android.content.Context
import android.app.KeyguardManager
import android.os.*

class SocialMeter(val c:Context,val block:(String)->Unit){
    private val p=Social.prefs(c)
    private val h=Handler(Looper.getMainLooper())
    private var active=""
    private var started=0L
    private var switched=0L
    private var switches=0
    private var previous=""
    private var window=0L
    private val session=Session(c)
    private fun awake()=c.getSystemService(PowerManager::class.java)?.isInteractive==true &&
        c.getSystemService(KeyguardManager::class.java)?.isKeyguardLocked==false
    private fun count(){
        val now=SystemClock.elapsedRealtime()
        val delta=(now-started).coerceIn(0,6000)
        started=now
        if(active.isEmpty()||!awake())return
        val k=Social.key(active,session.day())
        val ms=p.getLong(k,0)+delta
        p.edit().putLong(k,ms).apply()
    }
    private val tick=object:Runnable{
        override fun run(){
            if(!awake() || active.isEmpty() || !p.getBoolean("meter",false)){stop();return}
            count()
            val k=Social.key(active,session.day())
            val used=p.getLong(k,0)/1000
            val limit=p.getInt("mins_"+active,0)
            if(Social.reached(used,limit) || Social.inWindow(p,active)){
                val pkg=active;stop();block(pkg);return
            }
            if(limit>1 && limit*60-used in 1L..60L && !p.getBoolean("warn_"+k,false)){
                p.edit().putBoolean("warn_"+k,true).apply()
                Signals.send(c,"pass","یک دقیقه تا سقف روزانه","کار ضروری را تمام کن")
            }
            h.postDelayed(this,1000L)
        }
    }
    fun stop(){
        h.removeCallbacks(tick)
        if(active.isNotEmpty())count()
        active=""
    }
    fun change(pkg:String):Boolean{
        if(pkg==active && active.isNotEmpty())return false
        stop()
        if(pkg !in Social.apps || !p.getBoolean("meter",false) || !awake())return false
        val day=session.day()
        if(p.getString("cleaned","")!=day){
            val cutoff=session.day(-29)
            val edit=p.edit()
            p.all.keys.forEach{
                val stamp=it.removePrefix("opens_").removePrefix("warn_").substringBefore("_")
                if(stamp.length==8 && stamp.all{ch->ch.isDigit()} && stamp<cutoff)edit.remove(it)
            }
            edit.putString("cleaned",day).apply()
        }
        val k=Social.key(pkg,day)
        val opens=p.getInt("opens_"+k,0)
        if(Social.denied(c,pkg,session.day())){
            block(pkg);return true
        }
        active=pkg
        started=SystemClock.elapsedRealtime()
        p.edit().putInt("opens_"+k,opens+1).apply()
        if(started-window>120000){window=started;switches=0}
        if(previous!=pkg && started-switched<30000 && previous.isNotEmpty() && ++switches>=5 && p.getBoolean("switch",true)){
            Signals.send(c,"block","جابه‌جایی سریع","یک کار مشخص انتخاب کن")
            switches=0
        }
        previous=pkg;switched=started
        h.postDelayed(tick,1000L)
        return false
    }
}