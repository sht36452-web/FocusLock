package com.focuslock.app

import android.app.*
import android.content.*
import org.json.*

class ExamAlarm:BroadcastReceiver(){
    override fun onReceive(c:Context,i:Intent){
        val x=CalendarStore(c)
        FocusWidget.refresh(c)
        x.sync(i.action=="com.focuslock.app.EXAM")
        FocusAccessibilityService.recheck?.invoke()
        SessionMonitor.refresh(c)
    }
}
class CalendarStore(val c:Context){
    val prefs=c.getSharedPreferences("exams4",0)
    val nm=c.getSystemService(NotificationManager::class.java)!!
    private val channel="exam4"
    fun all()=records().filterNot{it.paused}
    fun records():List<Exam>{
        val raw=prefs.getString("list","[]")!!
        if(cacheKey==raw)return cached
        val a=JSONArray(raw)
        cached=(0 until a.length()).map{
            val j=a.getJSONObject(it)
            Exam(j.getString("id"),j.getString("n"),j.getLong("a"),j.getInt("d"),j.getInt("h"),j.getInt("t"),j.getString("p").split(",").filter{it.isNotEmpty()}.toSet(),
                j.optString("alerts","1440,120,30").split(",").mapNotNull{it.toIntOrNull()}.toSet(),j.optBoolean("paused",false))
        }.sortedBy{it.at}
        cacheKey=raw
        return cached
    }
    companion object {private var cacheKey="";private var cached=listOf<Exam>()}
    fun remaining(e:Exam,pkg:String):Long{
        if(prefs.getString("examPass","")!=e.id || prefs.getString("studyApp","")!=pkg)return 0
        val now=System.currentTimeMillis()
        val up=android.os.SystemClock.elapsedRealtime()
        if(up<prefs.getLong("uptime",0) || prefs.getInt("boot",-2)!=android.provider.Settings.Global.getInt(c.contentResolver,"boot_count",-1))return 0
        return minOf(e.at-now,prefs.getLong("until",0)-now,prefs.getLong("deadline",0)-up).coerceAtLeast(0)
    }
    fun closePass(){
        prefs.edit().remove("examPass").remove("studyApp").apply()
        FocusAccessibilityService.recheck?.invoke()
    }
    fun grant(e:Exam,pkg:String,minutes:Int):Boolean{
        val now=System.currentTimeMillis()
        val count=prefs.getInt("used"+e.id,0)
        val end=Exams.permitEnd(e,now,count,minutes)?:return false
        if(Exams.blocked(all(),now,pkg)!=listOf(e))return false
        val up=android.os.SystemClock.elapsedRealtime()
        prefs.edit().putString("examPass",e.id).putString("studyApp",pkg)
            .putLong("uptime",up).putLong("until",end).putLong("deadline",up+(end-now))
            .putInt("boot",android.provider.Settings.Global.getInt(c.contentResolver,"boot_count",-1))
            .putInt("used"+e.id,count+1).apply()
        Signals.prefs(c).edit().putLong("exam",end-now).apply()
        Signals.send(c,"pass","مجوز مطالعه امتحان","حداکثر "+minutes+" دقیقه، تا پیش از آزمون")
        SessionMonitor.refresh(c)
        return true
    }
    fun remove(e:Exam){
        val edit=prefs.edit()
        prefs.all.keys.filter{it.contains(e.id)}.forEach{edit.remove(it)}
        edit.apply()
        if(prefs.getString("examPass","")==e.id)closePass()
        save(records().filterNot{it.id==e.id})
    }
    fun save(items:List<Exam>){
        val a=JSONArray()
        items.forEach{a.put(JSONObject().put("id",it.id).put("n",it.name).put("a",it.at).put("d",it.duration)
            .put("h",it.before).put("t",it.trip).put("alerts",it.alerts.joinToString(",")).put("paused",it.paused).put("p",it.apps.joinToString(",")))}
        prefs.edit().putString("list",a.toString()).apply()
        nm.cancel(412)
        sync(false)
        FocusWidget.refresh(c)
        SessionMonitor.refresh(c)
        FocusAccessibilityService.recheck?.invoke()
    }
    fun ready()=nm.areNotificationsEnabled() && nm.getNotificationChannel(channel)?.importance!=NotificationManager.IMPORTANCE_NONE
    fun alert(text:String):Boolean{
        if(!ready())return false
        val open=PendingIntent.getActivity(c,0,Intent(c,MainActivity::class.java),PendingIntent.FLAG_IMMUTABLE)
        return runCatching{
            MotionNotice.play(c,"study","یادآور امتحان","برای جزئیات اعلان را باز کن")
            val b=Notification.Builder(c,channel).setSmallIcon(R.drawable.mark)
                .setContentTitle("FocusLock • امتحان").setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true)
            MotionNotice.decorate(c,"study","یادآور امتحان",text,b)
            nm.notify(412,b.build())
        }.isSuccess
    }
    fun sync(deliver:Boolean){
        nm.createNotificationChannel(NotificationChannel(channel,"یادآور امتحان",NotificationManager.IMPORTANCE_HIGH))
        val now=System.currentTimeMillis()
        val all=all()
        val old=prefs.getLong("next",0)
        if(deliver && old>0 && old<=now && all.none{now>=it.at && now<it.end}){
            val lines=all.filter{now<it.at}.mapNotNull{e->
                e.reminders().filterKeys{it in old..now}.maxByOrNull{it.key}?.let{e.name+" • "+it.value.joinToString("، ")}
            }
            if(lines.isNotEmpty())alert((if(prefs.getBoolean("privateAlerts",false))"زمان بررسی برنامه امتحان" else lines.joinToString("\n"))+if(FocusAccessibilityService.connected)"" else "\nسرویس تمرکز قطع است")
        }
        val am=c.getSystemService(AlarmManager::class.java)!!
        val pi=PendingIntent.getBroadcast(c,41,Intent(c,ExamAlarm::class.java).setAction("com.focuslock.app.EXAM"),PendingIntent.FLAG_IMMUTABLE)
        val next=Exams.next(all,now)
        am.cancel(pi)
        prefs.edit().putLong("next",next?:0L).apply()
        if(next!=null)am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next,pi)
    }
}