package com.focuslock.app

import android.app.*
import android.content.*
import android.os.*
import android.graphics.Color

object Signals {
    val channels=linkedMapOf("study" to "شروع و پایان جلسه","break" to "استراحت و بازگشت","pass" to "فرصت درسی","block" to "ورود غیرمجاز","goal" to "پیشرفت و هدف")
    fun prefs(c:Context)=c.getSharedPreferences("signals73",0)
    fun setup(c:Context){
        val nm=c.getSystemService(NotificationManager::class.java)!!
        nm.createNotificationChannels(channels.map{(key,name)->NotificationChannel("fx_"+key,name,NotificationManager.IMPORTANCE_HIGH)})
    }
    fun muted(c:Context):Boolean{
        val now=System.currentTimeMillis()
        return CalendarStore(c).all().any{!it.id.startsWith("test") && now>=it.at && now<it.end}
    }
    fun send(c:Context,key:String,title:String,text:String,force:Boolean=false):Boolean{
        val p=prefs(c)
        val now=System.currentTimeMillis()
        if(!force && (!p.getBoolean(key,true)||muted(c)))return false
        if(!force && key=="block" && (now-p.getLong("blockedAt",0)) in 0L..59999L)return false
        val nm=c.getSystemService(NotificationManager::class.java)!!
        if(key!="block"||force)MotionNotice.play(c,key,title,text)
        val id="fx_"+key
        val status=runCatching{
            if(nm.getNotificationChannel(id)==null)setup(c)
            if(!nm.areNotificationsEnabled()||nm.getNotificationChannel(id)?.importance==NotificationManager.IMPORTANCE_NONE)return@runCatching "مسیر اعلان خاموش است"
            val open=PendingIntent.getActivity(c,737,Intent(c,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),PendingIntent.FLAG_IMMUTABLE)
            val b=Notification.Builder(c,id).setSmallIcon(R.drawable.mark).setContentTitle(title)
                .setContentText(text).setColor(if(key=="block") Color.rgb(246,131,84) else Color.rgb(22,169,143))
                .setStyle(Notification.BigTextStyle().bigText(text)).setContentIntent(open)
                .setVisibility(Notification.VISIBILITY_SECRET).setAutoCancel(true)
            MotionNotice.decorate(c,key,title,text,b)
            b.setTimeoutAfter(if(key=="block")60000L else 1800000L)
            nm.notify(800+channels.keys.indexOf(key),b.build())
            "ارسال به اندروید"
        }.getOrDefault("خطای ارسال")
        val item=java.text.SimpleDateFormat("HH:mm",java.util.Locale.getDefault()).format(java.util.Date(now))+"  •  "+title+"  •  "+status
        val log=history(c)
        val edit=p.edit().putLong("logAt",now).putString("log",(listOf(item)+log).take(16).joinToString("\n"))
        if(key=="block"&&!force)edit.putLong("blockedAt",now)
        edit.apply()
        return status=="ارسال به اندروید"
    }
    fun history(c:Context):List<String>{
        val p=prefs(c)
        if(p.getBoolean("expire",true)&&System.currentTimeMillis()-p.getLong("logAt",0)>86400000L){
            p.edit().remove("log").apply()
            return emptyList()
        }
        return p.getString("log","").orEmpty().lines().filter{it.isNotBlank()}
    }
    fun blocked(c:Context){
        if(muted(c))return
        val p=prefs(c)
        val n=p.getInt("count",0)+1
        p.edit().putInt("count",n).apply()
        val message=listOf("برگردیم به درس","فقط یک تمرین دیگر","این یکی برای بعد","هدف امروزت یادت هست؟")[(n-1)%4]
        val shown=MotionNotice.play(c,"block",message,"زمان تمرکز   •   تلاش "+n)
        val posted=send(c,"block","تلاش ورود • زمان تمرکز",message+"  |  جزوه‌ها در بخش منابع")
        if(!shown && !posted)android.widget.Toast.makeText(c,message,android.widget.Toast.LENGTH_SHORT).show()
    }
    fun watch(c:Context,s:Session,normal:Long){
        val p=prefs(c)
        val now=System.currentTimeMillis()
        val db=CalendarStore(c)
        val examPkg=db.prefs.getString("studyApp","").orEmpty()
        val examPass=db.all().firstOrNull{it.id==db.prefs.getString("examPass","")}?.let{db.remaining(it,examPkg)}?:0L
        listOf("regular" to (if(normal>0)s.passLeft() else 0L),"exam" to examPass).forEach{(kind,left)->
            val old=p.getLong(kind,0)
            if(old>30000 && left in 1..30000)send(c,"pass","۳۰ ثانیه تا بسته شدن","نکته آخر را ذخیره کن")
            if(old>0 && left==0L)send(c,"pass","فرصت درسی تمام شد","وقت برگشت به مطالعه است")
            if(old!=left)p.edit().putLong(kind,left).apply()
        }
        if(normal<=0)return
        val total=s.num("length")
        val elapsed=(total-normal).coerceAtLeast(0)
        val pause=s.opt("work")>0 && Plan.pause(elapsed,s.opt("work"),s.opt("rest",5))
        if(pause!=p.getBoolean("pause",false)){
            p.edit().putBoolean("pause",pause).apply()
            if(pause)send(c,"break","وقت استراحت","چند دقیقه از صفحه فاصله بگیر. قفل ادامه دارد.")
            else send(c,"break","دور بعد شروع شد","با یک سؤال کوتاه شروع کن")
        }
        if(total>=600000 && elapsed>=total/2 && !p.getBoolean("half",false)){
            p.edit().putBoolean("half",true).apply()
            if(!pause)send(c,"goal","نیمه راه رسیدی","نصف زمان برنامه‌ریزی‌شده گذشته است")
        }
    }
}