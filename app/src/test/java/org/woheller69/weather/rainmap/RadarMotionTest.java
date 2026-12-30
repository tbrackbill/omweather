package org.woheller69.weather.rainmap;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

public class RadarMotionTest {
    private static final int WIDTH = 500;
    private static final int HEIGHT = 350;

    /** Some rain cells of different size */
    private static int[] image(int width, int height, int dx, int dy) {
        int[] pixels = new int[width * height];
        for (int n = 0; n < 40; n++) {
            int cx = n * 97 % 700 - 100 + dx, cy = n * 61 % 550 - 100 + dy, size = 8 + n % 5 * 5;
            for (int y = Math.max(0, cy - size); y < Math.min(height, cy + size); y++) {
                for (int x = Math.max(0, cx - size); x < Math.min(width, cx + size); x++) pixels[y * width + x] = 0xFF11D518;
            }
        }
        return pixels;
    }

    private static RadarMotion motion(int[] from, int[] to, int width, int height) {
        return new RadarMotion(new RadarMotion.Grid(from, width, height), new RadarMotion.Grid(to, width, height));
    }

    private static void check(int dx, int dy) {
        float[] shifts = motion(image(WIDTH, HEIGHT, 0, 0), image(WIDTH, HEIGHT, dx, dy), WIDTH, HEIGHT).shifts;
        for (int i = 0; i < shifts.length; i += 2) {
            assertEquals("x", dx, shifts[i], 5);
            assertEquals("y", dy, shifts[i + 1], 5);
        }
    }

    @Test
    public void findsMovement() {
        check(0, 0);
        check(24, -16);
        check(-40, 12);
    }

    @Test
    public void dryImagesDoNotMove() {
        int[] dry = new int[WIDTH * HEIGHT];
        for (float shift : motion(dry, dry, WIDTH, HEIGHT).shifts) assertEquals(0, shift, 0);
    }

    @Test
    public void appearingRainDoesNotFail() {
        for (float shift : motion(new int[WIDTH * HEIGHT], image(WIDTH, HEIGHT, 0, 0), WIDTH, HEIGHT).shifts) {
            assertEquals(0, shift, 80);
        }
    }

    @Test
    public void worksForNarrowImagesAtTheEdgeOfTheCoveredArea() {
        motion(new int[6 * 350], new int[6 * 350], 6, 350);
        motion(image(500, 6, 0, 0), image(500, 6, 4, 0), 500, 6);
    }
}
