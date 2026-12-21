package com.focuslock.app;

public final class Rules {
    public static final long MIN = 60000L;
    // Two most recent reservations across all apps, with a quiet period after each.
    public static long next(long older, long lastEnd) {
        return Math.max(older == 0 ? 0 : older + 60 * MIN,
                        lastEnd == 0 ? 0 : lastEnd + 10 * MIN);
    }
    public static boolean allowed(String app, String pass, long now, long until, long end) {
        return app.equals(pass) && now < until && now < end;
    }
}
