package logflow.io;

import logflow.core.Sink;
import logflow.model.LogRecord;

import java.io.PrintStream;

/** Her LogRecord'u okunabilir, tek satırlık bir biçimde konsola yazar. */
public final class ConsoleSink implements Sink<LogRecord> {

    private final PrintStream out;
    private int count;

    public ConsoleSink() {
        this(System.out);
    }

    public ConsoleSink(PrintStream out) {
        this.out = out;
    }

    @Override
    public void consume(LogRecord r) {
        out.println(format(r));
        count++;
    }

    /** Örn: 2026-09-28T07:00:08Z 192.0.2.36 GET /products 200 24499B "curl/8.4.0" */
    public static String format(LogRecord r) {
        return r.timestamp() + " " + r.clientIp() + " " + r.method() + " " + r.path()
                + " " + r.status() + " " + r.bytes() + "B \"" + r.userAgent() + "\"";
    }

    public int count() {
        return count;
    }
}
