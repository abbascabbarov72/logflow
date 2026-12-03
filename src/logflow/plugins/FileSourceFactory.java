package logflow.plugins;

import logflow.config.Params;
import logflow.config.SourceFactory;
import logflow.core.Source;
import logflow.io.FileLineSource;

import java.nio.file.Files;
import java.nio.file.Path;

/** source: { type: file, params: { path: data/access-small.log } } */
public final class FileSourceFactory implements SourceFactory {

    @Override
    public String type() {
        return "file";
    }

    @Override
    public Class<?> outputType() {
        return String.class;
    }

    @Override
    public Source<?> create(Params params) {
        Path path = Path.of(params.requireString("path"));
        if (!Files.isRegularFile(path) || !Files.isReadable(path)) {
            throw params.error("kaynak dosyası bulunamadı veya okunamıyor: " + path
                    + " (çalışma klasörü: " + Path.of("").toAbsolutePath() + ")");
        }
        return new FileLineSource(path);
    }
}
