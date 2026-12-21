package com.focuslock.app;

public final class Plan {
    public static boolean pause(long elapsed,int work,int rest){
        return work>0 && rest>0 && elapsed>=0 &&
            elapsed % ((work+rest)*Rules.MIN) >= work*Rules.MIN;
    }
    public static long study(long duration,int work,int rest){
        if(work<=0 || rest<=0) return duration;
        long cycle=(work+rest)*Rules.MIN;
        return duration/cycle*work*Rules.MIN + Math.min(duration%cycle,work*Rules.MIN);
    }
    public static boolean due(int now,int at,int duration){
        return now>=at && now-at<duration;
    }
}
