package org.woheller69.weather.rainmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class RainRegionTest {
    private static final double[][] CITIES = {{47.6, -122.3}, {25.8, -80.2}, {-18.1, 178.4}, {-13.8, -171.8}, {78.2, 15.6}, {-54.8, -68.3}, {0, 0.1}};

    /** Card sizes as degrees at zoom 6: phone, small phone, landscape, tablet */
    private static final double[][] VIEWS = {{8.6, 5.2}, {6.9, 4}, {18.7, 2.9}, {17, 14}};

    @Test
    public void coversViewAtEveryZoomAndPosition() {
        for (double[] city : CITIES) for (double[] view : VIEWS) {
            for (double zoom = 4; zoom <= 11; zoom += 0.1) {
                double scale = Math.pow(2, 6 - zoom);
                for (double dLat = -12; dLat <= 12; dLat += 3.7) for (double dLon = -30; dLon <= 30; dLon += 7.3) {
                    double lat = Math.max(-84, Math.min(84, city[0] + dLat));
                    double lon = city[1] + dLon;
                    RainRegion region = RainRegion.forView(lat, lon, view[0] * scale, view[1] * scale, city[0], city[1]);
                    assertTrue("zoom " + zoom + " at " + lat + "/" + lon, region.covers(lat, lon, view[0] * scale, view[1] * scale));
                }
            }
        }
    }

    @Test
    public void initialPhoneViewUsesPrefetchedRegion() {
        RainRegion region = RainRegion.forView(47.6, -122.3, 8.6, 5.2, 47.6, -122.3);
        assertEquals(RainRegion.forCity(47.6, -122.3).key(), region.key());
    }

    @Test
    public void zoomingInGivesMoreDetailUpToLimit() {
        assertEquals(5, RainRegion.forView(47.6, -122.3, 4.3, 2.6, 47.6, -122.3).width, 0);
        assertEquals(1.25, RainRegion.forView(47.6, -122.3, 0.2, 0.1, 47.6, -122.3).width, 0);
    }

    @Test
    public void nearbyViewsShareRegion() {
        String key = RainRegion.forView(30.01, 10.01, 8.6, 5.2, 47.6, -122.3).key();
        assertEquals(key, RainRegion.forView(30.03, 10.05, 8.6, 5.2, 47.6, -122.3).key());
        assertNotEquals(key, RainRegion.forView(35, 10, 8.6, 5.2, 47.6, -122.3).key());
    }

    @Test
    public void gridPointsAreValidCoordinates() {
        for (double[] city : CITIES) for (double width : new double[]{1, 8, 60, 120}) {
            RainRegion region = RainRegion.forView(city[0], city[1], width, width * 0.6, city[0], city[1]);
            for (int i = 0; i < 14; i++) assertTrue(Math.abs(region.colLongitude(i, 14)) <= 180);
            for (int i = 0; i < 10; i++) assertTrue(Math.abs(region.rowLatitude(i, 10)) < 90);
            assertTrue(region.rowLatitude(0, 10) > region.rowLatitude(9, 10));
        }
    }
}
