package org.woheller69.weather.http;

import android.app.Activity;
import android.app.Application;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;
import androidx.appcompat.app.AlertDialog;

import com.android.volley.VolleyError;

import org.woheller69.weather.R;

import java.text.DateFormat;
import java.util.Date;
import java.util.EnumMap;
import java.util.Map;

/** Tells the user which service refuses to answer because of too many requests, what is missing and when to try again. */
public class ApiLimit {

    public enum Service {
        OPEN_METEO("Open-Meteo", R.string.api_limit_forecast),
        OPEN_METEO_SEARCH("Open-Meteo", R.string.api_limit_search),
        RAINVIEWER("RainViewer", R.string.api_limit_radar),
        IEM("Iowa Environmental Mesonet", R.string.api_limit_hrrr),
        OPENSTREETMAP("OpenStreetMap", R.string.api_limit_map);

        final String label;
        final int effect;

        Service(String label, int effect) {
            this.label = label;
            this.effect = effect;
        }
    }

    enum Limit {MINUTE, HOUR, DAY, UNKNOWN, BLOCKED}

    private static final long MINUTE = 60_000L;
    private static final long HOUR = 60 * MINUTE;
    private static final long DAY = 24 * HOUR;
    private static final long MIN_POPUP_INTERVAL = 10 * MINUTE;  // the app tries again by itself in the meantime
    private static final long MAX_RETRY_DELAY = 10 * MINUTE;     // the next network may not be limited

    private static final Map<Service, Long> limitedUntil = new EnumMap<>(Service.class);  // synchronized
    // Only used on the main thread
    private static final Map<Service, Long> quietUntil = new EnumMap<>(Service.class);
    private static final Map<Service, String[]> pending = new EnumMap<>(Service.class);  // title and text of popups not closed yet
    private static Activity activity;  // in the foreground, or null
    private static AlertDialog dialog;

    /** Null if the request has failed for a different reason */
    @Nullable
    @VisibleForTesting
    static Limit getLimit(int status, @Nullable String body) {
        if (status == 403 || status == 418) return Limit.BLOCKED;
        if (status != 429) return null;
        // Reasons sent by Open-Meteo, e.g. "Hourly API request limit exceeded. Please try again in the next hour."
        if (body == null) return Limit.UNKNOWN;
        if (body.contains("Minutely")) return Limit.MINUTE;
        if (body.contains("Hourly")) return Limit.HOUR;
        if (body.contains("Daily")) return Limit.DAY;
        return Limit.UNKNOWN;
    }

    /** Open-Meteo starts counting again every full hour and at midnight UTC */
    @VisibleForTesting
    static long getEnd(Limit limit, long now) {
        switch (limit) {
            case HOUR: return (now / HOUR + 1) * HOUR + MINUTE;
            case DAY: return (now / DAY + 1) * DAY + MINUTE;
            case BLOCKED: return now + HOUR;
            default: return now + MINUTE;
        }
    }

    /** Can be called for every failed request from any thread. If a limit was the reason, informs the user and returns true. */
    public static boolean report(Service service, Throwable error) {
        if (error instanceof HttpException) {
            return report(service, ((HttpException) error).status, ((HttpException) error).body);
        }
        if (error instanceof VolleyError && ((VolleyError) error).networkResponse != null) {
            byte[] data = ((VolleyError) error).networkResponse.data;
            return report(service, ((VolleyError) error).networkResponse.statusCode, data == null ? null : new String(data));
        }
        return false;
    }

    public static boolean report(Service service, int status, @Nullable String body) {
        Limit limit = getLimit(status, body);
        if (limit == null) return false;
        Log.w("ApiLimit", service + " HTTP " + status + " " + limit);
        long end = getEnd(limit, System.currentTimeMillis());
        synchronized (limitedUntil) {
            limitedUntil.put(service, end);
        }
        new Handler(Looper.getMainLooper()).post(() -> show(service, limit, end));
        return true;
    }

    /** Time to wait before trying again automatically, at least the given one */
    public static long getRetryDelay(Service service, long minimum) {
        synchronized (limitedUntil) {
            Long end = limitedUntil.get(service);
            long wait = end == null ? 0 : end - System.currentTimeMillis();
            return Math.max(minimum, Math.min(wait, MAX_RETRY_DELAY));
        }
    }

    private static void show(Service service, Limit limit, long end) {
        if (activity == null || pending.containsKey(service)) return;  // nobody would see it, or already visible
        String title = activity.getString(limit == Limit.BLOCKED ? R.string.api_limit_blocked_title : R.string.api_limit_title, service.label);
        long now = System.currentTimeMillis();
        Long quiet = quietUntil.get(service);
        if (quiet != null && now < quiet) {
            // The popup has already been read. Only remind if the user may be waiting for the answer.
            if (service == Service.OPEN_METEO || service == Service.OPEN_METEO_SEARCH) {
                Toast.makeText(activity, title, Toast.LENGTH_SHORT).show();
            }
            return;
        }
        quietUntil.put(service, Math.max(end, now + MIN_POPUP_INTERVAL));
        pending.put(service, new String[]{title, activity.getString(service.effect) + "\n\n" + getAdvice(limit, end)});
        showNext();
    }

    private static String getAdvice(Limit limit, long end) {
        String time = DateFormat.getTimeInstance(DateFormat.SHORT).format(new Date(end));
        switch (limit) {
            case MINUTE: return activity.getString(R.string.api_limit_minute);
            case HOUR: return activity.getString(R.string.api_limit_hour, time);
            case DAY: return activity.getString(R.string.api_limit_day, time);
            case BLOCKED: return activity.getString(R.string.api_limit_blocked);
            default: return activity.getString(R.string.api_limit_unknown);
        }
    }

    /** One popup after the other */
    private static void showNext() {
        if (activity == null || activity.isFinishing() || dialog != null || pending.isEmpty()) return;
        final Service service = pending.keySet().iterator().next();
        String[] text = pending.get(service);
        dialog = new AlertDialog.Builder(activity)
                .setTitle(text[0])
                .setMessage(text[1])
                .setPositiveButton(android.R.string.ok, null)
                .setOnDismissListener(d -> {
                    dialog = null;
                    pending.remove(service);
                    showNext();
                })
                .show();
    }

    @VisibleForTesting
    static void reset() {
        synchronized (limitedUntil) {
            limitedUntil.clear();
        }
        quietUntil.clear();
        pending.clear();
        hide();
    }

    private static void hide() {
        if (dialog == null) return;
        dialog.setOnDismissListener(null);
        dialog.dismiss();
        dialog = null;
    }

    /** Must be called once at the start of the app */
    public static void init(Application application) {
        application.registerActivityLifecycleCallbacks(new Application.ActivityLifecycleCallbacks() {
            @Override
            public void onActivityResumed(@NonNull Activity resumed) {
                activity = resumed;
                showNext();
            }

            @Override
            public void onActivityPaused(@NonNull Activity paused) {
                if (activity != paused) return;
                activity = null;
                hide();  // shown again when an activity is resumed, e.g. after rotation
            }

            @Override
            public void onActivityCreated(@NonNull Activity created, @Nullable Bundle state) { }

            @Override
            public void onActivityStarted(@NonNull Activity started) { }

            @Override
            public void onActivityStopped(@NonNull Activity stopped) { }

            @Override
            public void onActivitySaveInstanceState(@NonNull Activity saved, @NonNull Bundle state) { }

            @Override
            public void onActivityDestroyed(@NonNull Activity destroyed) { }
        });
    }
}
