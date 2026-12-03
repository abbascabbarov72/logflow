package logflow.core;

/** Kayıtların tüketildiği yer (pipeline'ın sonu). */
@FunctionalInterface
public interface Sink<I> {
    void consume(I item);
}
