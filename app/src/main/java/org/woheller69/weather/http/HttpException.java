package org.woheller69.weather.http;

import java.io.IOException;

/** The server has answered with an error */
public class HttpException extends IOException {
    public final int status;
    public final String body;

    public HttpException(int status, String body) {
        super("HTTP " + status + " " + body);
        this.status = status;
        this.body = body;
    }
}
