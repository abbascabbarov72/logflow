package logflow.config;

import logflow.core.Pipeline;
import logflow.core.Sink;
import logflow.core.Source;
import logflow.core.Stage;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Yapılandırma dosyasını okur, her bileşenin fabrikasını kayıt defterinde bulur, parametreleri
 * doğrular, aşamalar arası tip uyumunu denetler ve bir Pipeline kurar.
 *
 * <p>Tüm denetimler YÜKLEME sırasında yapılır: bir hata varsa hiçbir veri işlenmeden
 * açıklayıcı bir {@link ConfigException} fırlatılır (fail fast, fail loudly).
 *
 * <pre>
 * pipeline:
 *   name: error-report
 *   source: { type: file, params: { path: data/access-small.log } }
 *   stages:
 *     - type: parse
 *       params: { format: clf }
 *   sink: { type: console }
 * </pre>
 */
public final class PipelineLoader {

    private static final Set<String> PIPELINE_KEYS = Set.of("name", "source", "stages", "sink");
    private static final Set<String> COMPONENT_KEYS = Set.of("type", "params");

    private final StageRegistry registry;

    public PipelineLoader(StageRegistry registry) {
        this.registry = registry;
    }

    /** ServiceLoader ile keşfedilen varsayılan fabrikalarla. */
    public static PipelineLoader withDiscoveredFactories() {
        return new PipelineLoader(StageRegistry.discover());
    }

