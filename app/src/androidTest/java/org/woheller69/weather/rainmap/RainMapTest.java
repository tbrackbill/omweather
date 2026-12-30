package org.woheller69.weather.rainmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assume.assumeNotNull;

import android.content.Context;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.UiObject2;
import androidx.test.uiautomator.Until;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.woheller69.weather.R;
import org.woheller69.weather.activities.ForecastCityActivity;

/** Gestures on the rain map. Needs a network connection and at least one city in the app. */
@RunWith(AndroidJUnit4.class)
public class RainMapTest {
    private static final String ID = "org.woheller69.omweather:id/";
    private static final long TIMEOUT = 20_000;

    private final UiDevice device = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation());
    private ForecastCityActivity activity;

    @Before
    public void open() {
        Context context = InstrumentationRegistry.getInstrumentation().getTargetContext();
        InstrumentationRegistry.getInstrumentation().runOnMainSync(ScrubTime::reset);
        activity = (ForecastCityActivity) InstrumentationRegistry.getInstrumentation().startActivitySync(
                new Intent(context, ForecastCityActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        assumeNotNull(device.wait(Until.findObject(By.res(ID + "rain_map")), TIMEOUT));
        waitForRain("after start");
    }

    @After
    public void close() throws Exception {
        device.setOrientationNatural();
        device.unfreezeRotation();
        activity.finish();
    }

    private static boolean onMain(java.util.concurrent.Callable<Boolean> check) {
        boolean[] result = new boolean[1];
        InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
            try {
                result[0] = check.call();
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
        });
        return result[0];
    }

    private RainMapPanel panel() {
        return activity.findViewById(R.id.rain_map_panel);
    }

    private RainMapView map() {
        return activity.findViewById(R.id.rain_map);
    }

    private double zoom() {
        double[] zoom = new double[1];
        onMain(() -> (zoom[0] = map().getZoomLevelDouble()) > 0);
        return zoom[0];
    }

    private UiObject2 mapObject() {
        UiObject2 map = device.findObject(By.res(ID + "rain_map"));
        map.setGestureMargin(60);
        return map;
    }

    private void waitForRain(String when) {
        long end = SystemClock.uptimeMillis() + TIMEOUT;
        while (SystemClock.uptimeMillis() < end) {
            if (onMain(() -> panel() != null && panel().isViewCovered())) return;
            SystemClock.sleep(200);
        }
        throw new AssertionError("Visible map is not covered with rain data " + when);
    }

    private String label() {
        String[] text = new String[1];
        onMain(() -> (text[0] = ((TextView) activity.findViewById(R.id.rain_map_time)).getText().toString()) != null);
        return text[0];
    }

    @Test
    public void rainCoversMapAfterZoomingOutAndIn() {
        double start = zoom();
        mapObject().pinchClose(0.6f);
        assertTrue("pinch must zoom out", zoom() < start - 0.3);
        waitForRain("after zooming out");
        double out = zoom();
        mapObject().pinchOpen(0.8f);
        assertTrue("pinch must zoom in", zoom() > out + 0.3);
        waitForRain("after zooming in");
    }

    @Test
    public void pinchDoesNotChangeTime() {
        mapObject().pinchClose(0.4f);
        assertTrue(onMain(() -> !ScrubTime.isActive()));
    }

    @Test
    public void swipeChangesTimeButNotMap() {
        double zoom = zoom();
        double[] lon = new double[1];
        onMain(() -> (lon[0] = map().getMapCenter().getLongitude()) != 0);
        android.graphics.Rect r = mapObject().getVisibleBounds();
        device.swipe(r.left + 150, r.centerY(), r.right - 150, r.centerY(), 30);
        assertTrue(onMain(ScrubTime::isActive));
        assertEquals(zoom, zoom(), 0);
        assertTrue(onMain(() -> Math.abs(map().getMapCenter().getLongitude() - lon[0]) < 1e-6));
        device.findObject(By.res(ID + "rain_map_now")).click();
        device.waitForIdle();
        assertTrue(onMain(() -> !ScrubTime.isActive()));
    }

    @Test
    public void swipingPastBothEndsStopsAtForecastRange() {
        android.graphics.Rect r = mapObject().getVisibleBounds();
        for (int i = 0; i < 5; i++) device.swipe(r.left + 100, r.centerY(), r.right - 100, r.centerY(), 8);
        String end = label();
        device.swipe(r.left + 100, r.centerY(), r.right - 100, r.centerY(), 8);
        assertEquals(end.substring(0, 3), label().substring(0, 3));
        for (int i = 0; i < 7; i++) device.swipe(r.right - 100, r.centerY(), r.left + 100, r.centerY(), 8);
        assertTrue(onMain(() -> !ScrubTime.isActive()));
    }

    /** Needs a US city as first city */
    @Test
    public void simulatedRadarLoadsInTheUs() {
        android.graphics.Rect r = mapObject().getVisibleBounds();
        device.swipe(r.left + 150, r.centerY(), r.left + 350, r.centerY(), 20);  // also starts loading on mobile networks
        org.junit.Assume.assumeTrue(onMain(() -> panel().hasHrrr()));
        long end = SystemClock.uptimeMillis() + 3 * TIMEOUT;
        while (SystemClock.uptimeMillis() < end && !onMain(() -> panel().isHrrrInterpolated())) SystemClock.sleep(200);
        assertTrue(onMain(() -> panel().getHrrrCount() >= 12));
        assertTrue(onMain(() -> panel().isHrrrInterpolated()));
        assertTrue(onMain(() -> panel().isShowingHrrr()));
        for (int i = 0; i < 3; i++) device.swipe(r.left + 100, r.centerY(), r.right - 100, r.centerY(), 10);
        assertTrue("later than 18 hours", onMain(() -> !panel().isShowingHrrr()));
    }

    @Test
    public void rainCoversMapInLandscape() throws Exception {
        device.setOrientationLeft();
        activity = (ForecastCityActivity) currentActivity();
        assertNotNull(activity);
        waitForRain("in landscape");
    }

    private android.app.Activity currentActivity() {
        long end = SystemClock.uptimeMillis() + TIMEOUT;
        android.app.Activity[] found = new android.app.Activity[1];
        while (SystemClock.uptimeMillis() < end) {
            InstrumentationRegistry.getInstrumentation().runOnMainSync(() -> {
                for (android.app.Activity a : androidx.test.runner.lifecycle.ActivityLifecycleMonitorRegistry.getInstance()
                        .getActivitiesInStage(androidx.test.runner.lifecycle.Stage.RESUMED)) {
                    if (a != activity || a.getResources().getConfiguration().orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE) found[0] = a;
                }
            });
            if (found[0] != null) return found[0];
            SystemClock.sleep(200);
        }
        return null;
    }
}
