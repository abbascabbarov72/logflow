package logflow.plugins;

import logflow.config.Params;
import logflow.config.SinkFactory;
import logflow.core.Sink;
import logflow.io.ConsoleSink;

/** sink: { type: console } — parametre almaz. */
public final class ConsoleSinkFactory implements SinkFactory {

    @Override
    public String type() {
        return "console";
    }

    @Override
    public Sink<?> create(Params params) {
        return new ConsoleSink();
    }
}
