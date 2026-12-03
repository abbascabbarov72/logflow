package logflow.io;

import logflow.core.Sink;

import java.io.PrintStream;

/** Gelen her kaydı konsola bir satır olarak yazar. */
public final class ConsoleSink implements Sink<Object> {

    private final PrintStream out;
    private int count;

    public ConsoleSink() {
        this(System.out);
    }

    public ConsoleSink(PrintStream out) {
        this.out = out;
    }

    @Override
    public void consume(Object item) {
        out.println(item);
        count++;
    }

    public int count() {
        return count;
    }
}
