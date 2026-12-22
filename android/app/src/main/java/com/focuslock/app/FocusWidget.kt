package com.focuslock.app

import android.app.PendingIntent
import android.appwidget.*
import android.content.*
import android.os.*
import android.view.View
import android.widget.RemoteViews
import android.service.quicksettings.TileService

class FocusWidget:AppWidgetProvider(){
    override fun onUpdate(c:Context,m:AppWidgetManager,ids:IntArray){refresh(c)}
    companion object{
        fun open(c:Context,screen:String)=PendingIntent.getActivity(c,screen.hashCode(),
            Intent(c,MainActivity::class.java).putExtra("screen",screen)
            .addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        fun refresh(c:Context){
            runCatching{
                val m=AppWidgetManager.getInstance(c)
                val ids=m.getAppWidgetIds(ComponentName(c,FocusWidget::class.java))
                if(ids.isEmpty())return
                val s=Session(c)
                val now=System.currentTimeMillis()
                val remaining=if(s.p.getBoolean("active",false))(s.num("end")-s.now()).coerceAtLeast(0L) else 0L
                val exams=CalendarStore(c).all()
                val e=exams.firstOrNull{it.end>now}
                val delta=when{
                    remaining>0->remaining
                    e==null->0L
                    e.at>now->e.at-now
                    else->e.end-now
                }
                val views=RemoteViews(c.packageName,R.layout.focus_widget)
                views.setTextViewText(R.id.widget_heading,when{
                    remaining>0->"تا پایان تمرکز"
                    e==null->"آماده مطالعه"
                    e.at>now->"تا امتحان بعدی"
                    else->"تا پایان امتحان"
                })
                views.setViewVisibility(R.id.widget_time,if(delta>0)View.VISIBLE else View.GONE)
                views.setChronometer(R.id.widget_time,SystemClock.elapsedRealtime()+delta,null,delta>0)
                views.setChronometerCountDown(R.id.widget_time,true)
                views.setTextViewText(R.id.widget_today,"امروز "+s.num("done"+s.day())/60000+" دقیقه  •  هدف "+s.opt("target",120))
                mapOf(R.id.widget_home to "home",R.id.widget_exam to "exam",R.id.widget_cards to "cards",R.id.widget_stats to "stats",
                    R.id.widget_time to "home",R.id.widget_heading to "home").forEach{(id,dest)->views.setOnClickPendingIntent(id,open(c,dest))}
                m.updateAppWidget(ids,views)
            }
        }
    }
}

class FocusTile:TileService(){
    override fun onClick(){
        super.onClick()
        if(Build.VERSION.SDK_INT>=34)startActivityAndCollapse(FocusWidget.open(this,"home"))
        else startActivityAndCollapse(Intent(this,MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }
}