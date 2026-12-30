package org.woheller69.weather.rainmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.HashSet;
import java.util.Set;

public class HrrrRadarTest {
    private static final long HOUR = 3600_000L;

    private static double[] bbox(HrrrRadar radar) {
        String[] parts = radar.imageUrl(60).replaceAll(".*BBOX=([^&]*)&.*", "$1").split(",");
        double[] degrees = new double[4];
        for (int i = 0; i < 4; i++) degrees[i] = Double.parseDouble(parts[i]) * 180 / 20037508.34;
        return degrees;
    }

    @Test
    public void onlyAvailableInTheUs() {
        assertNotNull(HrrrRadar.forRegion(RainRegion.forCity(47.6, -122.3)));
        assertNotNull(HrrrRadar.forRegion(RainRegion.forCity(25.8, -80.2)));
        assertNull(HrrrRadar.forRegion(RainRegion.forCity(52.5, 13.4)));
        assertNull(HrrrRadar.forRegion(RainRegion.forCity(61.2, -149.9)));
        assertNull(HrrrRadar.forRegion(RainRegion.forCity(-18.1, 178.4)));
    }

    @Test
    public void inlandRegionIsFullyCovered() {
        HrrrRadar radar = HrrrRadar.forRegion(RainRegion.forCity(39.7, -95));
        assertEquals(-5, radar.left, 1e-9);
        assertEquals(5, radar.right, 1e-9);
        assertEquals(3.5, radar.top, 1e-9);
        assertEquals(-3.5, radar.bottom, 1e-9);
        assertTrue(radar.imageUrl(60).contains("refd_0060"));
        assertTrue(radar.imageUrl(60).contains("WIDTH=500&HEIGHT=350"));
    }

    @Test
    public void imageIsClippedToCoveredArea() {
        HrrrRadar radar = HrrrRadar.forRegion(RainRegion.forCity(47.6, -122.3));
        assertEquals(-126 + 122.3, radar.left, 1e-4);
        assertEquals(-126, bbox(radar)[0], 1e-3);
        assertEquals(-117.3, bbox(radar)[2], 1e-3);
    }

    @Test
    public void worksFromOtherSideOfDateLine() {
        RainRegion region = RainRegion.forView(30, 175, 150, 80, 30, 175);
        HrrrRadar radar = HrrrRadar.forRegion(region);
        assertEquals(-126 + 360 - 175, radar.left, 1e-4);
        assertEquals(-126, bbox(radar)[0], 1e-3);
        assertTrue(bbox(radar)[2] <= -65 + 1e-3);
    }

    @Test
    public void loadsClosestHourFirstUntilEndOfRun() {
        long run = 1_000_000 * HOUR;
        long now = run + 2 * HOUR + HOUR / 2;
        Set<Long> loaded = new HashSet<>();
        assertEquals(run + 7 * HOUR, HrrrRadar.findNext(run + 7 * HOUR + 1000, now, run, loaded));
        long next;
        while ((next = HrrrRadar.findNext(run + 7 * HOUR, now, run, loaded)) >= 0) assertTrue(loaded.add(next));
        assertEquals(17, loaded.size());  // 2 to 18 hours after the start of the run
        assertTrue(loaded.contains(run + 18 * HOUR));
        assertEquals(-1, HrrrRadar.findNext(run + 30 * HOUR, run + 30 * HOUR, run, new HashSet<>()));
    }
}
