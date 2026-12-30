package org.woheller69.weather.rainmap;

import android.content.Context;
import android.net.ConnectivityManager;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.util.Log;

import androidx.annotation.NonNull;
import androidx.work.Constraints;
import androidx.work.ExistingPeriodicWorkPolicy;
import androidx.work.NetworkType;
import androidx.work.PeriodicWorkRequest;
import androidx.work.WorkManager;
import androidx.work.Worker;
import androidx.work.WorkerParameters;

import org.json.JSONException;
import org.woheller69.weather.database.CityToWatch;
import org.woheller69.weather.database.SQLiteHelper;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

/** Refreshes the rain map of the first city three times a day, on WiFi only. */
public class RainPrefetchWorker extends Worker {

    public RainPrefetchWorker(@NonNull Context context, @NonNull WorkerParameters params) {
        super(context, params);
    }

    public static void schedule(Context context) {
        Constraints constraints = new Constraints.Builder().setRequiredNetworkType(NetworkType.UNMETERED).build();
        PeriodicWorkRequest request = new PeriodicWorkRequest.Builder(RainPrefetchWorker.class, 8, TimeUnit.HOURS)
                .setConstraints(constraints)
                .setInitialDelay(8, TimeUnit.HOURS)  // the app is open right now and loads the map itself
                .build();
        WorkManager.getInstance(context).enqueueUniquePeriodicWork("rainPrefetch", ExistingPeriodicWorkPolicy.KEEP, request);
    }

    @NonNull
    @Override
    public Result doWork() {
        Context context = getApplicationContext();
        SQLiteHelper database = SQLiteHelper.getInstance(context);
        if (!isOnWifi(context) || database.getAllCitiesToWatch().isEmpty()) return Result.success();

        CityToWatch city = database.getCityToWatch(SQLiteHelper.getWidgetCityID(context));
        float lat = city.getLatitude();
        float lon = city.getLongitude();
        if (lat == 0 && lon == 0) return Result.success();

        RainRegion region = RainRegion.forCity(lat, lon);
        RainForecast cached = RainForecast.readCache(context, region);
        if (cached != null && !cached.isStale()) return Result.success();
        try {
            RainForecast.download(context, region);
            Log.d("RainMap", "Prefetch done");
        } catch (IOException | JSONException e) {
            Log.d("RainMap", "Prefetch failed: " + e);  // no retry, next run is in 8 hours
        }
        return Result.success();
    }

    /** UNMETERED alone would also allow mobile networks with a flat rate. */
    private static boolean isOnWifi(Context context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.M) return false;
        ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
        NetworkCapabilities capabilities = manager.getNetworkCapabilities(manager.getActiveNetwork());
        return capabilities != null
                && capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
                && !capabilities.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR);
    }
}
