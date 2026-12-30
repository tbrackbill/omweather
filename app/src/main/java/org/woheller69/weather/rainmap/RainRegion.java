package org.woheller69.weather.rainmap;

import java.util.Locale;

/**
 * Map area covered by one {@link RainForecast}. Heights are in "Mercator degrees", which have the same size on the
 * map as degrees of longitude. The number of grid points is fixed, so a smaller region has more detail.
 */
class RainRegion {
    private static final double ASPECT = 0.7;       // height / width
    private static final double DEFAULT_SPAN = 10;  // covers the initial view of a city on a phone
    private static final double MIN_SPAN = 1.25;    // 0.1 degrees between points, weather models are not much finer
    private static final double MAX_SPAN = 160;
    private static final int SNAP = 16;             // centers are aligned, so that nearby views share a download

    final double lat, lon, width, height;

    private RainRegion(double lat, double lon, double width) {
        this.lat = lat;
        this.lon = lon;
        this.width = width;
        this.height = width * ASPECT;
    }

    static RainRegion forCity(double lat, double lon) {
        return new RainRegion(lat, lon, DEFAULT_SPAN);
    }

    /** Smallest region for a view, centered on the city if possible */
    static RainRegion forView(double lat, double lon, double viewWidth, double viewHeight, double cityLat, double cityLon) {
        double needed = Math.max(viewWidth, viewHeight / ASPECT) * (1 + 1.1 / SNAP);
        double width = DEFAULT_SPAN;
        while (width < needed && width < MAX_SPAN) width *= 2;
        while (width / 2 >= needed && width / 2 >= MIN_SPAN) width /= 2;

        RainRegion city = new RainRegion(cityLat, cityLon, width);
        if (city.covers(lat, lon, viewWidth, viewHeight)) return city;
        double stepX = width / SNAP;
        double stepY = width * ASPECT / SNAP;
        return new RainRegion(toLatitude(Math.round(toMercator(lat) / stepY) * stepY),
                normalize(Math.round(lon / stepX) * stepX), width);
    }

    boolean covers(double viewLat, double viewLon, double viewWidth, double viewHeight) {
        return Math.abs(normalize(viewLon - lon)) + viewWidth / 2 <= width / 2 + 1e-6
                && Math.abs(toMercator(viewLat) - toMercator(lat)) + viewHeight / 2 <= height / 2 + 1e-6;
    }

    double rowLatitude(int row, int rows) {
        return toLatitude(toMercator(lat) + height * (0.5 - row / (double) (rows - 1)));
    }

    double colLongitude(int col, int cols) {
        return normalize(lon + width * (col / (double) (cols - 1) - 0.5));
    }

    String key() {
        return String.format(Locale.US, "%.3f_%.3f_%.2f", lat, lon, width);
    }

    static double normalize(double lon) {
        while (lon > 180) lon -= 360;
        while (lon < -180) lon += 360;
        return lon;
    }

    static double toMercator(double lat) {
        double limited = Math.max(-85, Math.min(85, lat));
        return Math.toDegrees(Math.log(Math.tan(Math.PI / 4 + Math.toRadians(limited) / 2)));
    }

    private static double toLatitude(double mercator) {
        return Math.toDegrees(2 * Math.atan(Math.exp(Math.toRadians(mercator))) - Math.PI / 2);
    }
}
