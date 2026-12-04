package logflow.cli;

import logflow.config.LoadedPipeline;
import logflow.core.ErrorPolicy;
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
import logflow.stage.ValidationStage;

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
        FileLineSource source = new FileLineSource(o.input());
        ValidationStage validation = ValidationStage.defaults();
        components.add(source);
        components.add(validation);

        // Komut satırı yolunda dead-letter hedefi yok: bozuk satırlar Artım 3'teki gibi atlanır ve SAYILIR
        // (çalışma özetinde görünür). Dead-letter için --config ile bir yapılandırma dosyası kullanın.
        PipelineBuilder<LogRecord> builder = PipelineBuilder.from(source)
                .onSourceError(ErrorPolicy.skip())
                .via("parse", new ParserStage(), ErrorPolicy.skip())
                .via("validate", validation, ErrorPolicy.skip());
        if (o.minStatus() != null) {
            builder = builder.via("min-status", add(components, new PredicateFilterStage("min-status", Filters.minStatus(o.minStatus()))), ErrorPolicy.failFast());
        }
        if (o.pathPrefix() != null) {
            builder = builder.via("path-prefix", add(components, new PredicateFilterStage("path-prefix", Filters.pathPrefix(o.pathPrefix()))), ErrorPolicy.failFast());
        }
        if (o.since() != null || o.until() != null) {
            builder = builder.via("zaman-aralığı", add(components, new PredicateFilterStage("zaman-aralığı", Filters.between(o.since(), o.until()))), ErrorPolicy.failFast());
        }
        PipelineBuilder<?> last = o.fields().isEmpty() ? builder
                : builder.via("project", new ProjectionStage(o.fields().toArray(String[]::new)), ErrorPolicy.failFast());

        Sink<Object> sink = o.output() == null ? new ConsoleSink() : new FileSink(o.output());
        components.add(sink);
        return new LoadedPipeline("komut-satırı", last.to(sink), components);
    }

    private static <T> T add(List<Object> components, T component) {
        components.add(component);
        return component;
    }
}
