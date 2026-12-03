package logflow.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Source -> Stage* -> Sink zinciri.
 * Stage'ler sıralı bir listede tutulur; run() kayıtları kaynaktan sink'e iter.
 * Tip uyumu from(...).then(...).to(...) kurucusu ile derleme zamanında denetlenir.
 */
public final class Pipeline {

    private final Source<?> source;
    private final List<Stage<?, ?>> stages;
    private final Sink<?> sink;

    private Pipeline(Source<?> source, List<Stage<?, ?>> stages, Sink<?> sink) {
        this.source = source;
        this.stages = List.copyOf(stages);
        this.sink = sink;
    }

    public static <T> Builder<T> from(Source<T> source) {
        return new Builder<>(source, new ArrayList<>());
    }

    public int stageCount() {
        return stages.size();
    }

    /** Stage'leri açar, kayıtları iter, sonunda stage'leri ters sırada kapatır. */
    @SuppressWarnings("unchecked")
    public void run() {
        for (Stage<?, ?> s : stages) {
            s.open();
        }
        try {
            Emitter<Object> next = ((Sink<Object>) sink)::consume;
            for (int i = stages.size() - 1; i >= 0; i--) {
                Stage<Object, Object> stage = (Stage<Object, Object>) stages.get(i);
                Emitter<Object> downstream = next;
                next = item -> {
                    try {
                        stage.process(item, downstream);
                    } catch (StageException e) {
                        throw new PipelineException(
                                "Stage hatası: " + stage.getClass().getSimpleName(), e);
                    }
                };
            }
            ((Source<Object>) source).produce(next);
        } finally {
            for (int i = stages.size() - 1; i >= 0; i--) {
                stages.get(i).close();
            }
        }
    }

    /** Tip güvenli kurucu: T, zincirin o noktasındaki kayıt tipidir. */
    public static final class Builder<T> {
        private final Source<?> source;
        private final List<Stage<?, ?>> stages;

        private Builder(Source<?> source, List<Stage<?, ?>> stages) {
            this.source = source;
            this.stages = stages;
        }

        public <R> Builder<R> then(Stage<? super T, R> stage) {
            List<Stage<?, ?>> copy = new ArrayList<>(stages);
            copy.add(stage);
            return new Builder<>(source, copy);
        }

        public Pipeline to(Sink<? super T> sink) {
            return new Pipeline(source, stages, sink);
        }
    }
}
