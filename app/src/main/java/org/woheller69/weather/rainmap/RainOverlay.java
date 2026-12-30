package org.woheller69.weather.rainmap;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Point;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffXfermode;
import android.graphics.Rect;
import android.graphics.Region;

import org.osmdroid.util.GeoPoint;
import org.osmdroid.util.TileSystem;
import org.osmdroid.views.Projection;
import org.osmdroid.views.overlay.Overlay;

/**
 * Draws rain and snow of one point in time as a smoothed bitmap stretched over the map.
 * Where a simulated radar image is available for that time, it is shown instead.
 */
class RainOverlay extends Overlay {
    static final int RADAR_ALPHA = 140;
    private static final int SCALE = 8;  // bitmap pixels per grid cell
    private static final int WIDTH = (RainForecast.COLS - 1) * SCALE + 1;
    private static final int HEIGHT = (RainForecast.ROWS - 1) * SCALE + 1;
    private static final float MIN_RATE = 0.1f;  // mm/h
    private static final float MAX_RATE = 25;
    private static final int STEPS_PER_MM = 20;
    private static final int[] RAIN = createPalette(false);
    private static final int[] SNOW = createPalette(true);
    private static final float[] WEIGHTS = createWeights();

    private final Bitmap bitmap = Bitmap.createBitmap(WIDTH, HEIGHT, Bitmap.Config.ARGB_8888);
    private final int[] pixels = new int[WIDTH * HEIGHT];
    private final float[] amounts = new float[WIDTH * HEIGHT];
    private final float[] snowAmounts = new float[WIDTH * HEIGHT];
    private final float[] grid = new float[RainForecast.COLS * RainForecast.ROWS];
    private final float[] snowGrid = new float[RainForecast.COLS * RainForecast.ROWS];
    private final Paint paint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Point center = new Point();
    private final Rect target = new Rect();
    private final Paint radarPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final Rect radarTarget = new Rect();
    private RainForecast forecast;
    private HrrrRadar radar;
    private byte[] radarFrame;      // image for the current time, null if there is none
    private byte[] nextRadarFrame;  // image one hour later, if the time is between both
    private RadarMotion motion;     // between both images
    private float fraction;         // of the hour between both images
    private final byte[][] decodedFrames = new byte[2][];  // content of radarBitmaps
    private final Bitmap[] radarBitmaps = new Bitmap[2];
    private final Paint blendPaint = new Paint(Paint.FILTER_BITMAP_FLAG);
    private final float[] mesh = new float[(RadarMotion.COLS + 1) * (RadarMotion.ROWS + 1) * 2];
    private boolean visible = false;
    private boolean dirty = false;

    RainOverlay() {
        radarPaint.setAlpha(RADAR_ALPHA);
        blendPaint.setXfermode(new PorterDuffXfermode(PorterDuff.Mode.ADD));
    }

    void setRadar(HrrrRadar radar) {
        this.radar = radar;
    }

    void setForecast(RainForecast forecast) {
        this.forecast = forecast;
    }

    /** Returns false if there is no rain data for this time. */
    boolean setTime(long time) {
        visible = forecast != null && forecast.getGrid(time, grid, snowGrid);
        dirty = visible;
        long hour = time / HrrrRadar.HOUR * HrrrRadar.HOUR;
        motion = radar == null ? null : radar.getMotion(hour);
        nextRadarFrame = motion == null ? null : radar.getFrame(hour + HrrrRadar.HOUR);
        if (nextRadarFrame != null) {
            fraction = (time - hour) / (float) HrrrRadar.HOUR;
            radarFrame = radar.getFrame(hour);
        } else {
            radarFrame = radar == null ? null : radar.getFrame(time);
        }
        return visible || radarFrame != null;
    }

    /** Colors for precipitation in steps of 1/STEPS_PER_MM mm/h, weak precipitation is more transparent */
    private static int[] createPalette(boolean snow) {
        int[] palette = new int[(int) (MAX_RATE * STEPS_PER_MM) + 1];
        for (int i = (int) (MIN_RATE * STEPS_PER_MM); i < palette.length; i++) {
            float dbz = PrecipitationColors.toDbz(i / (float) STEPS_PER_MM);
            int alpha = Math.round(Math.max(0x80, Math.min(0xC0, 0x80 + (dbz - 7) * 2)));
            palette[i] = alpha << 24 | PrecipitationColors.get(dbz, snow);
        }
        return palette;
    }

    /** Smoothstep, gives round instead of diamond shaped cells */
    private static float[] createWeights() {
        float[] weights = new float[SCALE + 1];
        for (int i = 0; i <= SCALE; i++) {
            float f = i / (float) SCALE;
            weights[i] = f * f * (3 - 2 * f);
        }
        return weights;
    }

