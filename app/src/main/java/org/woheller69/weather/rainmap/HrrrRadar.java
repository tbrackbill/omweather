package org.woheller69.weather.rainmap;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;

import androidx.annotation.Nullable;
import androidx.annotation.VisibleForTesting;

import org.json.JSONException;
import org.json.JSONObject;
import org.woheller69.weather.BuildConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.text.ParseException;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.TimeZone;
import java.util.concurrent.ConcurrentSkipListMap;

/**
 * Hourly radar images simulated by the US weather model HRRR (3 km) for the part of a {@link RainRegion} covered by it.
 * They reach up to 18 hours after the start of the model run, which is 1-2 hours old when it becomes available.
 * Free service of the Iowa Environmental Mesonet: https://mesonet.agron.iastate.edu/GIS/model.phtml
 * New connections to this server can take many seconds, so everything is loaded one by one using the same connection.
 */
class HrrrRadar {
    private static final String SERVER = "https://mesonet.agron.iastate.edu/";
    // Extent of the images
    private static final double WEST = -126, EAST = -65, NORTH = 50, SOUTH = 23.2;
    private static final double RESOLUTION = 0.02;  // degrees
    private static final int MAX_PIXELS = 800;
    private static final double METERS_PER_DEGREE = 20037508.342789244 / 180;
    private static final int LAST_MINUTE = 18 * 60;
    private static final long MINUTE = 60_000L;
    static final long HOUR = 60 * MINUTE;
    private static final long MAX_AGE = HOUR;  // there is a new run every hour

    final RainRegion region;
    // Covered part of the region in (Mercator) degrees relative to its center, y is positive to the north
    final double left, right, top, bottom;
    private final double shift;  // difference to the real longitude, if the region is on the other side of the date line
    private final Map<Long, byte[]> frames = new ConcurrentSkipListMap<>();  // compressed, by time
    private final Map<Long, RadarMotion.Grid> grids = new HashMap<>();  // only used while loading
    private final Map<Long, RadarMotion> motions = new ConcurrentSkipListMap<>();  // from the image of this time to the next one
    private volatile long firstRun, lastRun;  // runs of the first and last image, differ while the server is updating them
    private volatile long loadedAt;

    private HrrrRadar(RainRegion region) {
        this.region = region;
        double middle = (WEST + EAST) / 2;
        double offset = RainRegion.normalize(middle - region.lon);
        double y = RainRegion.toMercator(region.lat);
        shift = region.lon + offset - middle;
        left = Math.max(-region.width / 2, offset - (EAST - WEST) / 2);
        right = Math.min(region.width / 2, offset + (EAST - WEST) / 2);
        top = Math.min(region.height / 2, RainRegion.toMercator(NORTH) - y);
        bottom = Math.max(-region.height / 2, RainRegion.toMercator(SOUTH) - y);
    }

    /** Null if the region is outside of the area covered by the model */
    @Nullable
    static HrrrRadar forRegion(RainRegion region) {
        HrrrRadar radar = new HrrrRadar(region);
        return radar.right - radar.left > 0.1 && radar.top - radar.bottom > 0.1 ? radar : null;
    }

    boolean isStale() {
        return loadedAt != 0 && System.currentTimeMillis() - loadedAt > MAX_AGE;
    }

    /** Compressed image for the hour closest to the given time, null if not available (yet) */
    @Nullable
    byte[] getFrame(long time) {
        return frames.get(Math.round(time / (double) HOUR) * HOUR);
    }

    /** Movement from the image of the given full hour to the next one, null if one of them is not available (yet) */
    @Nullable
    RadarMotion getMotion(long hour) {
        return motions.get(hour);
    }

    int getCount() {
        return frames.size();
    }

    /** Must be called before loading frames. Blocking. */
    void loadRun() throws IOException, JSONException {
        if (loadedAt != 0) return;  // images must be from the same run, a stale radar is replaced
        lastRun = getTime(LAST_MINUTE, "model_init_utc");
        firstRun = getTime(0, "model_init_utc");
        loadedAt = System.currentTimeMillis();
    }

