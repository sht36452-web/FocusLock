package com.focuslock.app;
import static org.junit.Assert.*;
import org.junit.Test;
public class RulesTest {
    @Test public void limits(){ check(); }
    public static void check(){
        long m=Rules.MIN;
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
