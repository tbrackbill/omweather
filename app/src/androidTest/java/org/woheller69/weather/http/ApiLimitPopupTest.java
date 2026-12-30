package org.woheller69.weather.http;

import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;

import androidx.test.ext.junit.runners.AndroidJUnit4;
import androidx.test.platform.app.InstrumentationRegistry;
import androidx.test.uiautomator.By;
import androidx.test.uiautomator.UiDevice;
import androidx.test.uiautomator.Until;

import com.android.volley.NetworkResponse;
import com.android.volley.VolleyError;

import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import org.junit.runner.RunWith;
import org.woheller69.weather.R;
import org.woheller69.weather.activities.ForecastCityActivity;
import org.woheller69.weather.weather_api.open_meteo.ProcessOMweatherAPIRequest;

/** Popups for simulated answers of the services, does not send additional requests to them. */
@RunWith(AndroidJUnit4.class)
public class ApiLimitPopupTest {
    private static final long TIMEOUT = 5000;
    private static final String DAILY = "{\"reason\":\"Daily API request limit exceeded. Please try again tomorrow.\",\"error\":true}";

    private final Instrumentation instrumentation = InstrumentationRegistry.getInstrumentation();
    private final UiDevice device = UiDevice.getInstance(instrumentation);
    private final Context context = instrumentation.getTargetContext();
    private Activity activity;

    @Before
    public void open() {
        activity = instrumentation.startActivitySync(new Intent(context, ForecastCityActivity.class)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
        instrumentation.runOnMainSync(ApiLimit::reset);
    }

    @After
    public void close() throws Exception {
        instrumentation.runOnMainSync(ApiLimit::reset);
        device.setOrientationNatural();
        device.unfreezeRotation();
        activity.finish();
    }

    private void assertPopup(String title, int text) {
        assertNotNull(title, device.wait(Until.findObject(By.text(title)), TIMEOUT));
        assertNotNull(device.findObject(By.textStartsWith(context.getString(text))));
    }

    private void confirm(String title) {
        device.findObject(By.res("android:id/button1")).click();
        assertTrue(device.wait(Until.gone(By.text(title)), TIMEOUT));
    }

    @Test
    public void failedForecastUpdateShowsPopupOnce() throws Exception {
        String title = context.getString(R.string.api_limit_title, "Open-Meteo");
        VolleyError error = new VolleyError(new NetworkResponse(429, DAILY.getBytes(), false, 0, null));
        new ProcessOMweatherAPIRequest(context).processFailScenario(error);
        assertPopup(title, R.string.api_limit_forecast);

        device.setOrientationLeft();
        assertPopup(title, R.string.api_limit_forecast);
        confirm(title);
        new ProcessOMweatherAPIRequest(context).processFailScenario(error);
        assertNull(device.wait(Until.findObject(By.res("android:id/button1")), 1500));
    }

    @Test
    public void everyServiceHasItsOwnPopup() {
        for (ApiLimit.Service service : ApiLimit.Service.values()) {
            assertTrue(ApiLimit.report(service, new HttpException(429, "")));
            String title = context.getString(R.string.api_limit_title, service.label);
            assertPopup(title, service.effect);
            confirm(title);
        }
    }

    @Test
    public void severalPopupsAppearOneAfterTheOther() {
        ApiLimit.report(ApiLimit.Service.RAINVIEWER, 429, null);
        ApiLimit.report(ApiLimit.Service.OPENSTREETMAP, 403, null);
        assertPopup(context.getString(R.string.api_limit_title, "RainViewer"), R.string.api_limit_radar);
        confirm(context.getString(R.string.api_limit_title, "RainViewer"));
        assertPopup(context.getString(R.string.api_limit_blocked_title, "OpenStreetMap"), R.string.api_limit_map);
    }
}