    private void render() {
        renderPrecipitation();
        for (float amount : snowGrid) {
            if (amount > 0) {
                renderSnow();
                break;
            }
        }
        bitmap.setPixels(pixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
    }

    /** Everything as rain. */
    private void renderPrecipitation() {
        final int last = RAIN.length - 1;
        interpolate(grid, amounts);
        for (int i = 0; i < pixels.length; i++) {
            int step = (int) (amounts[i] * STEPS_PER_MM);
            pixels[i] = RAIN[step < last ? step : last];
        }
    }

    /** Changes the color where at least half of the precipitation is snow */
    private void renderSnow() {
        final int last = SNOW.length - 1;
        interpolate(snowGrid, snowAmounts);
        for (int i = 0; i < pixels.length; i++) {
            if (snowAmounts[i] == 0 || snowAmounts[i] * 2 < amounts[i]) continue;
            int step = (int) (amounts[i] * STEPS_PER_MM);
            pixels[i] = SNOW[step < last ? step : last];
        }
    }

    /** From grid points to pixels */
    private static void interpolate(float[] grid, float[] result) {
        final int cols = RainForecast.COLS;
        int p = 0;
        for (int y = 0; y < HEIGHT; y++) {
            int row = Math.min(y / SCALE, RainForecast.ROWS - 2);
            float fy = WEIGHTS[y - row * SCALE];
            int i = row * cols;
            float left = grid[i] + (grid[i + cols] - grid[i]) * fy;
            for (int col = 0; col < cols - 1; col++) {
                i++;
                float right = grid[i] + (grid[i + cols] - grid[i]) * fy;
                for (int x = 0; x < SCALE; x++) result[p++] = left + (right - left) * WEIGHTS[x];
                left = right;
            }
            result[p++] = left;
        }
    }

    @Override
    public void draw(Canvas canvas, Projection projection) {
        canvas.save();
        if (radarFrame != null) drawRadar(canvas, projection);
        if (visible) drawForecast(canvas, projection);
        canvas.restore();
    }

    /** Afterwards only the area outside of the image can be drawn */
    private void drawRadar(Canvas canvas, Projection projection) {
        Bitmap image = decode(radarFrame, nextRadarFrame);
        Bitmap next = nextRadarFrame == null ? null : decode(nextRadarFrame, radarFrame);
        if (image == null) return;
        setTarget(radarTarget, projection, radar.region, radar.left, radar.top, radar.right, radar.bottom);
        if (next == null) {
            canvas.drawBitmap(image, null, radarTarget, radarPaint);
        } else {
            canvas.saveLayerAlpha(radarTarget.left, radarTarget.top, radarTarget.right, radarTarget.bottom, RADAR_ALPHA);
            canvas.clipRect(radarTarget);
            drawMoved(canvas, image, fraction, 1 - fraction);
            drawMoved(canvas, next, fraction - 1, fraction);
            canvas.restore();
        }
        canvas.clipRect(radarTarget, Region.Op.DIFFERENCE);
    }

    /** Draws an image moved along the given part of the way to the next one */
    private void drawMoved(Canvas canvas, Bitmap image, float way, float weight) {
        float scaleX = radarTarget.width() / (float) image.getWidth();
        float scaleY = radarTarget.height() / (float) image.getHeight();
        for (int row = 0, i = 0; row <= RadarMotion.ROWS; row++) {
            for (int col = 0; col <= RadarMotion.COLS; col++, i += 2) {
                mesh[i] = radarTarget.left + radarTarget.width() * col / (float) RadarMotion.COLS + motion.shifts[i] * way * scaleX;
                mesh[i + 1] = radarTarget.top + radarTarget.height() * row / (float) RadarMotion.ROWS + motion.shifts[i + 1] * way * scaleY;
            }
        }
        blendPaint.setAlpha(Math.round(255 * weight));
        canvas.drawBitmapMesh(image, RadarMotion.COLS, RadarMotion.ROWS, mesh, 0, null, 0, blendPaint);
    }

    /** Keeps the last two images, does not replace the other one that is needed at the same time */
    private Bitmap decode(byte[] frame, byte[] other) {
        for (int i = 0; i < 2; i++) if (decodedFrames[i] == frame) return radarBitmaps[i];
        int slot = decodedFrames[0] == other && other != null ? 1 : 0;
        decodedFrames[slot] = frame;
        radarBitmaps[slot] = BitmapFactory.decodeByteArray(frame, 0, frame.length);
        return radarBitmaps[slot];
    }

    private void drawForecast(Canvas canvas, Projection projection) {
        if (dirty) render();  //at most once per frame
        dirty = false;
        RainRegion region = forecast.region;
        setTarget(target, projection, region, -region.width / 2, region.height / 2, region.width / 2, -region.height / 2);
        canvas.drawBitmap(bitmap, null, target, paint);
    }

    /** Edges are degrees relative to the center of the region, so it also works across the date line */
    private void setTarget(Rect rect, Projection projection, RainRegion region, double left, double top, double right, double bottom) {
        projection.toPixels(new GeoPoint(region.lat, region.lon), center);
        double pixelsPerDegree = TileSystem.MapSize(projection.getZoomLevel()) / 360;
        rect.set(center.x + (int) Math.round(left * pixelsPerDegree), center.y - (int) Math.round(top * pixelsPerDegree),
                center.x + (int) Math.round(right * pixelsPerDegree), center.y - (int) Math.round(bottom * pixelsPerDegree));
    }
}
