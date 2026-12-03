package logflow.cli;

import logflow.config.LoadedPipeline;
import logflow.core.PipelineBuilder;
import logflow.core.Sink;
import logflow.io.ConsoleSink;
import logflow.io.FileLineSource;
import logflow.io.FileSink;
import logflow.model.LogRecord;
import logflow.stage.Filters;
import logflow.stage.ParserStage;
import logflow.stage.PredicateFilterStage;
import logflow.stage.ProjectionStage;

import java.util.ArrayList;
import java.util.List;

/**
 * Artım 3'ün komut satırı bayraklarından (--min-status, --fields ...) pipeline kurar.
 * Artım 4'ten itibaren asıl yol yapılandırma dosyasıdır (--config); bu sınıf geriye uyumluluk içindir.
 */
public final class CliPipeline {

    private CliPipeline() {}

    /** @throws IllegalArgumentException geçersiz alan adı gibi kurulum hatalarında */
    public static LoadedPipeline assemble(CliOptions o) {
        List<Object> components = new ArrayList<>();
        ParserStage parser = new ParserStage();
        components.add(parser);

        PipelineBuilder<LogRecord> builder = PipelineBuilder.from(new FileLineSource(o.input())).via(parser);
        if (o.minStatus() != null) {
            builder = builder.via(add(components, new PredicateFilterStage("min-status", Filters.minStatus(o.minStatus()))));
        }
        if (o.pathPrefix() != null) {
            builder = builder.via(add(components, new PredicateFilterStage("path-prefix", Filters.pathPrefix(o.pathPrefix()))));
        }
        if (o.since() != null || o.until() != null) {
            builder = builder.via(add(components, new PredicateFilterStage("zaman-aralığı", Filters.between(o.since(), o.until()))));
        }
        PipelineBuilder<?> last = o.fields().isEmpty() ? builder
                : builder.via(new ProjectionStage(o.fields().toArray(String[]::new)));

        Sink<Object> sink = o.output() == null ? new ConsoleSink() : new FileSink(o.output());
        components.add(sink);
        return new LoadedPipeline("komut-satırı", last.to(sink), components);
    }

    private static <T> T add(List<Object> components, T component) {
        components.add(component);
        return component;
    }
}
