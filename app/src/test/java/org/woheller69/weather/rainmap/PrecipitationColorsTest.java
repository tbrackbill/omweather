package org.woheller69.weather.rainmap;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PrecipitationColorsTest {
    @Test
    public void liveRadarKeepsTypeStrengthAndTransparency() {
        // colors of RainViewer: dry, 30 dBZ rain, 30 dBZ snow, 40 dBZ rain, weak rain and weak snow (transparent)
        int[] pixels = {0, 0xFF005588, 0xFF4F8FFF, 0xFFFFAA00, 0x82B6A97E, 0x7FC7FFFF};
        PrecipitationColors.convertLive(pixels);
        assertEquals(0, pixels[0]);
        assertEquals(0xFF000000 | PrecipitationColors.get(30, false), pixels[1]);
        assertEquals(0xFF000000 | PrecipitationColors.get(30, true), pixels[2]);
        assertEquals(0xFF000000 | PrecipitationColors.get(40, false), pixels[3]);
        assertEquals(0x82000000 | PrecipitationColors.get(8, false), pixels[4]);
        assertEquals(0x7F000000 | PrecipitationColors.get(0, true), pixels[5]);
    }

    @Test
    public void strengthDoesNotDependOnType() {
        PrecipitationColors.Strengths strengths = new PrecipitationColors.Strengths();
        assertEquals(0, strengths.get(0));
        for (float dbz = 0; dbz <= 50; dbz += 2.5f) {
            int expected = Math.round(dbz / 2.5f) + 1;
            assertEquals(expected, strengths.get(0xFF000000 | PrecipitationColors.get(dbz, false)));
            assertEquals(expected, strengths.get(0xFF000000 | PrecipitationColors.get(dbz, true)));
        }
    }

    @Test
    public void strongerRateIsStrongerColor() {
        assertEquals(23, PrecipitationColors.toDbz(1), 0.1);
        assertTrue(PrecipitationColors.toDbz(5) > PrecipitationColors.toDbz(1));
    }
}