    /** Loads the missing image closest to the given time, or estimates the movement if there are all images. False if finished. Blocking. */
    boolean loadNext(long wanted) throws IOException, JSONException {
        long next = findNext(wanted, System.currentTimeMillis(), lastRun, frames.keySet());
        if (next < 0) return addNextMotion(wanted);
        int minute = (int) ((next - lastRun) / MINUTE);
        if (firstRun != lastRun && getTime(minute, "model_forecast_utc") != next) {
            minute = (int) ((next - firstRun) / MINUTE);  // already replaced by the newer run
        }
        byte[] image = get(imageUrl(minute));
        // errors are reported as text
        if (BitmapFactory.decodeByteArray(image, 0, image.length) == null) throw new IOException("Not an image");
        frames.put(next, image);
        return true;
    }

    private boolean addNextMotion(long wanted) {
        long next = -1;
        for (long time : frames.keySet()) {
            if (!frames.containsKey(time + HOUR) || motions.containsKey(time)) continue;
            if (next < 0 || Math.abs(time + HOUR / 2 - wanted) < Math.abs(next + HOUR / 2 - wanted)) next = time;
        }
        if (next < 0) {
            grids.clear();
            return false;
        }
        motions.put(next, new RadarMotion(getGrid(next), getGrid(next + HOUR)));
        return true;
    }

    private RadarMotion.Grid getGrid(long time) {
        RadarMotion.Grid grid = grids.get(time);
        if (grid != null) return grid;
        byte[] image = frames.get(time);
        Bitmap bitmap = BitmapFactory.decodeByteArray(image, 0, image.length);
        int width = bitmap.getWidth(), height = bitmap.getHeight();
        int[] pixels = new int[width * height];
        bitmap.getPixels(pixels, 0, width, 0, 0, width, height);
        grid = new RadarMotion.Grid(pixels, width, height);
        grids.put(time, grid);
        return grid;
    }

    /** Hour closest to the wanted time that is not loaded yet, -1 if there is none */
    @VisibleForTesting
    static long findNext(long wanted, long now, long lastRun, Set<Long> loaded) {
        long next = -1;
        for (long time = now / HOUR * HOUR; time <= lastRun + LAST_MINUTE * MINUTE; time += HOUR) {
            if (time < lastRun || loaded.contains(time)) continue;
            if (next < 0 || Math.abs(time - wanted) < Math.abs(next - wanted)) next = time;
        }
        return next;
    }

    @VisibleForTesting
    String imageUrl(int minute) {
        double y = RainRegion.toMercator(region.lat);
        double x = region.lon - shift;
        double scale = Math.min(1 / RESOLUTION, MAX_PIXELS / Math.max(right - left, top - bottom));
        return SERVER + String.format(Locale.US, "cgi-bin/wms/hrrr/refd.cgi?SERVICE=WMS&VERSION=1.1.1&REQUEST=GetMap"
                        + "&LAYERS=refd_%04d&STYLES=&SRS=EPSG:3857&BBOX=%.0f,%.0f,%.0f,%.0f&WIDTH=%d&HEIGHT=%d&FORMAT=image/png&TRANSPARENT=TRUE",
                minute, (x + left) * METERS_PER_DEGREE, (y + bottom) * METERS_PER_DEGREE,
                (x + right) * METERS_PER_DEGREE, (y + top) * METERS_PER_DEGREE,
                Math.max(1, Math.round((right - left) * scale)), Math.max(1, Math.round((top - bottom) * scale)));
    }

    private static long getTime(int minute, String name) throws IOException, JSONException {
        String json = new String(get(SERVER + String.format(Locale.US, "data/gis/images/4326/hrrr/refd_%04d.json", minute)), "UTF-8");
        SimpleDateFormat format = new SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US);
        format.setTimeZone(TimeZone.getTimeZone("UTC"));
        try {
            Date date = format.parse(new JSONObject(json).getString(name));
            if (date == null) throw new IOException("No date");
            return date.getTime();
        } catch (ParseException e) {
            throw new IOException(e);
        }
    }

    /** The connection is not closed, so that it can be used for the next request */
    private static byte[] get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(20000);  // attempts are often dropped, the system repeats them after 1, 3, 7 and 15 s
        connection.setReadTimeout(10000);
        connection.setRequestProperty("User-Agent", BuildConfig.APPLICATION_ID + "/" + BuildConfig.VERSION_NAME);
        if (connection.getResponseCode() != 200) {
            connection.disconnect();
            throw new IOException("HTTP " + connection.getResponseCode());
        }
        try (InputStream in = connection.getInputStream()) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }
}
