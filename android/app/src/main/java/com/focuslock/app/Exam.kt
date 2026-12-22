package com.focuslock.app

data class Exam(val id:String,val name:String,val at:Long,val duration:Int,val before:Int,val trip:Int,val apps:Set<String>,val alerts:Set<Int> = setOf(1440,120,30),val paused:Boolean=false){
    val from get()=at-before*3600000L
    val end get()=at+duration*60000L
    fun live(now:Long)=!paused && now>=from && now<end
    fun reminders():Map<Long,List<String>>{
        if(paused)return emptyMap()
        val times=alerts.filter{it in 1..10080}.map{
            at-it*60000L to when(it){
                1440->"منابع و مجوزها را بررسی کن"
                120->"مرور نهایی"
                30->"نیم ساعت تا آزمون"
                else->"$it دقیقه تا امتحان"
            }
        }
        return (times+listOf(from to "شروع بازه تمرکز",at-trip*60000L to "زمان حرکت یا آماده شدن برای ورود"))
            .filter{it.first<at}.groupBy({it.first},{it.second})
    }
}
object Exams {
    fun permitEnd(e:Exam,now:Long,used:Int,minutes:Int):Long? {
        if(!e.live(now)||now>=e.at||used !in 0..1||minutes !in 1..5)return null
        return minOf(e.at,now+minutes*60000L)
    }
    fun blocked(all:List<Exam>,now:Long,pkg:String)=all.filter{it.live(now)&&pkg in it.apps}
    fun next(all:List<Exam>,now:Long)=all.filterNot{it.paused}.flatMap{it.reminders().keys+listOf(it.at,it.end)}.filter{it>now}.minOrNull()
}
data class Work(val exam:Exam,val minutes:Int,val difficulty:Int)
data class Block(val exam:Exam,val start:Long,val minutes:Int)
object Planner{
    fun blocks(work:List<Work>,now:Long,available:Int):List<Block>{
        val out=mutableListOf<Block>()
        val left=work.associate{it.exam.id to it.minutes}.toMutableMap()
        var t=now
        val stop=now+available*60000L
        while(t<stop){
            val overlap=work.filter{t>=it.exam.at-it.exam.trip*60000L && t<it.exam.end}
            if(overlap.isNotEmpty()){t=overlap.maxOf{it.exam.end};continue}
            val choices=work.filter{left.getValue(it.exam.id)>0 && it.exam.at-it.exam.trip*60000L-t>=60000L}
            val task=choices.minByOrNull{(it.exam.at-it.exam.trip*60000L-t)/it.difficulty.coerceIn(1,5)}?:break
            val until=work.map{it.exam.at-it.exam.trip*60000L}.filter{it>t}.minOrNull()?:stop
            val id=task.exam.id
            val n=minOf(25,left.getValue(id),((minOf(until,stop)-t)/60000L).toInt())
            if(n<=0){t=until;continue}
            out.add(Block(task.exam,t,n))
            left[id]=left.getValue(id)-n
            t+=(n+5)*60000L
        }
        return out
    }
}

object StudyLink{
    fun allows(origin:String,target:String,resource:Boolean=false)=runCatching{
        val a=java.net.URI(origin)
        val b=java.net.URI(target)
        a.scheme=="https" && b.scheme=="https" && a.host!=null && a.host.equals(b.host,true)
            && a.userInfo==null && b.userInfo==null && a.port==b.port &&
            (resource || (a.rawPath.orEmpty().ifEmpty{"/"}==b.rawPath.orEmpty().ifEmpty{"/"} && a.rawQuery==b.rawQuery))
    }.getOrDefault(false)
}
object Coach{
    val options=listOf(15,25,40,50)
    fun suggest(available:Int,wins:Map<Int,Int>,trials:Map<Int,Int>):Int?{
        if(available<=0)return null
        return options.filter{it<=available}.maxByOrNull{
            val n=trials[it]?:0
            val prior=if(it==25)0.65 else 0.55
            ((wins[it]?:0)+prior*2)/(n+2)+0.12/kotlin.math.sqrt(n+1.0)
        }?:available
    }
}
object CalendarExport{
    fun write(data:List<Exam>,now:Long):String{
        val fmt=java.text.SimpleDateFormat("yyyyMMdd'T'HHmmss'Z'",java.util.Locale.US)
        fmt.timeZone=java.util.TimeZone.getTimeZone("UTC")
        fun stamp(ms:Long)=fmt.format(java.util.Date(ms))
        val lines=mutableListOf("BEGIN:VCALENDAR","VERSION:2.0","PRODID:-//FocusLock//Exam Calendar//FA")
        data.filter{it.at>now}.forEach{
            lines.addAll(listOf("BEGIN:VEVENT","UID:"+it.id+"@focuslock.local","DTSTAMP:"+stamp(now),
                "DTSTART:"+stamp(it.at),"DTEND:"+stamp(it.end),"SUMMARY:امتحان","END:VEVENT"))
        }
        return (lines+"END:VCALENDAR").joinToString("\r\n",postfix="\r\n")
    }
}