package org.woheller69.weather.http;

import org.woheller69.weather.BuildConfig;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/** Blocking download for background threads. Connections stay open, so that they can be used for the next request. */
public class HttpDownload {
    private static final int CONNECT_TIMEOUT = 20000;  // lost attempts are repeated by the system after 1, 3, 7 and 15 s
    private static final int READ_TIMEOUT = 15000;

    /** @throws HttpException if the server does not answer with status 200 */
    public static byte[] get(String url) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) new URL(url).openConnection();
        connection.setConnectTimeout(CONNECT_TIMEOUT);
        connection.setReadTimeout(READ_TIMEOUT);
        connection.setRequestProperty("User-Agent", BuildConfig.APPLICATION_ID + "/" + BuildConfig.VERSION_NAME);
        int status = connection.getResponseCode();
        if (status != 200) throw new HttpException(status, new String(readAll(connection.getErrorStream()), "UTF-8"));
        return readAll(connection.getInputStream());
    }

    public static byte[] readAll(InputStream stream) throws IOException {
        if (stream == null) return new byte[0];
        try (InputStream in = stream) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[16384];
            int n;
            while ((n = in.read(buffer)) > 0) out.write(buffer, 0, n);
            return out.toByteArray();
        }
    }
}
