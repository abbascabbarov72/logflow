package logflow.core;

/** Kayıtların üretildiği yer (pipeline'ın başı). */
@FunctionalInterface
public interface Source<O> {
    void produce(Emitter<O> out);
}
