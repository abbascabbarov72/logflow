package logflow.core;

import java.util.List;

/**
 * Source -> Stage* -> Sink zinciri.
 * Stage'ler sıralı bir listede tutulur; run() kayıtları kaynaktan sink'e iter.
 * Kurulum {@link PipelineBuilder} ile yapılır (from(...).via(...).to(...)).
 */
public final class Pipeline {

    private final Source<?> source;
    private final List<Stage<?, ?>> stages;
    private final Sink<?> sink;

    Pipeline(Source<?> source, List<Stage<?, ?>> stages, Sink<?> sink) {
        this.source = source;
        this.stages = List.copyOf(stages);
        this.sink = sink;
    }

    /** Kısayol: {@code PipelineBuilder.from(source)}. */
    public static <T> PipelineBuilder<T> from(Source<T> source) {
        return PipelineBuilder.from(source);
    }

    public int stageCount() {
        return stages.size();
    }

    /**
     * Yaşam döngüsü: sink ve stage'ler açılır, kayıtlar itilir; sonunda stage'ler ters
     * sırada, en son da sink kapatılır. Kapatma, hata olsa bile (finally) yapılır —
     * aksi halde arabellekte bekleyen çıktı sessizce kaybolur.
     */
    @SuppressWarnings("unchecked")
    public void run() {
        sink.open();
        try {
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
        } finally {
            sink.close();
        }
    }
}
