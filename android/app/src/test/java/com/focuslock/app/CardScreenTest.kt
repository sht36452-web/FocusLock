package com.focuslock.app

import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.LooperMode
import org.junit.Assert.*
import android.app.Dialog

@RunWith(RobolectricTestRunner::class)
@Config(sdk=[35])
@LooperMode(LooperMode.Mode.PAUSED)
class CardScreenTest {
    @Test fun midnightAndWeekBoundary(){
        val saturday=setOf("7")
        assertTrue(Social.quiet(7,1320,1320,420,saturday))
        assertTrue(Social.quiet(1,419,1320,420,saturday))
        assertFalse(Social.quiet(1,420,1320,420,saturday))
        assertFalse(Social.quiet(7,400,1320,420,saturday))
        assertTrue(Social.quiet(7,900,900,1140,saturday))
        assertFalse(Social.quiet(7,1140,900,1140,saturday))
    }
    @Test fun socialRules(){
        val ig=Social.IG;val yt=Social.YT
        assertNull(Social.section(ig,ig+":id/clips_tab",false))
        assertEquals("reels",Social.section(ig,ig+":id/clips_tab",true))
        assertEquals("explore",Social.section(ig,ig+":id/explore_tab",true))
        assertEquals("stories",Social.section(ig,ig+":id/reel_viewer_container",false))
        assertEquals("shorts",Social.section(yt,yt+":id/reel_watch_player",false))
        assertNull(Social.section(yt,ig+":id/clips_tab",true))
        assertNull(Social.section(ig,ig+":id/direct_thread",true))
        assertFalse(Social.reached(599,10));assertTrue(Social.reached(600,10))
        assertFalse(Social.reached(99999,0))
    }
    @Test fun checkedLessonLinks(){
        assertEquals("https://www.youtube.com/watch?v=abcdefghijk",Social.destination("https://youtu.be/abcdefghijk?si=test")?.second)
        assertEquals(Social.IG,Social.destination("https://www.instagram.com/p/ABC_123/?igsh=abc")?.first)
        assertEquals(Social.TG,Social.destination("https://t.me/classname/156")?.first)
        for(url in listOf("https://www.youtube.com/shorts/abcdefghijk","https://www.instagram.com/reel/12345","https://youtube.com.invalid/watch?v=abcdefghijk","https://x@youtu.be/abcdefghijk","https://t.me/a/1","file:///tmp/test","http://youtu.be/abcdefghijk")){
            assertNull(Social.destination(url))
        }
    }
    @Test fun dailyLimitStopsSecondLaunch(){
        val c=org.robolectric.RuntimeEnvironment.getApplication()
        val p=Social.prefs(c)
        p.edit().putBoolean("meter",true).putInt("cap_"+Social.IG,1).apply()
        var hits=0
        val meter=SocialMeter(c){hits++}
        assertFalse(meter.change(Social.IG))
        assertFalse(meter.change(Social.IG))
        meter.change("other")
        assertTrue(meter.change(Social.IG))
        assertEquals(1,hits)
        meter.stop()
    }
    @Test fun examDayAndSleep(){
        val clock=java.util.Calendar.getInstance()
        clock.set(11,22);clock.set(12,40)
        assertEquals(20,ExamDay.budget(clock,120,1380,420))
        clock.set(11,1)
        assertEquals(0,ExamDay.budget(clock,90,1380,420))
        clock.set(11,9)
        assertEquals(90,ExamDay.budget(clock,90,1380,420))
        val db=CalendarStore(org.robolectric.RuntimeEnvironment.getApplication())
        val t=System.currentTimeMillis()
        val e=Exam("demo","درس",t+1800000,60,8,30,setOf("social"))
        assertTrue(ExamDay.notices(db.prefs,e,t,t)!!.contains("کارت ورود"))
        db.prefs.edit().putBoolean("demoarrived",true).apply()
        assertNull(ExamDay.notices(db.prefs,e,t,t))
    }
    @Test fun backupRoundTrip(){
        val c=org.robolectric.RuntimeEnvironment.getApplication()
        val p=CalendarStore(c).prefs
        val id=java.util.UUID.randomUUID().toString()
        p.edit().putStringSet("cards",setOf(id)).putString("q"+id,"زاویه").putString("a"+id,"جواب").apply()
        val db=CalendarStore(c)
        db.save(listOf(Exam(java.util.UUID.randomUUID().toString(),"درس",System.currentTimeMillis()+3600000,60,1,0,setOf("app"))))
        val snapshot=StudyBackup.snapshot(c)
        val secret="example-only".toCharArray()
        val bytes=StudyBackup.seal(snapshot.toString().toByteArray(),secret)
        val restored=org.json.JSONObject(String(StudyBackup.open(bytes,secret)))
        p.edit().clear().apply()
        assertEquals(2,StudyBackup.merge(c,restored))
        assertEquals(0,StudyBackup.merge(c,restored))
        assertEquals("زاویه",p.getString("q"+id,""))
        assertTrue(db.records().single().paused)
        assertTrue(db.records().single().apps.isEmpty())
        assertTrue(runCatching{StudyBackup.open(bytes,"other-passphrase".toCharArray())}.isFailure)
        val view=android.widget.RemoteViews(c.packageName,R.layout.focus_widget).apply(c,android.widget.FrameLayout(c))
        assertNotNull(view.findViewById<android.widget.Chronometer>(R.id.widget_time))
    }
    @Test fun motionNotificationAndRoutes(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=controller.get()
        Signals.setup(a)
        val b=android.app.Notification.Builder(a,"fx_study").setSmallIcon(R.drawable.mark)
        MotionNotice.decorate(a,"study","شروع","پیام",b)
        val n=b.build()
        assertEquals(2,n.actions.size)
        val layout=android.widget.RemoteViews(a.packageName,R.layout.notice_motion)
        val view=layout.apply(a,android.widget.FrameLayout(a))
        assertNotNull(view.findViewById<android.widget.TextView>(R.id.signal_first))
        MotionNotice.play(a,"goal","هدف","آزمایش",true)
        val art=Aurora(a,"هدف","آزمایش",android.graphics.Color.GREEN,false,2)
        art.layout(0,0,500,140)
        art.draw(android.graphics.Canvas(android.graphics.Bitmap.createBitmap(500,140,android.graphics.Bitmap.Config.ARGB_8888)))
        controller.pause().stop().destroy()
    }
    @Test fun liveNotificationsAndCooldown(){
        val c=org.robolectric.RuntimeEnvironment.getApplication()
        Signals.setup(c)
        val p=Signals.prefs(c)
        p.edit().clear().apply()
        val s=Session(c)
        s.start(25,"test",setOf("social"),2)
        assertTrue(p.getString("log","")!!.contains("شروع تمرکز"))
        assertTrue(Signals.send(c,"block","first","body"))
        assertFalse(Signals.send(c,"block","second","body"))
        p.edit().putBoolean("goal",false).apply()
        assertFalse(Signals.send(c,"goal","goal","body"))
        Signals.watch(c,s,700000L)
        assertTrue(p.getBoolean("half",false))
        s.p.edit().putLong("end",s.now()-1).apply()
        assertEquals(0L,s.left())
        assertTrue(p.getString("log","")!!.contains("جلسه کامل شد"))
    }
    @Test fun examSilenceExceptPractice(){
        val c=org.robolectric.RuntimeEnvironment.getApplication()
        val db=CalendarStore(c)
        val e=Exam("real","درس",System.currentTimeMillis()-1000,30,1,1,setOf("social"))
        db.save(listOf(e))
        assertTrue(Signals.muted(c))
        db.save(listOf(e.copy(id="test1")))
        assertFalse(Signals.muted(c))
    }
    @Test fun removingTaskDoesNotEndActiveDrill(){
        val ctrl=Robolectric.buildService(SessionMonitor::class.java).create()
        val service=ctrl.get()
        val db=CalendarStore(service)
        val now=System.currentTimeMillis()
        val exam=Exam("test","درس",now,2,0,0,setOf("sample"),setOf(8,22))
        db.save(listOf(exam))
        assertEquals(android.app.Service.START_STICKY,service.onStartCommand(null,0,1))
        service.onTaskRemoved(android.content.Intent())
        assertTrue(SessionMonitor.remaining(service)>0)
        assertTrue(SessionMonitor.prefs(service).getLong("removed",0)>0)
        ctrl.destroy()
        val again=Robolectric.buildService(SessionMonitor::class.java).create()
        assertEquals(android.app.Service.START_STICKY,again.get().onStartCommand(null,0,2))
        val data=CalendarStore(again.get())
        assertEquals(setOf(8,22),data.all().single().alerts)
        data.save(listOf(exam.copy(paused=true)))
        assertTrue(data.all().isEmpty())
        assertTrue(data.records().single().paused)
        assertNull(Exams.next(data.records(),now))
        assertEquals(0L,SessionMonitor.remaining(again.get()))
        assertEquals(android.app.Service.START_NOT_STICKY,again.get().onStartCommand(null,0,3))
        again.destroy()
    }
    @Test fun disablingMonitoringKeepsTheSession(){
        val c=Robolectric.buildService(SessionMonitor::class.java).create()
        val svc=c.get()
        SessionMonitor.prefs(svc).edit().putBoolean("monitor",false).apply()
        Session(svc).start(5,"exam",setOf("sample"),2)
        assertEquals(android.app.Service.START_NOT_STICKY,svc.onStartCommand(null,0,1))
        assertTrue(Session(svc).left()>0)
        c.destroy()
    }
    @Test fun activeDrillAndReturningToCardsAndStats(){
        val controller=Robolectric.buildActivity(MainActivity::class.java).setup()
        val a=controller.get()
        val db=CalendarStore(a)
        val now=System.currentTimeMillis()
        db.save(listOf(Exam("test","تمرین",now,1,0,0,setOf("social"))))
        assertTrue(db.all().single().live(now))
        db.prefs.edit().putStringSet("cards",setOf("id")).putString("qid","test").apply()
        val show=a.javaClass.getDeclaredMethod("show",Int::class.javaPrimitiveType).apply{isAccessible=true}
        val sheet=a.javaClass.getDeclaredField("sheet").apply{isAccessible=true}
        repeat(2){
            show.invoke(a,0)
            for(name in listOf("examHub","cards","effects","later","courseBook","triangle","backupMenu","socialHub","socialBudget","socialLinks")){
                a.javaClass.getDeclaredMethod(name).apply{isAccessible=true}.invoke(a)
                val d=sheet.get(a) as Dialog
                assertTrue(d.isShowing)
                d.dismiss()
            }
            show.invoke(a,3)
        }
        controller.pause().stop().destroy()
    }
}