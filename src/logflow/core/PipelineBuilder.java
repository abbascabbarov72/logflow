package logflow.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Akıcı (fluent) pipeline kurucusu.
 *
 * <pre>
 * Pipeline p = PipelineBuilder.from(new FileLineSource(in))
 *     .via(new ParserStage())
 *     .via(new PredicateFilterStage(r -&gt; r.status() &gt;= 400))
 *     .via(new ProjectionStage("timestamp", "clientIp", "status", "path"))
 *     .to(new FileSink(out));
 * </pre>
 *
 * T, zincirin o noktasında akan kayıt tipidir; uyumsuz bir stage eklemek derleme hatasıdır.
 * Her via() çağrısı yeni bir builder döndürür (değişmez), bu yüzden ara builder'lar
 * güvenle dallandırılabilir.
 */
public final class PipelineBuilder<T> {

    private final Source<?> source;
    private final List<Stage<?, ?>> stages;

    private PipelineBuilder(Source<?> source, List<Stage<?, ?>> stages) {
        this.source = source;
        this.stages = stages;
    }

    public static <T> PipelineBuilder<T> from(Source<T> source) {
        return new PipelineBuilder<>(Objects.requireNonNull(source, "source"), List.of());
    }

    public <R> PipelineBuilder<R> via(Stage<? super T, R> stage) {
        List<Stage<?, ?>> copy = new ArrayList<>(stages);
        copy.add(Objects.requireNonNull(stage, "stage"));
        return new PipelineBuilder<>(source, List.copyOf(copy));
    }

    public Pipeline to(Sink<? super T> sink) {
        return new Pipeline(source, stages, Objects.requireNonNull(sink, "sink"));
    }
}
