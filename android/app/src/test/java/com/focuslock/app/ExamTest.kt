package com.focuslock.app

import org.junit.Assert.*
import org.junit.Test

class ExamTest {
    private val a=Exam("1","Math",1000000000L,90,12,30,setOf("social"))
    @Test fun edges(){
        assertFalse(a.live(a.from-1))
        assertTrue(a.live(a.from))
        assertTrue(a.live(a.end-1))
        assertFalse(a.live(a.end))
    }
    @Test fun overlap(){
        val b=a.copy(id="2",at=a.at+3600000L)
        assertEquals(listOf(b),Exams.blocked(listOf(a,b),a.end,"social"))
        assertTrue(Exams.blocked(listOf(a,b),a.at,"phone").isEmpty())
    }
    @Test fun grantLimits(){
        assertEquals(a.at,Exams.permitEnd(a,a.at-1000,1,5))
        assertNull(Exams.permitEnd(a,a.at-1000,2,1))
        assertNull(Exams.permitEnd(a,a.at,0,1))
    }
    @Test fun planning(){
        val b=a.copy(id="2",at=a.end+3600000L,trip=0)
        val items=Planner.blocks(listOf(Work(a,60,5),Work(b,60,1)),a.at-2400000L,180)
        assertEquals(10,items.first().minutes)
        assertTrue(items.drop(1).all{it.start>=a.end})
        assertTrue(Planner.blocks(listOf(Work(a,0,1)),a.from,60).isEmpty())
    }
    @Test fun pageScope(){
        val url="https://example.org/lesson"
        assertTrue(StudyLink.allows(url,url+"#notes"))
        assertFalse(StudyLink.allows(url,url+"2"))
        assertFalse(StudyLink.allows(url,"https://example.org.other.org/lesson",true))
        assertFalse(StudyLink.allows(url,"file:///lesson"))
    }
    @Test fun tailoredMinutes(){
        assertNull(Coach.suggest(0,emptyMap(),emptyMap()))
        assertEquals(7,Coach.suggest(7,emptyMap(),emptyMap()))
        assertEquals(25,Coach.suggest(50,emptyMap(),emptyMap()))
        assertEquals(15,Coach.suggest(50,mapOf(15 to 8),mapOf(15 to 8)))
    }
    @Test fun privateCalendar(){
        val text=CalendarExport.write(listOf(a),0)
        assertFalse(text.contains("Math"))
        assertFalse(text.contains("social"))
        assertTrue(text.contains("DTSTART:19700112T134640Z"))
        assertFalse(CalendarExport.write(listOf(a),a.end).contains("VEVENT"))
    }
    @Test fun alarms(){
        assertEquals(2,a.reminders().getValue(a.at-1800000L).size)
        assertEquals(a.at,Exams.next(listOf(a),a.at-1))
        assertNull(Exams.next(listOf(a),a.end))
    }
}