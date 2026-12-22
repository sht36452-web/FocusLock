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
    @Test fun alarms(){
        assertEquals(2,a.reminders().getValue(a.at-1800000L).size)
        assertEquals(a.at,Exams.next(listOf(a),a.at-1))
        assertNull(Exams.next(listOf(a),a.end))
    }
}