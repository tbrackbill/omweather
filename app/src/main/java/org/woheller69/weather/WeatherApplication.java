package org.woheller69.weather;

import android.app.Application;

import org.woheller69.weather.http.ApiLimit;

public class WeatherApplication extends Application {
    @Override
    public void onCreate() {
        super.onCreate();
        ApiLimit.init(this);
    }
}
