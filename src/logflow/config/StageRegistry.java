package logflow.config;

import java.util.Map;
import java.util.Optional;
import java.util.ServiceLoader;
import java.util.Set;
import java.util.TreeMap;

/**
 * Tür adı → fabrika kayıt defteri (registry). Sabit kodlu bir switch YOKTUR:
 * fabrikalar {@link ServiceLoader} ile classpath'teki
 * {@code META-INF/services/logflow.config.*Factory} dosyalarından keşfedilir.
 * Testler veya eklentiler {@code register(...)} ile programatik olarak da ekleyebilir.
 */
public final class StageRegistry {

    private final Map<String, StageFactory> stages = new TreeMap<>();
    private final Map<String, SourceFactory> sources = new TreeMap<>();
    private final Map<String, SinkFactory> sinks = new TreeMap<>();

    /** Boş kayıt defteri. */
    public StageRegistry() {}

    /** Classpath'te kayıtlı tüm fabrikaları keşfeder. */
    public static StageRegistry discover() {
        StageRegistry r = new StageRegistry();
        ServiceLoader.load(StageFactory.class).forEach(r::register);
        ServiceLoader.load(SourceFactory.class).forEach(r::register);
        ServiceLoader.load(SinkFactory.class).forEach(r::register);
        return r;
    }

    public StageRegistry register(StageFactory f) {
        put(stages, f.type(), f, "aşama");
        return this;
    }

    public StageRegistry register(SourceFactory f) {
        put(sources, f.type(), f, "kaynak");
        return this;
    }

    public StageRegistry register(SinkFactory f) {
        put(sinks, f.type(), f, "hedef");
        return this;
    }

    public Optional<StageFactory> stage(String type) {
        return Optional.ofNullable(stages.get(type));
    }

    public Optional<SourceFactory> source(String type) {
        return Optional.ofNullable(sources.get(type));
    }

    public Optional<SinkFactory> sink(String type) {
        return Optional.ofNullable(sinks.get(type));
    }

    public Set<String> stageTypes() {
        return stages.keySet();
    }

    public Set<String> sourceTypes() {
        return sources.keySet();
    }

    public Set<String> sinkTypes() {
        return sinks.keySet();
    }

    /** Verilen tipi alıp istenen tipi üreten aşama türleri (hata mesajlarında öneri için). */
    public Set<String> stagesConverting(Class<?> from, Class<?> to) {
        Map<String, StageFactory> m = new TreeMap<>(stages);
        m.values().removeIf(f -> !f.inputType().isAssignableFrom(from) || !to.isAssignableFrom(f.outputType()));
        return m.keySet();
    }

    private static <F> void put(Map<String, F> map, String type, F factory, String kind) {
        if (type == null || type.isBlank()) {
            throw new IllegalStateException(factory.getClass().getName() + " boş bir " + kind + " türü adı bildiriyor");
        }
        F old = map.putIfAbsent(type, factory);
        if (old != null) {
            throw new IllegalStateException("'" + type + "' " + kind + " türü iki kez kaydedilmiş: "
                    + old.getClass().getName() + " ve " + factory.getClass().getName());
        }
    }
}
