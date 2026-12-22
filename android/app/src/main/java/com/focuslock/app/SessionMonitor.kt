package com.focuslock.app

import android.app.*
import android.content.*
import android.os.*
import android.provider.Settings

class SessionMonitor:Service(){
    companion object {
        const val CHANNEL="focus_status"
        const val ID=726
        private var instance:SessionMonitor?=null
        private var pending=false
        fun running()=instance!=null
        fun prefs(c:Context)=c.getSharedPreferences("monitor72",0)
        fun configured(c:Context)=Settings.Secure.getString(c.contentResolver,Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
            .orEmpty().split(':').any{ComponentName.unflattenFromString(it)==ComponentName(c,FocusAccessibilityService::class.java)}
        fun remaining(c:Context):Long{
            val now=System.currentTimeMillis()
            val normal=Session(c).left()
            val exam=CalendarStore(c).all().filter{it.live(now)}.maxOfOrNull{it.end-now}?:0L
            return maxOf(normal,exam)
        }
        fun refresh(c:Context){
            instance?.let{it.update();return}
            if(pending || !prefs(c).getBoolean("monitor",true) || remaining(c)<=0L)return
            pending=true
            try{c.startForegroundService(Intent(c,SessionMonitor::class.java))}
            catch(e:RuntimeException){pending=false;failed(c)}
        }
        private fun failed(c:Context){
            prefs(c).edit().putLong("failed",System.currentTimeMillis()).apply()
            CalendarStore(c).alert("اعلان زنده اجرا نشد. برای بررسی، برنامه را باز کن.")
        }
        fun link(c:Context,online:Boolean){
            val p=prefs(c)
            val now=System.currentTimeMillis()
            val edit=p.edit()
            if(online)edit.putLong("connected",now)
            else edit.putLong("lost",now)
            edit.apply()
            instance?.update()
        }
    }
    private val handler=Handler(Looper.getMainLooper())
    private val tick=Runnable{update()}
    private var current=""
    private var previousEnd=0L
    private var started=false
    private var gap=false
    private var shownProgress=-1
    override fun onBind(i:Intent):IBinder?=null
    override fun onCreate(){
        super.onCreate()
        pending=false
        instance=this
        getSystemService(NotificationManager::class.java)!!.createNotificationChannel(
            NotificationChannel(CHANNEL,"وضعیت زنده تمرکز",NotificationManager.IMPORTANCE_LOW).apply{setShowBadge(false)})
    }
    override fun onStartCommand(intent:Intent?,flags:Int,id:Int):Int{
        update()
        return if(started)START_STICKY else START_NOT_STICKY
    }
    private fun update(){
        handler.removeCallbacks(tick)
        val left=remaining(this)
        val session=Session(this)
        Signals.watch(this,session,session.left())
        if(left<=0 || !prefs(this).getBoolean("monitor",true)){
            Capsule.clearLive()
            started=false
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return
        }
        val now=System.currentTimeMillis()
        val online=FocusAccessibilityService.connected && configured(this)
        Capsule.live(this,left,online)
        val title=when{
            online->"تمرکز • سرویس متصل است"
            configured(this)->"اتصال قطع است • بررسی دسترس‌پذیری"
            else->"دسترس‌پذیری خاموش است"
        }
        val open=PendingIntent.getActivity(this,72,Intent(this,MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP),PendingIntent.FLAG_IMMUTABLE)
        val settings=PendingIntent.getActivity(this,73,Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),PendingIntent.FLAG_IMMUTABLE)
        val end=now+left
        val progress=if(session.left()>0)((session.num("length")-session.left())*100/session.num("length").coerceAtLeast(1)).toInt().coerceIn(0,100) else -1
        if(!started || progress!=shownProgress || title!=current || kotlin.math.abs(end-previousEnd)>1500){
            val b=Notification.Builder(this,CHANNEL).setSmallIcon(R.drawable.mark).setContentTitle(title)
                .setContentText(if(online)"زمان تا پایان بازه فعال • باز کردن برنامه" else "تایمر ادامه دارد اما قفل قابل اتکا نیست")
                .setOngoing(true).setOnlyAlertOnce(true).setVisibility(Notification.VISIBILITY_PRIVATE)
                .setWhen(end).setUsesChronometer(true).setChronometerCountDown(true).setContentIntent(open)
            if(progress>=0)b.setProgress(100,progress,false)
            b.addAction(MotionNotice.action(this,"sources","جزوه‌ها"))
            b.addAction(MotionNotice.action(this,"later","برای بعد"))
            if(!online)b.addAction(Notification.Action.Builder(null as android.graphics.drawable.Icon?,"تنظیمات",settings).build())
            try{startForeground(ID,b.build())}catch(e:RuntimeException){
                failed(this);started=false;stopSelf();return
            }
            started=true;shownProgress=progress;current=title;previousEnd=end
            prefs(this).edit().remove("failed").apply()
        }
        if(!online && !gap){
            prefs(this).edit().putLong("lost",now).apply()
        }
        gap=!online
        handler.postDelayed(tick,minOf(left,5000L))
    }
    override fun onTaskRemoved(rootIntent:Intent?){
        prefs(this).edit().putLong("removed",System.currentTimeMillis()).apply()
        update()
        super.onTaskRemoved(rootIntent)
    }
    override fun onDestroy(){
        Capsule.clearLive()
        handler.removeCallbacksAndMessages(null)
        if(instance===this)instance=null
        super.onDestroy()
    }
}