package org.woheller69.weather.activities;

import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.SystemClock;
import android.widget.TextView;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;

import org.junit.Test;
import org.junit.runner.RunWith;
import org.osmdroid.views.MapView;
import org.woheller69.weather.R;

@RunWith(AndroidJUnit4.class)
public class RainViewerActivityTest {
    @Test
    public void showsMapAndRadar() {
        Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
        Activity activity = instrumentation.startActivitySync(new Intent(instrumentation.getTargetContext(), RainViewerActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).putExtra("latitude", 47.6f).putExtra("longitude", -122.3f));
        boolean[] done = new boolean[1];
        for (int i = 0; i < 75 && !done[0]; i++) {
            SystemClock.sleep(200);
            instrumentation.runOnMainSync(() -> {
                MapView map = activity.findViewById(R.id.map);
                MapView map2 = activity.findViewById(R.id.map2);
                boolean time = ((TextView) activity.findViewById(R.id.timestamp)).getText().toString().contains(":");
                // both maps are used in turn
                done[0] = time && (isLoaded(map) || isLoaded(map2));
            });
        }
        SystemClock.sleep(2500);  // cross-fade
        activity.finish();
        assertTrue(done[0]);
    }

    private static boolean isLoaded(MapView map) {
        return map.isShown() && map.getOverlayManager().getTilesOverlay().getTileStates().getUpToDate() > 0;
    }
}
