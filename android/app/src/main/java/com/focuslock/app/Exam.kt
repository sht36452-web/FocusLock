package com.focuslock.app

data class Exam(val id:String,val name:String,val at:Long,val duration:Int,val before:Int,val trip:Int,val apps:Set<String>){
    val from get()=at-before*3600000L
    val end get()=at+duration*60000L
    fun live(now:Long)=now>=from && now<end
    fun reminders()=listOf(
        at-86400000L to "منابع و مجوزها را بررسی کن",
        from to "شروع بازه تمرکز",
        at-7200000L to "مرور نهایی",
        at-trip*60000L to "زمان حرکت یا آماده شدن برای ورود",
        at-1800000L to "نیم ساعت تا آزمون"
    ).filter{it.first<at}.groupBy({it.first},{it.second})
}
object Exams {
    fun blocked(all:List<Exam>,now:Long,pkg:String)=all.filter{it.live(now)&&pkg in it.apps}
    fun next(all:List<Exam>,now:Long)=all.flatMap{it.reminders().keys+listOf(it.at,it.end)}.filter{it>now}.minOrNull()
}