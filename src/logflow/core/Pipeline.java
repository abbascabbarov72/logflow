package logflow.core;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Source -> Stage* -> Sink zinciri, artı ikinci ve bağımsız bir çıkış yolu: dead-letter kanalı.
 *
 * <pre>
 *  Source ──► Stage 1 ──► Stage 2 ──► ... ──► Sink            (ana akış)
 *     │          │           │
 *     └──────────┴───────────┴──► Dead-letter Sink            (FailedRecord akışı)
 * </pre>
 *
 * Her bileşenin bir {@link ErrorPolicy}'si vardır; bir kayıt başarısız olduğunda ({@link StageException})
 * kararı bileşen değil, pipeline bu politikaya göre verir. Her çalışma bir {@link RunSummary} döndürür.
 * Tip güvenli kurulum {@link PipelineBuilder} ile yapılır (from(...).via(...).to(...)).
 */
public final class Pipeline {

    /** Adı ve hata politikasıyla birlikte bir aşama. */
    public record Step(String name, Stage<?, ?> stage, ErrorPolicy policy) {
        public Step {
            Objects.requireNonNull(name, "name");
            Objects.requireNonNull(stage, "stage");
            Objects.requireNonNull(policy, "policy");
        }
    }

    /** Ayrı bir politika verilmediğinde: dur. Sessiz veri kaybı yok — atlamak bilinçli bir seçim olmalı. */
    public static final ErrorPolicy DEFAULT_POLICY = ErrorPolicy.failFast();

    static final String SOURCE_NAME = "source";

    private final Source<?> source;
    private final ErrorPolicy sourcePolicy;
    private final List<Step> steps;
    private final Sink<?> sink;
    private final Sink<?> deadLetter;
    private Clock clock = Clock.systemUTC();
    private RunSummary lastRun;

    Pipeline(Source<?> source, ErrorPolicy sourcePolicy, List<Step> steps, Sink<?> sink, Sink<?> deadLetter) {
        this.source = Objects.requireNonNull(source, "source");
        this.sourcePolicy = Objects.requireNonNull(sourcePolicy, "sourcePolicy");
        this.steps = uniqueNames(steps);
        this.sink = Objects.requireNonNull(sink, "sink");
        this.deadLetter = deadLetter;
        if (sourcePolicy.kind() == ErrorPolicy.Kind.RETRY) {
            throw new IllegalArgumentException("kaynak için retry kullanılamaz (aynı baytları yeniden okumak sonucu değiştirmez)");
        }
        if (deadLetter == null) {
            if (sourcePolicy.needsDeadLetter()) {
                throw new IllegalArgumentException("source: dead_letter politikası bir dead-letter hedefi gerektirir");
            }
            for (Step s : this.steps) {
                if (s.policy().needsDeadLetter()) {
                    throw new IllegalArgumentException(s.name() + ": " + s.policy() + " politikası bir dead-letter hedefi gerektirir");
                }
            }
        }
    }

    /** Kısayol: {@code PipelineBuilder.from(source)}. */
    public static <T> PipelineBuilder<T> from(Source<T> source) {
        return PipelineBuilder.from(source);
    }

    /**
     * Tipleri derleme zamanında bilinmeyen bileşenlerden pipeline kurar (varsayılan politika, dead-letter yok).
     * Tip uyumunu ÇAĞIRAN doğrulamalıdır.
     */
    public static Pipeline assemble(Source<?> source, List<? extends Stage<?, ?>> stages, Sink<?> sink) {
        List<Step> steps = new ArrayList<>();
        for (int i = 0; i < stages.size(); i++) {
            steps.add(new Step(defaultName(stages.get(i), i), stages.get(i), DEFAULT_POLICY));
        }
        return new Pipeline(source, DEFAULT_POLICY, steps, sink, null);
    }

    /**
     * Yapılandırmadan gelen tam kurulum (PipelineLoader kullanır). Tip uyumunu ÇAĞIRAN doğrulamalıdır.
     *
     * @param deadLetter null olabilir; ancak o zaman hiçbir politika dead_letter olamaz
     * @throws IllegalArgumentException politika/hedef tutarsızlığında
     */
    public static Pipeline assemble(Source<?> source, ErrorPolicy sourcePolicy, List<Step> steps,
                                    Sink<?> sink, Sink<?> deadLetter) {
        return new Pipeline(source, sourcePolicy, steps, sink, deadLetter);
    }

    public int stageCount() {
        return steps.size();
    }

    /** Aşama adları (benzersiz), pipeline sırasıyla. */
    public List<String> stageNames() {
        return steps.stream().map(Step::name).toList();
    }

