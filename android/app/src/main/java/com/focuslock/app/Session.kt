package com.focuslock.app

import android.content.Context
import android.os.SystemClock
import android.provider.Settings
import java.text.SimpleDateFormat
import java.util.*

class Session(val ctx: Context) {
    val p = ctx.getSharedPreferences("focuslock_prefs", Context.MODE_PRIVATE)
    private val boot = Settings.Global.getInt(ctx.contentResolver, "boot_count", -1)
    fun num(k:String) = p.getLong(k,0L)
    fun str(k:String) = p.getString(k,"").orEmpty()
    fun set(k:String) = p.getStringSet(k, emptySet()).orEmpty().toSet()
    fun now():Long {
        val wall = System.currentTimeMillis()
        if (!p.getBoolean("active",false)) return wall
        val tick = SystemClock.elapsedRealtime()
        if (boot >= 0 && p.getInt("boot",-2) == boot)
            return num("wall") + tick - num("tick")
        p.edit().putInt("boot",boot).putLong("wall",wall).putLong("tick",tick).apply()
        return wall
    }
    fun day(offset:Int=0):String {
        val c=Calendar.getInstance()
        c.add(Calendar.DATE,offset)
        return SimpleDateFormat("yyyyMMdd",Locale.US).format(c.time)
    }
    fun left():Long {
        if (!p.getBoolean("active",false)) return 0L
        val remaining=num("end")-now()
        if (remaining>0) return remaining
        val k="done"+day()
        val earned=Plan.study(num("length"),opt("work"),opt("rest",5))
        p.edit().putBoolean("active",false).putLong(k,num(k)+earned)
            .putLong("total",num("total")+earned).putLong("count",num("count")+1).remove("pass").remove("until").apply()
        FocusWidget.refresh(ctx)
        if(-remaining<120000L){
            Signals.send(ctx,"study","جلسه کامل شد","زمان مطالعه ثبت‌شده • "+earned/60000+" دقیقه")
            val target=opt("target",120)*60000L
            if(num(k)>=target && num(k)-earned<target)Signals.send(ctx,"goal","هدف امروز کامل شد","به زمان مطالعه روزانه‌ات رسیدی")
        }
        return 0L
    }
    fun start(minutes:Int,goal:String,blocked:Set<String>,limit:Int,scheduled:Boolean=false,keepList:Boolean=false) {
        if(left()>0 || blocked.isEmpty()) return
        val wall=System.currentTimeMillis()
        val length=minutes*Rules.MIN
        p.edit().putLong("wall",wall).putLong("tick",SystemClock.elapsedRealtime())
            .putInt("boot",boot).putLong("length",length).putLong("end",wall+length)
            .remove("exit").remove("pinWait").putBoolean("active",true).putString("goal",goal).putInt("limit",limit)
            .putStringSet("blocked",if(scheduled||keepList)set("blocked") else blocked.toSet()).putStringSet("session_blocked",blocked.toSet())
            .remove("pass").remove("until").putLong("tries",0).apply()
        Signals.prefs(ctx).edit().putBoolean("pause",false).putBoolean("half",false).remove("blockedAt").remove("regular").apply()
        Signals.send(ctx,"study",if(scheduled)"جلسه هفتگی شروع شد" else "شروع تمرکز","مدت جلسه • "+minutes+" دقیقه")
        FocusWidget.refresh(ctx)
        SessionMonitor.refresh(ctx)
    }
    fun waitTime()=(Rules.next(num("older"),num("reserved"))-now()).coerceAtLeast(0L)
    fun grant(pkg:String):Boolean {
        if(opt("closed")==1 || left()==0L || pkg !in set("session_blocked") || waitTime()>0) return false
        val t=now()
        val end=minOf(num("end"),t+p.getInt("limit",5)*Rules.MIN)
        p.edit().putLong("older",num("latest")).putLong("latest",t)
            .putLong("reserved",end).putLong("until",end).putString("pass",pkg)
            .putLong("passes",num("passes")+1).apply()
        Signals.prefs(ctx).edit().putLong("regular",end-t).apply()
        Signals.send(ctx,"pass","فرصت درسی شروع شد","زمان باقی‌مانده • "+((end-t+59999)/60000)+" دقیقه")
        FocusWidget.refresh(ctx)
        SessionMonitor.refresh(ctx)
        return true
    }
    fun passLeft()=(num("until")-now()).coerceAtLeast(0L)

    fun opt(key:String,default:Int=0)=p.getInt(key,default)
    fun schedule(){
        if(opt("auto")==0 || left()>0 || str("ran")==day())return
        val c=Calendar.getInstance()
        if(c.get(Calendar.DAY_OF_WEEK).toString() !in set("days"))return
        val minute=c.get(Calendar.HOUR_OF_DAY)*60+c.get(Calendar.MINUTE)
        val at=opt("at",480)
        val duration=opt("duration",50)
        if(!Plan.due(minute,at,duration))return
        val targets=set("scheduledApps")
        if(targets.isEmpty())return
        p.edit().putString("ran",day()).apply()
        start(duration-(minute-at),"مطالعهٔ برنامه‌ریزی‌شده",targets,opt("scheduledLimit",5),true)
    }
    fun cancel(){
        p.edit().putBoolean("active",false).remove("pass").remove("until").remove("exit")
            .putLong("cancelled",num("cancelled")+1).apply()
        FocusWidget.refresh(ctx)
        SessionMonitor.refresh(ctx)
    }
}
