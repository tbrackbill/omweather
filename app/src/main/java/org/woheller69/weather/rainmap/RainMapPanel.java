package org.woheller69.weather.rainmap;

import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.Configuration;
import android.graphics.Color;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.net.ConnectivityManager;
import android.os.Handler;
import android.os.Looper;
import android.util.AttributeSet;
import android.util.Log;
import android.util.LruCache;
import android.view.MotionEvent;
import android.widget.FrameLayout;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;
import androidx.preference.PreferenceManager;

import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.osmdroid.events.MapListener;
import org.osmdroid.events.ScrollEvent;
import org.osmdroid.events.ZoomEvent;
import org.osmdroid.tileprovider.tilesource.TileSourceFactory;
import org.osmdroid.tileprovider.tilesource.XYTileSource;
import org.osmdroid.api.IGeoPoint;
import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.TileSystem;
import org.osmdroid.views.CustomZoomButtonsController;
import org.osmdroid.views.overlay.Marker;
import org.osmdroid.views.overlay.TilesOverlay;
import org.woheller69.weather.R;
import org.woheller69.weather.activities.RainViewerActivity;
import org.woheller69.weather.database.CityToWatch;
import org.woheller69.weather.database.SQLiteHelper;
import org.woheller69.weather.http.ApiLimit;
import org.woheller69.weather.http.MapTiles;
import org.woheller69.weather.ui.Help.StringFormatUtils;

import java.io.IOException;
import java.util.Calendar;
import java.util.TimeZone;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Shows the live radar for the current time. Swiping changes {@link ScrubTime} and shows the rain forecast,
 * in the US with simulated radar images for the first hours. */
public class RainMapPanel extends FrameLayout {
    private static final int RADAR_MAX_ZOOM = 7;  // limit of the free RainViewer service
    private static final long SETTLE_TIME = 500;     // wait until the map stops moving before loading
    private static final long FIRST_RETRY_TIME = 5000;  // server is sometimes busy for a moment
    private static final long RETRY_TIME = 60_000L;     // free Open-Meteo limit is per minute
    private static final double HRRR_MIN_WIDTH = 8;  // degrees
    private static final long HRRR_RETRY_TIME = 20_000L;
    private static final long RADAR_MAX_AGE = 10 * 60_000L;
    private static final ExecutorService executor = Executors.newSingleThreadExecutor();

    private static final ExecutorService hrrrExecutor = Executors.newSingleThreadExecutor();
    private static final LruCache<String, HrrrRadar> hrrrCache = new LruCache<>(6);  // up to 1 MB each

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeListener = this::showTime;
    private final RainMapView map;
    private final TextView label;
    private final RainOverlay rainOverlay = new RainOverlay();
    private final Marker marker;

    private float lat, lon;
    private int days;
    private int timezoneSeconds;
    private String key = "";          // city position and range currently shown
    private RainForecast forecast;
    private String loadingKey = "";   // region being loaded
    private final Runnable viewListener = this::updateRegion;
    private HrrrRadar hrrr;           // simulated radar, null outside of the US
    private volatile HrrrRadar hrrrLoading;
    private volatile long wantedTime;
    private long hrrrRetryAt;         // no new attempt before, after an error
    private boolean resumed = false;
    private TilesOverlay radarOverlay;  // null until loaded
    private long radarTime;
    private long radarRequested;
    private boolean destroyed = false;
    private int failures = 0;  // since last successful download

