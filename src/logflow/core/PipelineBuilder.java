package logflow.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Akıcı (fluent) pipeline kurucusu.
 *
 * <pre>
 * Pipeline p = PipelineBuilder.from(new FileLineSource(in))
 *     .onSourceError(ErrorPolicy.deadLetter())
 *     .via("parse", new ParserStage(), ErrorPolicy.deadLetter())
 *     .via(new PredicateFilterStage(r -&gt; r.status() &gt;= 400))
 *     .deadLetterTo(new FileSink(dlq))
 *     .to(new FileSink(out));
 * </pre>
 *
 * T, zincirin o noktasında akan kayıt tipidir; uyumsuz bir stage eklemek derleme hatasıdır.
 * Her çağrı yeni bir builder döndürür (değişmez), bu yüzden ara builder'lar güvenle dallandırılabilir.
 * Politika verilmeyen aşamalar {@link Pipeline#DEFAULT_POLICY} (fail_fast) kullanır.
 */
public final class PipelineBuilder<T> {

    private final Source<?> source;
    private final ErrorPolicy sourcePolicy;
    private final List<Pipeline.Step> steps;
    private final Sink<? super FailedRecord> deadLetter;

    private PipelineBuilder(Source<?> source, ErrorPolicy sourcePolicy, List<Pipeline.Step> steps,
                            Sink<? super FailedRecord> deadLetter) {
        this.source = source;
        this.sourcePolicy = sourcePolicy;
        this.steps = steps;
        this.deadLetter = deadLetter;
    }

    public static <T> PipelineBuilder<T> from(Source<T> source) {
        return new PipelineBuilder<>(Objects.requireNonNull(source, "source"), Pipeline.DEFAULT_POLICY, List.of(), null);
    }

    public <R> PipelineBuilder<R> via(Stage<? super T, R> stage) {
        return via(stage, Pipeline.DEFAULT_POLICY);
    }

    public <R> PipelineBuilder<R> via(Stage<? super T, R> stage, ErrorPolicy policy) {
        return via(Pipeline.defaultName(Objects.requireNonNull(stage, "stage"), steps.size()), stage, policy);
    }

    public <R> PipelineBuilder<R> via(String name, Stage<? super T, R> stage, ErrorPolicy policy) {
        List<Pipeline.Step> copy = new ArrayList<>(steps);
        copy.add(new Pipeline.Step(name, stage, policy));
        return new PipelineBuilder<>(source, sourcePolicy, List.copyOf(copy), deadLetter);
    }

    /** Kaynağın reddettiği girdiler (ör. geçersiz UTF-8) için politika. */
    public PipelineBuilder<T> onSourceError(ErrorPolicy policy) {
        return new PipelineBuilder<>(source, Objects.requireNonNull(policy, "policy"), steps, deadLetter);
    }

    /** dead_letter politikasının kullandığı ikincil hedef. */
    public PipelineBuilder<T> deadLetterTo(Sink<? super FailedRecord> sink) {
        return new PipelineBuilder<>(source, sourcePolicy, steps, Objects.requireNonNull(sink, "sink"));
    }

    /** @throws IllegalArgumentException bir politika dead_letter ama dead-letter hedefi yoksa */
    public Pipeline to(Sink<? super T> sink) {
        return new Pipeline(source, sourcePolicy, steps, Objects.requireNonNull(sink, "sink"), deadLetter);
    }
}
