package org.woheller69.weather.rainmap;

import java.util.ArrayList;
import java.util.List;

/**
 * The point in time selected by swiping on the rain map. Map, hourly strip, week strip and chart all follow it.
 * Main thread only.
 */
public final class ScrubTime {
    private static final long HOUR = 3600_000L;
    private static final List<Runnable> listeners = new ArrayList<>();
    private static long selected = 0;   // 0 = follow current time
    private static long range = 7 * 24 * HOUR;

    private ScrubTime() {}

    /** Selected time (UTC, ms), always between now and the end of the forecast. */
    public static long get() {
        long now = System.currentTimeMillis();
        return Math.max(now, Math.min(selected, now + range));
    }

    /** False as long as the views should just show the current time. */
    public static boolean isActive() {
        return selected > System.currentTimeMillis();
    }

    public static void set(long time) {
        long now = System.currentTimeMillis();
        selected = time <= now ? 0 : Math.min(time, now + range);
        for (Runnable listener : new ArrayList<>(listeners)) listener.run();
    }

    public static void reset() {
        set(0);
    }

    public static void setRangeDays(int days) {
        range = (days * 24L - 1) * HOUR;
    }

    public static void addListener(Runnable listener) {
        if (!listeners.contains(listener)) listeners.add(listener);
    }

    public static void removeListener(Runnable listener) {
        listeners.remove(listener);
    }
}
