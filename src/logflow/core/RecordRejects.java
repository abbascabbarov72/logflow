package logflow.core;

/**
 * Bir kaynağın, akışı durdurmadan TEK BİR GİRDİYİ reddetmesi için kanal.
 * Ne olacağına kaynak değil, kaynağa yapılandırılmış {@link ErrorPolicy} karar verir.
 */
@FunctionalInterface
public interface RecordRejects {

    /**
     * @param rawInput reddedilen girdinin ham (tanılama için okunabilir) hâli
     * @param cause    neden reddedildiği
     * @throws PipelineException politika fail_fast ise
     */
    void reject(String rawInput, StageException cause);
}
