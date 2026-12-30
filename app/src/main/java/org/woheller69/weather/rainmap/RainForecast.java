package org.woheller69.weather.rainmap;

import android.content.Context;

import androidx.preference.PreferenceManager;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.woheller69.weather.BuildConfig;
import org.woheller69.weather.database.HourlyForecast;
import org.woheller69.weather.http.HttpDownload;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.Locale;

/**
 * Hourly precipitation for a coarse grid covering a {@link RainRegion}, loaded with one Open-Meteo request and cached on disk.
 * Open-Meteo counts every grid point as one API call (free limits: 600/minute, 10000/day), so keep the grid small.
 */
public class RainForecast {
    static final int COLS = 14;
    static final int ROWS = 10;
    static final long MAX_AGE = 3 * 3600_000L;      // weather models are only updated every few hours
    private static final long DELETE_AGE = 48 * 3600_000L;
    private static final int MAX_FILES = 40;        // about 0.5 MB each
    private static final long HOUR = 3600_000L;

    final RainRegion region;
    final long fetchedAt;
    private final long start;
    private final float[][] frames;  // [hour][row * COLS + col] in mm/h
    private final float[][] snow;    // part of it that is snow, as water

    private RainForecast(String json, RainRegion region, long fetchedAt) throws JSONException {
        this.fetchedAt = fetchedAt;
        this.region = region;

        JSONArray points = new JSONArray(json);
        if (points.length() != COLS * ROWS) throw new JSONException("Unexpected number of grid points");
        JSONArray time = points.getJSONObject(0).getJSONObject("hourly").getJSONArray("time");
        start = time.getLong(0) * 1000L;
        frames = new float[time.length()][COLS * ROWS];
        snow = new float[time.length()][COLS * ROWS];
        for (int p = 0; p < points.length(); p++) {
            JSONObject hourly = points.getJSONObject(p).getJSONObject("hourly");
            JSONArray precipitation = hourly.getJSONArray("precipitation");
            JSONArray snowfall = hourly.getJSONArray("snowfall");  // cm
            for (int h = 0; h < frames.length; h++) {
                frames[h][p] = (float) precipitation.optDouble(h, 0);
                snow[h][p] = Math.min(frames[h][p], (float) snowfall.optDouble(h, 0) * 10 / HourlyForecast.SNOW_PER_WATER);
            }
        }
    }

    boolean isStale() {
        return System.currentTimeMillis() - fetchedAt > MAX_AGE;
    }

    /** Fills the grids with precipitation and its snow part at the given time, interpolated between two hours. False if out of range. */
    boolean getGrid(long time, float[] grid, float[] snowGrid) {
        double position = (time - start) / (double) HOUR;
        int hour = (int) Math.floor(position);
        if (hour < 0 || hour >= frames.length) return false;
        float fraction = (float) (position - hour);
        int next = Math.min(hour + 1, frames.length - 1);
        interpolate(frames[hour], frames[next], fraction, grid);
        interpolate(snow[hour], snow[next], fraction, snowGrid);
        return true;
    }

    private static void interpolate(float[] a, float[] b, float fraction, float[] result) {
        for (int i = 0; i < result.length; i++) result[i] = a[i] + (b[i] - a[i]) * fraction;
    }

    /** Cached forecast of any age, or null. Blocking. */
    static RainForecast readCache(Context context, RainRegion region) {
        File file = cacheFile(context, region);
        if (!file.exists()) return null;
        try (InputStream in = new FileInputStream(file)) {
            return new RainForecast(new String(HttpDownload.readAll(in), "UTF-8"), region, file.lastModified());
        } catch (IOException | JSONException e) {
            return null;
        }
    }

    /** Downloads and caches the forecast. Blocking. */
    static RainForecast download(Context context, RainRegion region) throws IOException, JSONException {
        String json = new String(HttpDownload.get(buildUrl(context, region)), "UTF-8");
        RainForecast forecast = new RainForecast(json, region, System.currentTimeMillis());
        writeCache(cacheFile(context, region), json);
        return forecast;
    }

    static int getDays(Context context) {
        int days = PreferenceManager.getDefaultSharedPreferences(context).getInt("pref_number_days", 7);
        return Math.max(1, Math.min(days, 15));
    }

    private static String buildUrl(Context context, RainRegion region) {
        StringBuilder lats = new StringBuilder();
        StringBuilder lons = new StringBuilder();
        for (int row = 0; row < ROWS; row++) {
            for (int col = 0; col < COLS; col++) {
                String separator = lats.length() == 0 ? "" : ",";
                lats.append(separator).append(String.format(Locale.US, "%.3f", region.rowLatitude(row, ROWS)));
                lons.append(separator).append(String.format(Locale.US, "%.3f", region.colLongitude(col, COLS)));
            }
        }
        return BuildConfig.BASE_URL + "forecast?latitude=" + lats + "&longitude=" + lons
                + "&hourly=precipitation,snowfall&timeformat=unixtime&forecast_hours=" + getDays(context) * 24;
    }

    private static File cacheFile(Context context, RainRegion region) {
        File dir = new File(context.getCacheDir(), "rainmap");
        return new File(dir, region.key() + "_" + getDays(context) + "_snow.json");
    }

    private static void writeCache(File file, String json) {
        File dir = file.getParentFile();
        if (dir == null || (!dir.isDirectory() && !dir.mkdirs())) return;
        File[] files = dir.listFiles();
        if (files != null) {
            Arrays.sort(files, (a, b) -> Long.compare(b.lastModified(), a.lastModified()));
            for (int i = 0; i < files.length; i++) {
                if (i >= MAX_FILES || System.currentTimeMillis() - files[i].lastModified() > DELETE_AGE) files[i].delete();
            }
        }
        File temp = new File(dir, file.getName() + "." + Thread.currentThread().getId());
        try (FileOutputStream out = new FileOutputStream(temp)) {
            out.write(json.getBytes("UTF-8"));
        } catch (IOException e) {
            temp.delete();
            return;
        }
        if (!temp.renameTo(file)) temp.delete();
    }
}
