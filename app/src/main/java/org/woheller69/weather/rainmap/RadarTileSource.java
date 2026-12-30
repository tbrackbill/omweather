package org.woheller69.weather.rainmap;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.drawable.Drawable;

import org.osmdroid.tileprovider.ReusableBitmapDrawable;
import org.osmdroid.tileprovider.tilesource.XYTileSource;

import java.io.InputStream;

/** Live radar of RainViewer in the {@link PrecipitationColors} */
public class RadarTileSource extends XYTileSource {

    /** @param url host and path of the radar frame */
    public RadarTileSource(long time, int maxZoom, String url) {
        super("R" + time, 1, maxZoom, 256, "/2/1_1.png", new String[]{url + "/256/"});  // color scheme 2, smooth, snow
    }

    @Override
    public Drawable getDrawable(String path) {
        return convert(BitmapFactory.decodeFile(path, getOptions()));
    }

    @Override
    public Drawable getDrawable(InputStream in) {
        return convert(BitmapFactory.decodeStream(in, null, getOptions()));
    }

    private static BitmapFactory.Options getOptions() {
        BitmapFactory.Options options = new BitmapFactory.Options();
        options.inPremultiplied = false;  // keeps the exact colors
        return options;
    }

    private static Drawable convert(Bitmap tile) {
        if (tile == null) return null;
        int width = tile.getWidth(), height = tile.getHeight();
        int[] pixels = new int[width * height];
        tile.getPixels(pixels, 0, width, 0, 0, width, height);
        PrecipitationColors.convertLive(pixels);
        return new ReusableBitmapDrawable(Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888));
    }
}