    /** Testler için: FailedRecord zaman damgalarının saati. */
    public Pipeline withClock(Clock clock) {
        this.clock = Objects.requireNonNull(clock, "clock");
        return this;
    }

    /** Son çalışmanın özeti (çalışma hatayla bitse bile); hiç çalışmadıysa null. */
    public RunSummary lastRun() {
        return lastRun;
    }

    /**
     * Yaşam döngüsü: sink, dead-letter sink ve stage'ler açılır, kayıtlar itilir, kaynak bitince
     * stage'ler yukarıdan aşağıya flush edilir; sonra stage'ler ters sırada, en son hedefler kapatılır.
     * Kapatma, hata olsa bile (finally) yapılır. Özet, hata durumunda da {@link #lastRun()} ile alınabilir.
     *
     * @throws PipelineException fail_fast politikası tetiklendiğinde, kaynak okunamadığında,
     *                           hedefe yazılamadığında ya da bir aşamada program hatası olduğunda
     */
    public RunSummary run() {
        Run r = new Run();
        long start = System.nanoTime();
        boolean completed = false;
        String failure = null;
        try {
            r.execute();
            completed = true;
        } catch (RuntimeException e) {
            failure = e.getMessage();
            throw e;
        } finally {
            lastRun = r.summary(Duration.ofNanos(System.nanoTime() - start), completed, failure);
        }
        return lastRun;
    }

    // ------------------------------------------------------------------------------------------

    /** Bir bileşenin çalışma boyunca değişen sayaçları. */
    private static final class Counter {
        final String name;
        final ErrorPolicy policy;
        long in, out, dropped, skipped, deadLettered, failed, retries, generated;

        Counter(String name, ErrorPolicy policy) {
            this.name = name;
            this.policy = policy;
        }

        ComponentStats snapshot() {
            return new ComponentStats(name, policy.toString(), in, out, dropped, skipped, deadLettered, failed, retries, generated);
        }
    }

    /** Tek bir çalışmanın durumu (pipeline nesnesi tekrar çalıştırılabilsin diye ayrı). */
    private final class Run {
        final Counter sourceCounter = new Counter(SOURCE_NAME, sourcePolicy);
        final Counter[] counters = new Counter[steps.size()];
        long written;
        long deadLetterWritten;

        Run() {
            for (int i = 0; i < counters.length; i++) {
                counters[i] = new Counter(steps.get(i).name(), steps.get(i).policy());
            }
        }

