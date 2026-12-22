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