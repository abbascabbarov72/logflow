package logflow.core;

/**
 * Pipeline'daki bir işlem adımı.
 * Sonucu döndürmek yerine Emitter'a yayar; böylece bir girdi için
 * 0, 1 veya N çıktı üretilebilir (filtre, ayrıştırma, bölme).
 */
public interface Stage<I, O> {
    void process(I input, Emitter<O> out) throws StageException;

    /** Yaşam döngüsü: kayıtlar akmaya başlamadan önce. */
    default void open() {}

    /**
     * Akış sonu sinyali: kaynak tükendiğinde, close()'dan önce çağrılır.
     * Biriktiren aşamalar (ör. toplama/aggregate) sonuçlarını burada yayar.
     * Pipeline, aşamaları yukarıdan aşağıya sırayla flush eder.
     */
    default void flush(Emitter<O> out) throws StageException {}

    default void close() {}
}
