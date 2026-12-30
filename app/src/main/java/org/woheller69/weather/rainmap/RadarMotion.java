package org.woheller69.weather.rainmap;

/**
 * Estimates how the rain moves from one radar image to the next by comparing blocks of a reduced version of both.
 * Moving the images along the result allows to show the time in between without rain fading in and out at two places.
 */
class RadarMotion {
    static final int COLS = 12;  // mesh cells for drawing
    static final int ROWS = 8;
    private static final int[] COLORS = {0xC6C9B4, 0xA0A8B4, 0x808CB0, 0x5F73A7, 0x415B9E, 0x518BBB, 0x62BBD8, 0x6FD6E8,
            0x4BD690, 0x11D518, 0x0EB314, 0x0C9110, 0x09730C, 0x095E09, 0xFFE200, 0xFF8000, 0xFF0000, 0xC00000};  // weak to strong
    private static final int MAX_WIDTH = 125;   // of the reduced images, about 9 km per cell for the default region
    private static final int MAX_SHIFT = 14;    // cells per hour
    private static final int LOCAL_SHIFT = 4;   // allowed difference between a block and the whole image
    private static final int RADIUS = 11;       // of a block

    /** Movement of the mesh points in image pixels: x and y for each of (COLS + 1) * (ROWS + 1) points, row by row */
    final float[] shifts = new float[(COLS + 1) * (ROWS + 1) * 2];

    private final Grid from, to;

    /** Reduced image with the average rain strength of each cell */
    static class Grid {
        private final int width, height, cell;
        private final float[] values;

        Grid(int[] pixels, int imageWidth, int imageHeight) {
            cell = Math.max(1, (Math.max(imageWidth, imageHeight) + MAX_WIDTH - 1) / MAX_WIDTH);
            width = Math.max(1, imageWidth / cell);
            height = Math.max(1, imageHeight / cell);
            values = new float[width * height];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int sum = 0, count = 0;
                    for (int v = 0; v < cell; v += 2) {  // every second pixel is enough
                        for (int u = 0; u < cell; u += 2, count++) {
                            int color = pixels[(y * cell + v) * imageWidth + x * cell + u];
                            if (color != 0) sum += getStrength(color);
                        }
                    }
                    values[y * width + x] = sum / (float) count;
                }
            }
        }
    }

    /** Both images must have the same size */
    RadarMotion(Grid from, Grid to) {
        this.from = from;
        this.to = to;
        int[] all = findShift(from.width / 2, from.height / 2, Math.max(from.width, from.height), 0, 0, MAX_SHIFT);
        float[] raw = new float[shifts.length];
        for (int row = 0, i = 0; row <= ROWS; row++) {
            for (int col = 0; col <= COLS; col++) {
                int[] shift = findShift(col * (from.width - 1) / COLS, row * (from.height - 1) / ROWS, RADIUS, all[0], all[1], LOCAL_SHIFT);
                raw[i++] = shift[0] * from.cell;
                raw[i++] = shift[1] * from.cell;
            }
        }
        smooth(raw);
    }

    static int getStrength(int color) {
        if (color >>> 24 < 128) return 0;
        int best = 0, bestDistance = Integer.MAX_VALUE;
        for (int i = 0; i < COLORS.length; i++) {
            int r = (color >> 16 & 255) - (COLORS[i] >> 16 & 255);
            int g = (color >> 8 & 255) - (COLORS[i] >> 8 & 255);
            int b = (color & 255) - (COLORS[i] & 255);
            int distance = r * r + g * g + b * b;
            if (distance < bestDistance) {
                bestDistance = distance;
                best = i + 1;
            }
        }
        return best;
    }

    /** Best match for a block, prefers shifts close to the given one. Areas without rain keep it. */
    private int[] findShift(int centerX, int centerY, int radius, int startX, int startY, int range) {
        int[] best = {startX, startY};
        float bestError = getError(centerX, centerY, radius, startX, startY);
        if (bestError == 0) return best;
        for (int step = 2; step > 0; step--) {  // every second shift, then the neighbours of the best one
            int middleX = step == 2 ? startX : best[0];
            int middleY = step == 2 ? startY : best[1];
            int reach = step == 2 ? range : 1;
            for (int dy = middleY - reach; dy <= middleY + reach; dy += step) {
                for (int dx = middleX - reach; dx <= middleX + reach; dx += step) {
                    int distance = (dx - startX) * (dx - startX) + (dy - startY) * (dy - startY);
                    float error = getError(centerX, centerY, radius, dx, dy) + 0.004f * distance;
                    if (error < bestError) {
                        bestError = error;
                        best[0] = dx;
                        best[1] = dy;
                    }
                }
            }
        }
        return best;
    }

    /** Mean difference of the block and its shifted counterpart, half of the shift is applied to each image */
    private float getError(int centerX, int centerY, int radius, int dx, int dy) {
        final int width = from.width, height = from.height;
        final float[] a = from.values, b = to.values;
        int fromX = dx / 2, fromY = dy / 2;
        int toX = dx - fromX, toY = dy - fromY;
        int x0 = Math.max(centerX - radius, Math.max(fromX, -toX));
        int x1 = Math.min(centerX + radius, width - 1 + Math.min(fromX, -toX));
        int y0 = Math.max(centerY - radius, Math.max(fromY, -toY));
        int y1 = Math.min(centerY + radius, height - 1 + Math.min(fromY, -toY));
        if (x1 < x0 || y1 < y0) return Float.MAX_VALUE;
        float sum = 0;
        int count = 0;
        for (int y = y0; y <= y1; y += 2) {  // every second cell is enough
            int i = (y - fromY) * width - fromX;
            int j = (y + toY) * width + toX;
            for (int x = x0; x <= x1; x += 2, count++) {
                float difference = a[i + x] - b[j + x];
                sum += difference < 0 ? -difference : difference;
            }
        }
        return sum / count;
    }

    private void smooth(float[] raw) {
        for (int row = 0, i = 0; row <= ROWS; row++) {
            for (int col = 0; col <= COLS; col++, i += 2) {
                float x = 0, y = 0, count = 0;
                for (int r = Math.max(0, row - 1); r <= Math.min(ROWS, row + 1); r++) {
                    for (int c = Math.max(0, col - 1); c <= Math.min(COLS, col + 1); c++) {
                        int k = (r * (COLS + 1) + c) * 2;
                        x += raw[k];
                        y += raw[k + 1];
                        count++;
                    }
                }
                shifts[i] = x / count;
                shifts[i + 1] = y / count;
            }
        }
    }
}
