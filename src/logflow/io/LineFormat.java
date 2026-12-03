package logflow.io;

import logflow.model.LogRecord;

/** Sink'lerin ortak satır biçimi: LogRecord özel biçimde, diğer kayıtlar toString() ile. */
public final class LineFormat {

    private LineFormat() {}

    /** Örn: 2026-09-28T07:00:08Z 192.0.2.36 GET /products 200 24499B "curl/8.4.0" */
    public static String of(Object item) {
        if (item instanceof LogRecord r) {
            return r.timestamp() + " " + r.clientIp() + " " + r.method() + " " + r.path()
                    + " " + r.status() + " " + r.bytes() + "B \"" + r.userAgent() + "\"";
        }
        return String.valueOf(item);
    }
}
