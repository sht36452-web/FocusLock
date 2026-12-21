package com.focuslock.app;
import static org.junit.Assert.*;
import org.junit.Test;
public class RulesTest {
    @Test public void limits(){ check(); }
    public static void check(){
        long m=Rules.MIN;
        assertFalse(Plan.pause(24*m,25,5));
        assertTrue(Plan.pause(25*m,25,5));
        assertFalse(Plan.pause(30*m,25,5));
        assertEquals(50*m,Plan.study(58*m,25,5));
        assertEquals(60*m,Plan.study(60*m,0,5));
        assertTrue(Plan.due(480,480,45));
        assertFalse(Plan.due(525,480,45));
        assertEquals(0,Rules.next(0,0));
        assertEquals(115*m,Rules.next(0,105*m));
        assertEquals(160*m,Rules.next(100*m,120*m));
        assertEquals(170*m,Rules.next(100*m,160*m));
        assertTrue(Rules.allowed("a","a",1,2,3));
        assertFalse(Rules.allowed("b","a",1,2,3));
        assertFalse(Rules.allowed("a","a",2,2,3));
        assertFalse(Rules.allowed("a","a",2,3,2));
    }
}
