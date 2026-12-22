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
            for(name in listOf("examHub","cards")){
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