    public LoadedPipeline load(Path file) {
        String text;
        try {
            text = Files.readString(file, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new ConfigException(file + ": yapılandırma dosyası okunamadı (" + e.getClass().getSimpleName() + ")");
        }
        return load(text, file.toString());
    }

    /** @param origin hata mesajlarında görünecek ad (genellikle dosya yolu) */
    public LoadedPipeline load(String yaml, String origin) {
        try {
            return build(yaml);
        } catch (ConfigException e) {
            throw new ConfigException(origin + ": " + e.getMessage());
        }
    }

    private LoadedPipeline build(String yaml) {
        Map<String, Object> root = asMap(MiniYaml.parse(yaml), "belge kökü");
        checkKeys(root, Set.of("pipeline"), "belge kökü");
        if (!root.containsKey("pipeline")) {
            throw new ConfigException("kökte 'pipeline:' anahtarı yok");
        }
        Map<String, Object> p = asMap(root.get("pipeline"), "pipeline");
        checkKeys(p, PIPELINE_KEYS, "pipeline");

        String name = p.get("name") == null ? "pipeline" : asString(p.get("name"), "pipeline.name");
        List<Object> components = new ArrayList<>();

        // Kaynak
        Map<String, Object> srcSpec = component(p, "source");
        String srcType = asString(srcSpec.get("type"), "source.type");
        SourceFactory srcFactory = registry.source(srcType).orElseThrow(() -> new ConfigException(
                "source: bilinmeyen kaynak türü '" + srcType + "' (kayıtlı türler: "
                        + String.join(", ", registry.sourceTypes()) + ")"));
        Params srcParams = params(srcSpec, "source (" + srcType + ")");
        Source<?> source = srcFactory.create(srcParams);
        srcParams.rejectUnknown();
        components.add(source);
        Class<?> current = srcFactory.outputType();

        // Aşamalar
        if (!p.containsKey("stages") || p.get("stages") == null) {
            throw new ConfigException("pipeline: 'stages' listesi eksik — en az bir aşama tanımlayın (ör. '- type: parse')");
        }
        if (!(p.get("stages") instanceof List<?> stageSpecs)) {
            throw new ConfigException("pipeline.stages bir liste olmalı ('- type: ...' öğeleri), "
                    + Params.describe(p.get("stages")) + " verildi");
        }
        if (stageSpecs.isEmpty()) {
            throw new ConfigException("pipeline: işlem hattı boş — 'stages' en az bir aşama içermeli "
                    + "(kayıtlı türler: " + String.join(", ", registry.stageTypes()) + ")");
        }
        List<Stage<?, ?>> stages = new ArrayList<>();
        for (int i = 0; i < stageSpecs.size(); i++) {
            String at = "stages[" + i + "]";
            Map<String, Object> spec = asMap(stageSpecs.get(i), at);
            checkKeys(spec, COMPONENT_KEYS, at);
            String type = asString(spec.get("type"), at + ".type");
            StageFactory f = registry.stage(type).orElseThrow(() -> new ConfigException(
                    at + ": bilinmeyen aşama türü '" + type + "' (kayıtlı türler: "
                            + String.join(", ", registry.stageTypes()) + ")"));
            String where = at + " (" + type + ")";
            if (!f.inputType().isAssignableFrom(current)) {
                throw new ConfigException(where + ": bu aşama " + f.inputType().getSimpleName()
                        + " bekliyor ama önceki adım " + current.getSimpleName() + " üretiyor"
                        + hint(current, f.inputType()));
            }
            Params params = params(spec, where);
            Stage<?, ?> stage = f.create(params);
            params.rejectUnknown();
            stages.add(stage);
            components.add(stage);
            current = f.outputType();
        }

        // Hedef
        Map<String, Object> sinkSpec = component(p, "sink");
        String sinkType = asString(sinkSpec.get("type"), "sink.type");
        SinkFactory sinkFactory = registry.sink(sinkType).orElseThrow(() -> new ConfigException(
                "sink: bilinmeyen hedef türü '" + sinkType + "' (kayıtlı türler: "
                        + String.join(", ", registry.sinkTypes()) + ")"));
        if (!sinkFactory.inputType().isAssignableFrom(current)) {
            throw new ConfigException("sink (" + sinkType + "): " + sinkFactory.inputType().getSimpleName()
                    + " bekliyor ama son aşama " + current.getSimpleName() + " üretiyor");
        }
        Params sinkParams = params(sinkSpec, "sink (" + sinkType + ")");
        Sink<?> sink = sinkFactory.create(sinkParams);
        sinkParams.rejectUnknown();
        components.add(sink);

        return new LoadedPipeline(name, Pipeline.assemble(source, stages, sink), components);
    }

    private String hint(Class<?> have, Class<?> need) {
        Set<String> bridges = registry.stagesConverting(have, need);
        return bridges.isEmpty() ? "" : " — öncesine şu aşamalardan biri gerekli: " + String.join(", ", bridges);
    }

    private static Map<String, Object> component(Map<String, Object> p, String key) {
        if (!p.containsKey(key) || p.get(key) == null) {
            throw new ConfigException("pipeline: '" + key + "' tanımı eksik (ör. " + key + ": { type: file, params: { path: ... } })");
        }
        Map<String, Object> spec = asMap(p.get(key), key);
        checkKeys(spec, COMPONENT_KEYS, key);
        return spec;
    }

    private static Params params(Map<String, Object> spec, String where) {
        Object raw = spec.get("params");
        return new Params(where, raw == null ? null : asMap(raw, where + ".params"));
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> asMap(Object v, String where) {
        if (!(v instanceof Map)) {
            throw new ConfigException(where + ": bir eşleme ('anahtar: değer') olmalı, " + Params.describe(v) + " verildi");
        }
        return (Map<String, Object>) v;
    }

    private static String asString(Object v, String where) {
        if (v == null) {
            throw new ConfigException(where + " eksik");
        }
        if (!(v instanceof String s) || s.isBlank()) {
            throw new ConfigException(where + ": metin olmalı, " + Params.describe(v) + " verildi");
        }
        return s;
    }

    private static void checkKeys(Map<String, Object> map, Set<String> allowed, String where) {
        for (String k : map.keySet()) {
            if (!allowed.contains(k)) {
                throw new ConfigException(where + ": bilinmeyen anahtar '" + k + "' (geçerli: "
                        + String.join(", ", allowed.stream().sorted().toList()) + ")");
            }
        }
    }
}
