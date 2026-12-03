package logflow.testing;

import logflow.model.LogRecord;

import java.time.Instant;
import java.util.Map;

/** Testler için kısa LogRecord üreticisi. */
public final class Records {

    private Records() {}

    public static LogRecord kayit(int status, String path) {
        return kayit(status, path, "2026-09-28T07:00:00Z");
    }

    public static LogRecord kayit(int status, String path, String zaman) {
        return new LogRecord(Instant.parse(zaman), "192.0.2.1", "GET", path, status, 100,
                "Mozilla/5.0 (X11; Linux x86_64)", Map.of(), "raw");
    }
}
