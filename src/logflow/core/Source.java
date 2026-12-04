package logflow.core;

/** Kayıtların üretildiği yer (pipeline'ın başı). */
@FunctionalInterface
public interface Source<O> {

    void produce(Emitter<O> out);

    /**
     * Kayıt düzeyindeki kaynak hatalarını (ör. çözülemeyen bayt, aşırı uzun satır) bildirebilen sürüm.
     * Pipeline bunu çağırır; {@code rejects} kaynağın hata politikasını (skip / dead_letter / fail_fast)
     * uygular. Kayıt düzeyinde hata üretmeyen kaynaklar yalnızca {@link #produce(Emitter)}'ı uygular.
     */
    default void produce(Emitter<O> out, RecordRejects rejects) {
        produce(out);
    }
}
