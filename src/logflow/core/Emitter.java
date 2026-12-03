package logflow.core;

/** Konnektör: bir bileşenin çıktısını bir sonrakine iletir. */
@FunctionalInterface
public interface Emitter<T> {
    void emit(T item);
}
