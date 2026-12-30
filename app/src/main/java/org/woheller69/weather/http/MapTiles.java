package org.woheller69.weather.http;

import android.content.Context;
import android.graphics.drawable.Drawable;
import android.os.SystemClock;

import org.osmdroid.config.Configuration;
import org.osmdroid.tileprovider.MapTileProviderBasic;
import org.osmdroid.tileprovider.modules.CantContinueException;
import org.osmdroid.tileprovider.modules.IFilesystemCache;
import org.osmdroid.tileprovider.modules.INetworkAvailablityCheck;
import org.osmdroid.tileprovider.modules.MapTileDownloader;
import org.osmdroid.tileprovider.modules.TileDownloader;
import org.osmdroid.tileprovider.tilesource.ITileSource;
import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;

import java.io.IOException;
import java.net.HttpURLConnection;
import java.net.URL;

/** Map tiles that report request limits. osmdroid does not tell why a tile is missing, so one of them is checked again. */
public class MapTiles extends MapTileProviderBasic {
    private static final long CHECK_INTERVAL = 60_000L;
    private static final long[] nextChecks = new long[ApiLimit.Service.values().length];

    public MapTiles(Context context, ITileSource source) {
        super(context.getApplicationContext(), source);
    }

    /** Called by the constructor of the super class */
    @Override
    protected MapTileDownloader createDownloaderProvider(INetworkAvailablityCheck networkCheck, ITileSource source) {
        MapTileDownloader downloader = super.createDownloaderProvider(networkCheck, source);
        downloader.setTileDownloader(new TileDownloader() {
            @Override
            public Drawable downloadTile(long index, IFilesystemCache cache, OnlineTileSourceBase source) throws CantContinueException {
                Drawable tile = super.downloadTile(index, cache, source);
                if (tile == null) check(source.getTileURLString(index));
                return tile;
            }
        });
        return downloader;
    }

    private static void check(String url) {
        ApiLimit.Service service = url.contains("openstreetmap.org") ? ApiLimit.Service.OPENSTREETMAP : ApiLimit.Service.RAINVIEWER;
        synchronized (nextChecks) {
            long now = SystemClock.elapsedRealtime();
            if (now < nextChecks[service.ordinal()]) return;
            nextChecks[service.ordinal()] = now + CHECK_INTERVAL;
        }
        try {
            HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
            connection.setConnectTimeout(10000);
            connection.setReadTimeout(10000);
            connection.setRequestProperty("User-Agent", Configuration.getInstance().getUserAgentValue());
            ApiLimit.report(service, connection.getResponseCode(), null);
            connection.disconnect();
        } catch (IOException e) {
            // no connection, not a limit
        }
    }
}
