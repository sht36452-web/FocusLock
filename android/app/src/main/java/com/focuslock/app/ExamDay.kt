package com.focuslock.app

import android.content.SharedPreferences

object ExamDay{
    fun tasks(online:Boolean)=if(online)listOf("ورود و رمز یک‌بارمصرف","اینترنت و شارژ","روش جایگزین ورود") else listOf("کارت ورود","خودکار و وسایل","مسیر و ساعت حرکت")
    fun missing(p:SharedPreferences,id:String):List<String>{
        val online=p.getBoolean(id+"online",false)
        return tasks(online).filterIndexed{i,_->!p.getBoolean(id+"task"+online+i,false)}
    }
    fun notices(p:SharedPreferences,e:Exam,old:Long,now:Long):String?{
        val mark=p.getBoolean(e.id+"arrived",false)
        val due=e.reminders().filterKeys{it in old..now}.maxByOrNull{it.key}?:return null
        if(mark && due.key>=e.at-e.trip*60000L)return null
        val missing=missing(p,e.id)
        val extra=if(e.at-now<=7200000L && missing.isNotEmpty())" • بررسی کن: "+missing.joinToString("، ") else ""
        return e.name+" • "+due.value.joinToString("، ")+extra
    }
    fun budget(now:java.util.Calendar,free:Int,bed:Int,wake:Int):Int{
        val minute=now.get(11)*60+now.get(12)
        val sleeping=if(bed>wake)minute>=bed||minute<wake else minute>=bed&&minute<wake
        if(sleeping)return 0
        return minOf(free,(bed-minute+1440)%1440)
    }
}