        @SuppressWarnings("unchecked")
        void execute() {
            Sink<Object> main = (Sink<Object>) sink;
            Sink<Object> dead = (Sink<Object>) deadLetter;

            main.open();
            try {
                if (dead != null) {
                    dead.open();
                }
                try {
                    for (Step s : steps) {
                        s.stage().open();
                    }
                    try {
                        flow(main, dead);
                    } finally {
                        for (int i = steps.size() - 1; i >= 0; i--) {
                            steps.get(i).stage().close();
                        }
                    }
                } finally {
                    if (dead != null) {
                        dead.close();
                    }
                }
            } finally {
                main.close();
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private void flow(Sink<Object> main, Sink<Object> dead) {
            int n = steps.size();

            // emitters[i]: i. aşamaya giriş; emitters[n]: ana hedef
            Emitter<Object>[] emitters = new Emitter[n + 1];
            emitters[n] = item -> {
                try {
                    main.consume(item);
                } catch (PipelineException e) {
                    throw e;
                } catch (RuntimeException e) {
                    throw new PipelineException("hedefe yazılamadı: " + e.getMessage(), e);
                }
                written++;
            };
            for (int i = n - 1; i >= 0; i--) {
                Stage<Object, Object> stage = (Stage<Object, Object>) steps.get(i).stage();
                Counter c = counters[i];
                Emitter<Object> downstream = emitters[i + 1];
                Emitter<Object> counting = item -> {
                    c.out++;
                    downstream.emit(item);
                };
                emitters[i] = item -> process(stage, c, item, counting, dead);
            }

            Emitter<Object> first = emitters[0];
            Emitter<Object> fromSource = item -> {
                sourceCounter.in++;
                sourceCounter.out++;
                first.emit(item);
            };
            RecordRejects rejects = (raw, cause) -> {
                sourceCounter.in++;
                fail(sourceCounter, sourcePolicy, raw, cause, dead);
            };
            try {
                ((Source<Object>) source).produce(fromSource, rejects);
            } catch (PipelineException e) {
                throw e;
            } catch (RuntimeException e) {
                throw new PipelineException("kaynak okunamadı: " + e.getMessage(), e);
            }

            // Akış sonu: yukarıdan aşağıya flush (flush'ta yayılan kayıtlar "üretilen" sayılır)
            for (int i = 0; i < n; i++) {
                Stage<Object, Object> stage = (Stage<Object, Object>) steps.get(i).stage();
                Counter c = counters[i];
                long before = c.out;
                Emitter<Object> downstream = emitters[i + 1];
                try {
                    stage.flush(item -> {
                        c.out++;
                        downstream.emit(item);
                    });
                } catch (StageException e) {
                    throw new PipelineException("'" + c.name + "' akış sonunda başarısız: " + e.getMessage(), e);
                } catch (PipelineException e) {
                    throw e;
                } catch (RuntimeException e) {
                    throw new PipelineException("'" + c.name + "' akış sonunda beklenmeyen hata: " + e, e);
                } finally {
                    c.generated += c.out - before;
                }
            }
        }

        /** Bir kaydı bir aşamadan geçirir; StageException'da politikayı uygular. */
        private void process(Stage<Object, Object> stage, Counter c, Object item, Emitter<Object> out, Sink<Object> dead) {
            c.in++;
            int attempt = 0;
            while (true) {
                long before = c.out;
                try {
                    stage.process(item, out);
                    long emitted = c.out - before;
                    if (emitted == 0) {
                        c.dropped++;
                    } else {
                        c.generated += emitted - 1;
                    }
                    return;
                } catch (StageException e) {
                    long emitted = c.out - before;
                    c.generated += emitted;
                    // Yarım çıktı üretmiş bir kaydı tekrar denemek çift kayıt yaratır: denenmez.
                    if (c.policy.kind() == ErrorPolicy.Kind.RETRY && attempt < c.policy.retries() && emitted == 0) {
                        attempt++;
                        c.retries++;
                        continue;
                    }
                    StageException cause = attempt == 0 ? e
                            : new StageException(e.getMessage() + " (" + attempt + " tekrar denemeden sonra)", e);
                    fail(c, c.policy.whenExhausted(), rawOf(item), cause, dead);
                    return;
                } catch (PipelineException e) {
                    throw e; // aşağı akıştan gelen durdurma: olduğu gibi yukarı
                } catch (RuntimeException e) {
                    c.failed++;
                    throw new PipelineException("'" + c.name + "' beklenmeyen hata (program hatası, kayıt hatası değil): " + e, e);
                }
            }
        }

        /** Politikayı uygular: say ve at, dead-letter'a gönder ya da durdur. */
        private void fail(Counter c, ErrorPolicy policy, String raw, StageException cause, Sink<Object> dead) {
            switch (policy.kind()) {
                case SKIP -> c.skipped++;
                case DEAD_LETTER -> {
                    if (dead == null) { // kurucu bunu engeller; yine de sessizce kaybetme
                        c.failed++;
                        throw new PipelineException("'" + c.name + "': dead-letter hedefi tanımlı değil", cause);
                    }
                    try {
                        dead.consume(new FailedRecord(raw, c.name, cause, clock.instant()));
                    } catch (RuntimeException e) {
                        c.failed++;
                        throw new PipelineException("dead-letter hedefine yazılamadı: " + e.getMessage(), e);
                    }
                    c.deadLettered++;
                    deadLetterWritten++;
                }
                default -> {
                    c.failed++;
                    throw new PipelineException("'" + c.name + "' bir kaydı işleyemedi ve politika "
                            + c.policy + " — durduruldu: " + cause.getMessage(), cause);
                }
            }
        }

        RunSummary summary(Duration elapsed, boolean completed, String failure) {
            List<ComponentStats> all = new ArrayList<>();
            all.add(sourceCounter.snapshot());
            for (Counter c : counters) {
                all.add(c.snapshot());
            }
            return new RunSummary(all, written, deadLetterWritten, elapsed, completed, failure);
        }
    }

    private static String rawOf(Object item) {
        if (item instanceof HasRawInput r) {
            return r.raw();
        }
        return String.valueOf(item);
    }

    static String defaultName(Stage<?, ?> stage, int index) {
        String n = stage.getClass().getSimpleName();
        return n.isEmpty() || n.contains("$") ? "stage" + (index + 1) : n;
    }

    /** Aynı ad iki kez geçerse ikincisi "ad#2" olur (özet ve metrik anahtarları benzersiz kalsın). */
    private static List<Step> uniqueNames(List<Step> steps) {
        Set<String> seen = new HashSet<>();
        seen.add(SOURCE_NAME);
        List<Step> out = new ArrayList<>();
        for (Step s : steps) {
            String name = s.name();
            for (int k = 2; !seen.add(name); k++) {
                name = s.name() + "#" + k;
            }
            out.add(name.equals(s.name()) ? s : new Step(name, s.stage(), s.policy()));
        }
        return List.copyOf(out);
    }
}
