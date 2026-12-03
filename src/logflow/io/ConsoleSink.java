package logflow.io;

import logflow.core.Sink;
import logflow.core.Summarizable;

import java.io.PrintStream;

/** Her kaydı okunabilir, tek satırlık bir biçimde konsola yazar. */
public final class ConsoleSink implements Sink<Object>, Summarizable {

    private final PrintStream out;
    private long count;

    public ConsoleSink() {
        this(System.out);
    }

    public ConsoleSink(PrintStream out) {
        this.out = out;
    }

    @Override
    public void consume(Object item) {
        out.println(LineFormat.of(item));
        count++;
    }

    @Override
    public void close() {
        out.flush();
    }

    public long count() {
        return count;
    }

    @Override
    public String summary() {
        return count + " kayıt yazdırıldı";
    }
}
