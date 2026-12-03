package logflow.core;

/**
 * Pipeline'daki bir işlem adımı.
 * Sonucu döndürmek yerine Emitter'a yayar; böylece bir girdi için
 * 0, 1 veya N çıktı üretilebilir (filtre, ayrıştırma, bölme).
 */
public interface Stage<I, O> {
    void process(I input, Emitter<O> out) throws StageException;

    /** Yaşam döngüsü kancası — bu hafta kullanılmıyor. */
    default void open() {}

    default void close() {}
}
