package logflow.core;

import java.util.List;

/**
 * Source -> Stage* -> Sink zinciri.
 * Stage'ler sıralı bir listede tutulur; run() kayıtları kaynaktan sink'e iter.
 * Tip güvenli kurulum {@link PipelineBuilder} ile yapılır (from(...).via(...).to(...)).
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

    /**
     * Tipleri derleme zamanında bilinmeyen bileşenlerden pipeline kurar
     * (ör. yapılandırma dosyasından). Tip uyumunu ÇAĞIRAN doğrulamalıdır —
     * PipelineLoader bunu her aşamanın bildirdiği giriş/çıkış tipleriyle yapar.
     */
    public static Pipeline assemble(Source<?> source, List<? extends Stage<?, ?>> stages, Sink<?> sink) {
        return new Pipeline(source, List.copyOf(stages), sink);
    }

    public int stageCount() {
        return stages.size();
    }

    /**
     * Yaşam döngüsü: sink ve stage'ler açılır, kayıtlar itilir, kaynak bitince stage'ler
     * yukarıdan aşağıya flush edilir; sonra stage'ler ters sırada, en son da sink kapatılır.
     * Kapatma, hata olsa bile (finally) yapılır.
     */
    @SuppressWarnings({"unchecked", "rawtypes"})
    public void run() {
        sink.open();
        try {
            for (Stage<?, ?> s : stages) {
                s.open();
            }
            try {
                int n = stages.size();
                Emitter<Object>[] emitters = new Emitter[n + 1];
                emitters[n] = ((Sink<Object>) sink)::consume;
                for (int i = n - 1; i >= 0; i--) {
                    Stage<Object, Object> stage = (Stage<Object, Object>) stages.get(i);
                    Emitter<Object> downstream = emitters[i + 1];
                    emitters[i] = item -> {
                        try {
                            stage.process(item, downstream);
                        } catch (StageException e) {
                            throw wrap(stage, e);
                        }
                    };
                }
                ((Source<Object>) source).produce(emitters[0]);
                for (int i = 0; i < n; i++) {
                    Stage<Object, Object> stage = (Stage<Object, Object>) stages.get(i);
                    try {
                        stage.flush(emitters[i + 1]);
                    } catch (StageException e) {
                        throw wrap(stage, e);
                    }
                }
            } finally {
                for (int i = stages.size() - 1; i >= 0; i--) {
                    stages.get(i).close();
                }
            }
        } finally {
            sink.close();
        }
    }

    private static PipelineException wrap(Stage<?, ?> stage, StageException e) {
        return new PipelineException("Stage hatası: " + stage.getClass().getSimpleName(), e);
    }
}
