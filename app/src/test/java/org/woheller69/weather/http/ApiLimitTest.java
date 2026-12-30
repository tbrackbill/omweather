package org.woheller69.weather.http;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.junit.Assert.fail;

import org.junit.Test;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.ServerSocket;
import java.net.Socket;

public class ApiLimitTest {
    private static final long HOUR = 3600_000L;

    @Test
    public void recognizesReasonsOfOpenMeteo() {
        assertEquals(ApiLimit.Limit.MINUTE, ApiLimit.getLimit(429, "{\"error\":true,\"reason\":\"Minutely API request limit exceeded. Please try again in one minute.\"}"));
        assertEquals(ApiLimit.Limit.HOUR, ApiLimit.getLimit(429, "Hourly API request limit exceeded. Please try again in the next hour."));
        assertEquals(ApiLimit.Limit.DAY, ApiLimit.getLimit(429, "Daily API request limit exceeded. Please try again tomorrow."));
        assertEquals(ApiLimit.Limit.UNKNOWN, ApiLimit.getLimit(429, "Too many concurrent requests"));
    }

    @Test
    public void otherServicesAndErrors() {
        assertEquals(ApiLimit.Limit.UNKNOWN, ApiLimit.getLimit(429, null));
        assertEquals(ApiLimit.Limit.BLOCKED, ApiLimit.getLimit(403, null));
        for (int status : new int[]{200, 304, 400, 404, 500, 502, 503}) assertNull(ApiLimit.getLimit(status, "limit exceeded"));
    }

    @Test
    public void limitsEndAtFullHourAndMidnightUtc() {
        long now = 20_000 * 24 * HOUR + 20 * HOUR + 1_234_567;
        assertEquals(20_000 * 24 * HOUR + 21 * HOUR + 60_000, ApiLimit.getEnd(ApiLimit.Limit.HOUR, now));
        assertEquals(20_001 * 24 * HOUR + 60_000, ApiLimit.getEnd(ApiLimit.Limit.DAY, now));
        assertEquals(now + 60_000, ApiLimit.getEnd(ApiLimit.Limit.MINUTE, now));
    }

    @Test
    public void downloadKeepsStatusAndReason() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            new Thread(() -> {
                try {
                    answer(server, "200 OK", "data");
                    answer(server, "429 Too Many Requests", "Daily API request limit exceeded.");
                } catch (IOException e) {
                    // test fails because of the missing answer
                }
            }).start();
            String url = "http://127.0.0.1:" + server.getLocalPort() + "/";
            assertEquals("data", new String(HttpDownload.get(url)));
            try {
                HttpDownload.get(url);
                fail();
            } catch (HttpException e) {
                assertEquals(429, e.status);
                assertTrue(e.body.startsWith("Daily"));
            }
        }
    }

    private static void answer(ServerSocket server, String status, String body) throws IOException {
        try (Socket socket = server.accept()) {
            BufferedReader in = new BufferedReader(new InputStreamReader(socket.getInputStream()));
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) ;
            socket.getOutputStream().write(("HTTP/1.1 " + status + "\r\nConnection: close\r\nContent-Length: " + body.length() + "\r\n\r\n" + body).getBytes());
        }
    }
}
