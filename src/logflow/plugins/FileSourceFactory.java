package logflow.plugins;

import logflow.config.Params;
import logflow.config.SourceFactory;
import logflow.core.Source;
import logflow.io.FileLineSource;

import java.nio.file.Files;
import java.nio.file.Path;

/**
 * source: { type: file, params: { path: data/access-small.log, maxLineBytes: 8192, commentPrefix: "#" } }
 * maxLineBytes ve commentPrefix isteğe bağlıdır (commentPrefix: "" yorum desteğini kapatır).
 */
public final class FileSourceFactory implements SourceFactory {

    /** Tek satır için üst sınır (16 MiB): satır arabelleği bu kadar bellek ayırır. */
    static final long MAX_LINE_LIMIT = 16L * 1024 * 1024;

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
        long max = params.optionalLong("maxLineBytes", FileLineSource.DEFAULT_MAX_LINE_BYTES);
        if (max < 1 || max > MAX_LINE_LIMIT) {
            throw params.error("'maxLineBytes' 1.." + MAX_LINE_LIMIT + " aralığında olmalı, " + max + " verildi");
        }
        String comment = params.optionalStringAllowEmpty("commentPrefix", FileLineSource.DEFAULT_COMMENT_PREFIX);
        return new FileLineSource(path, (int) max, comment);
    }
}
