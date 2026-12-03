package logflow.plugins;

import logflow.config.Params;
import logflow.config.SinkFactory;
import logflow.core.Sink;
import logflow.io.FileSink;

import java.nio.file.Path;

/** sink: { type: file, params: { path: output/errors.txt } } — üst klasör yoksa oluşturulur. */
public final class FileSinkFactory implements SinkFactory {

    @Override
    public String type() {
        return "file";
    }

    @Override
    public Sink<?> create(Params params) {
        return new FileSink(Path.of(params.requireString("path")));
    }
}
