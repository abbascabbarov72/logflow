package logflow.testing;

import logflow.core.Emitter;

import java.util.ArrayList;
import java.util.List;

/**
 * Test dublörü: yayılan her öğeyi bir listede toplar.
 * Stage testleri dosya sistemine dokunmadan, yalnızca bu emitter ile çıktıları yakalar.
 */
public final class CollectingEmitter<T> implements Emitter<T> {

    private final List<T> items = new ArrayList<>();

    @Override
    public void emit(T item) {
        items.add(item);
    }

    public List<T> items() {
        return List.copyOf(items);
    }

    public T only() {
        if (items.size() != 1) {
            throw new AssertionError("Tam 1 öğe bekleniyordu, gelen: " + items.size());
        }
        return items.get(0);
    }

    public int size() {
        return items.size();
    }
}