    public RainMapPanel(@NonNull Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        // osmdroid needs its cache path and user agent before the map is created
        org.osmdroid.config.Configuration.getInstance().load(context, PreferenceManager.getDefaultSharedPreferences(context));
        org.osmdroid.config.Configuration.getInstance().setUserAgentValue(context.getPackageName());
        inflate(context, R.layout.rain_map_panel, this);
        setMotionEventSplittingEnabled(false);  // both fingers of a pinch belong to the map, even if one is on the label or button

        map = findViewById(R.id.rain_map);
        label = findViewById(R.id.rain_map_time);
        findViewById(R.id.rain_map_now).setOnClickListener(v -> ScrubTime.reset());

        map.setDestroyMode(false);  // the pager detaches and re-attaches its pages, see onDestroy()
        map.setTileProvider(new MapTiles(context, TileSourceFactory.MAPNIK));
        map.setTilesScaledToDpi(true);
        map.setMultiTouchControls(true);
        map.getZoomController().setVisibility(CustomZoomButtonsController.Visibility.NEVER);
        map.setMinZoomLevel(4d);
        map.setMaxZoomLevel(11d);
        map.setScrollableAreaLimitLatitude(85, -85, 0);
        map.setVerticalMapRepetitionEnabled(false);
        map.addMapListener(new MapListener() {
            @Override
            public boolean onScroll(ScrollEvent event) {
                viewChanged(SETTLE_TIME);
                return false;
            }

            @Override
            public boolean onZoom(ZoomEvent event) {
                viewChanged(SETTLE_TIME);
                return false;
            }
        });
        map.addOnLayoutChangeListener((v, l, t, r, b, ol, ot, or, ob) -> {
            if (r - l != or - ol || b - t != ob - ot) viewChanged(0);
        });
        if (isNight(context)) map.getOverlayManager().getTilesOverlay().setColorFilter(RainViewerActivity.getNightMatrix());

        marker = new Marker(map);
        marker.setInfoWindow(null);
        marker.setIcon(ContextCompat.getDrawable(context, R.drawable.ic_location_48dp));
        marker.setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM);
        map.getOverlays().add(rainOverlay);
        map.getOverlays().add(marker);
    }

    private static boolean isNight(Context context) {
        SharedPreferences prefs = PreferenceManager.getDefaultSharedPreferences(context);
        int nightMode = context.getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return prefs.getBoolean("pref_DarkMode", false) && nightMode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** A second finger always means zooming, also if the first one has touched the button */
    @Override
    public boolean onInterceptTouchEvent(MotionEvent event) {
        return event.getActionMasked() == MotionEvent.ACTION_POINTER_DOWN && !map.isTouched();
    }

    /** Only reached after a gesture has been taken away from the button */
    @Override
    public boolean onTouchEvent(MotionEvent event) {
        return map.dispatchTouchEvent(event);
    }

    public void onResume() {
        map.onResume();
        resumed = true;
        viewChanged(0);
        loadRadar();
        ScrubTime.addListener(timeListener);
        showTime();
    }

    public void onPause() {
        ScrubTime.removeListener(timeListener);
        handler.removeCallbacks(viewListener);
        resumed = false;
        hrrrLoading = null;  // stops loading
        map.onPause();
    }

    /** The panel cannot be used afterwards */
    public void onDestroy() {
        loadingKey = "";  // ignore results that are still loading
        destroyed = true;
        hrrrLoading = null;
        handler.removeCallbacks(viewListener);
        map.onDetach();
    }

    /** Shows the given city. Only downloads data if there is no recent forecast for its position. */
    public void showCity(int cityId) {
        SQLiteHelper database = SQLiteHelper.getInstance(getContext());
        CityToWatch city = database.getCityToWatch(cityId);
        timezoneSeconds = database.getCurrentWeatherByCityId(cityId).getTimeZoneSeconds();
        lat = city.getLatitude();
        lon = city.getLongitude();
        days = RainForecast.getDays(getContext());
        ScrubTime.setRangeDays(days);

        String newKey = lat + "/" + lon + "/" + days;
        if (!newKey.equals(key)) {
            key = newKey;
            forecast = null;
            failures = 0;
            loadingKey = "";
            rainOverlay.setForecast(null);
            hrrr = null;
            hrrrLoading = null;
            hrrrRetryAt = 0;
            rainOverlay.setRadar(null);
            GeoPoint position = new GeoPoint(lat, lon);
            marker.setPosition(position);
            map.getController().setZoom(6d);
            map.getController().setCenter(position);
        }
        viewChanged(0);
        showTime();
    }

    /** Latest radar image from RainViewer */
    private void loadRadar() {
        long now = System.currentTimeMillis();
        if (now - radarRequested < RADAR_MAX_AGE) return;
        radarRequested = now;
        Volley.newRequestQueue(getContext().getApplicationContext()).add(new JsonObjectRequest(
                "https://api.rainviewer.com/public/weather-maps.json",
                response -> {
                    try {
                        JSONArray past = response.getJSONObject("radar").getJSONArray("past");
                        if (past.length() == 0) return;
                        JSONObject latest = past.getJSONObject(past.length() - 1);
                        showRadar(response.getString("host") + latest.getString("path"), latest.getLong("time"));
                    } catch (JSONException e) {
                        Log.d("RainMap", "Radar failed: " + e);
                    }
                },
                error -> {
                    Log.d("RainMap", "Radar failed: " + error);
                    ApiLimit.report(ApiLimit.Service.RAINVIEWER, error);
                    radarRequested = 0;
                }));
    }

    private void showRadar(String url, long time) {
        if (destroyed) return;
        MapTiles provider = new MapTiles(getContext(),
                new XYTileSource("R" + time, 1, RADAR_MAX_ZOOM, 256, "/2/1_1.png", new String[]{url + "/256/"}));
        provider.getTileRequestCompleteHandlers().add(map.getTileRequestCompleteHandler());
        TilesOverlay overlay = new TilesOverlay(provider, getContext());
        overlay.setLoadingBackgroundColor(Color.TRANSPARENT);
        overlay.setLoadingLineColor(Color.TRANSPARENT);
        overlay.setColorFilter(new PorterDuffColorFilter(Color.argb(RainOverlay.RADAR_ALPHA, 255, 255, 255), PorterDuff.Mode.MULTIPLY));
        if (radarOverlay != null) {
            map.getOverlays().remove(radarOverlay);
            radarOverlay.onDetach(map);
        }
        radarOverlay = overlay;
        radarTime = time * 1000L;
        map.getOverlays().add(0, overlay);
        showTime();
    }

    private void viewChanged(long delay) {
        handler.removeCallbacks(viewListener);
        if (!destroyed) handler.postDelayed(viewListener, delay);
    }

    private double getDegreesPerPixel() {
        return 360 / TileSystem.MapSize(map.getZoomLevelDouble());
    }

    /** Loads rain for the visible part of the map, unless the current forecast is good enough */
    private void updateRegion() {
        if (destroyed || map.getWidth() == 0 || (lat == 0 && lon == 0)) return;  // 0/0 until GPS has found the location
        IGeoPoint center = map.getMapCenter();
        RainRegion region = RainRegion.forView(center.getLatitude(), center.getLongitude(),
                map.getWidth() * getDegreesPerPixel(), map.getHeight() * getDegreesPerPixel(), lat, lon);
        updateHrrr();
        boolean goodEnough = isViewCovered() && forecast.region.width <= region.width && !forecast.isStale();
        if (goodEnough) loadingKey = "";  // ignore result of a previous view
        else if (!region.key().equals(loadingKey)) load(region);
    }

    /** Selects the simulated radar for this region. On mobile networks it is only loaded after selecting a time. */
    private void updateHrrr() {
        IGeoPoint center = map.getMapCenter();
        // The images already have full resolution for this width. Smaller ones would not show where the rain comes from.
        double width = Math.max(HRRR_MIN_WIDTH, map.getWidth() * getDegreesPerPixel());
        double height = map.getHeight() * getDegreesPerPixel();
        RainRegion region = RainRegion.forView(center.getLatitude(), center.getLongitude(), width, height, lat, lon);
        boolean goodEnough = hrrr != null && hrrr.region.width <= region.width && !hrrr.isStale()
                && hrrr.region.covers(center.getLatitude(), center.getLongitude(), width, height);
        if (!goodEnough) {
            HrrrRadar cached = hrrrCache.get(region.key());
            hrrr = cached != null && !cached.isStale() ? cached : HrrrRadar.forRegion(region);
            hrrrLoading = null;
            if (hrrr != null) hrrrCache.put(region.key(), hrrr);
            rainOverlay.setRadar(hrrr);
            showTime();
        }
        loadHrrr();
    }

    private void loadHrrr() {
        if (hrrr == null || !resumed || hrrrLoading == hrrr || System.currentTimeMillis() < hrrrRetryAt) return;
        ConnectivityManager network = (ConnectivityManager) getContext().getSystemService(Context.CONNECTIVITY_SERVICE);
        if (!ScrubTime.isActive() && network.isActiveNetworkMetered()) return;
        final HrrrRadar radar = hrrr;
        hrrrLoading = radar;
        hrrrExecutor.execute(() -> {
            try {
                if (hrrrLoading == radar) radar.loadRun();
                while (hrrrLoading == radar && radar.loadNext(wantedTime)) {
                    handler.post(() -> {
                        if (hrrr == radar) showTime();
                    });
                }
            } catch (IOException | JSONException e) {
                Log.d("RainMap", "HRRR failed: " + e);
                ApiLimit.report(ApiLimit.Service.IEM, e);
                handler.post(() -> {
                    if (hrrrLoading != radar) return;
                    hrrrLoading = null;
                    long delay = ApiLimit.getRetryDelay(ApiLimit.Service.IEM, HRRR_RETRY_TIME);
                    hrrrRetryAt = System.currentTimeMillis() + delay;
                    handler.postDelayed(viewListener, delay);
                });
            }
        });
    }

    boolean hasHrrr() {
        return hrrr != null;
    }

    boolean isShowingHrrr() {
        return hrrr != null && hrrr.getFrame(ScrubTime.get()) != null;
    }

    boolean isHrrrInterpolated() {
        return hrrr != null && hrrr.getMotion(ScrubTime.get() / HrrrRadar.HOUR * HrrrRadar.HOUR) != null;
    }

    /** Number of simulated radar images that can be shown, 0 outside of the US */
    int getHrrrCount() {
        return hrrr == null ? 0 : hrrr.getCount();
    }

    /** True if there is rain data for everything that is visible */
    boolean isViewCovered() {
        IGeoPoint center = map.getMapCenter();
        return forecast != null && forecast.region.covers(center.getLatitude(), center.getLongitude(),
                map.getWidth() * getDegreesPerPixel(), map.getHeight() * getDegreesPerPixel());
    }

    private void load(RainRegion region) {
        final Context context = getContext().getApplicationContext();
        final String requestKey = region.key();
        loadingKey = requestKey;
        executor.execute(() -> {
            RainForecast cached = RainForecast.readCache(context, region);
            boolean stale = cached == null || cached.isStale();
            if (cached != null) handler.post(() -> onLoaded(requestKey, cached, !stale));
            if (!stale) return;
            try {
                RainForecast fresh = RainForecast.download(context, region);
                handler.post(() -> onLoaded(requestKey, fresh, true));
            } catch (IOException | JSONException e) {
                Log.d("RainMap", "Download failed: " + e);
                ApiLimit.report(ApiLimit.Service.OPEN_METEO, e);
                handler.post(() -> onFailed(requestKey));
            }
        });
    }

    private void onLoaded(String requestKey, RainForecast result, boolean finished) {
        if (!requestKey.equals(loadingKey)) return;  // map has been moved or another city selected meanwhile
        if (finished) {
            loadingKey = "";
            failures = 0;
        }
        forecast = result;
        rainOverlay.setForecast(result);
        showTime();
    }

    /** Keeps showing the previous forecast, if any, and tries again later */
    private void onFailed(String requestKey) {
        if (!requestKey.equals(loadingKey)) return;
        loadingKey = "";
        failures++;
        showTime();
        viewChanged(ApiLimit.getRetryDelay(ApiLimit.Service.OPEN_METEO, failures == 1 ? FIRST_RETRY_TIME : RETRY_TIME));
    }

    private void showTime() {
        long time = ScrubTime.get();
        wantedTime = time;
        if (ScrubTime.isActive()) loadHrrr();
        boolean hasRain = rainOverlay.setTime(time);
        boolean showRadar = radarOverlay != null && !ScrubTime.isActive();
        if (radarOverlay != null) radarOverlay.setEnabled(showRadar);
        rainOverlay.setEnabled(!showRadar);
        if (showRadar) {
            label.setText(getResources().getString(R.string.rain_map_radar) + " "
                    + StringFormatUtils.formatTimeWithoutZone(getContext(), radarTime + timezoneSeconds * 1000L));
            map.invalidate();
            return;
        }
        long localTime = time + timezoneSeconds * 1000L;
        Calendar calendar = Calendar.getInstance(TimeZone.getTimeZone("GMT"));
        calendar.setTimeInMillis(localTime);
        String text = getResources().getString(StringFormatUtils.getDayShort(calendar.get(Calendar.DAY_OF_WEEK)))
                + " " + StringFormatUtils.formatTimeWithoutZone(getContext(), localTime);
        if (!hasRain && (failures > 0 || forecast != null)) text += "\n" + getResources().getString(R.string.rain_map_unavailable);
        label.setText(text);
        map.invalidate();
    }
}
