package logflow.core;

/**
 * Kayıtların tüketildiği yer (pipeline'ın sonu).
 * open()/close() kancaları dosya, ağ bağlantısı gibi kaynak tutan sink'ler içindir:
 * Pipeline, run() başında open()'ı, sonunda (hata olsa bile) close()'u çağırır.
 */
@FunctionalInterface
public interface Sink<I> {
    void consume(I item);

    default void open() {}

    default void close() {}
}
