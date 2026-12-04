package logflow.config;

import logflow.core.ErrorPolicy;
import logflow.core.FailedRecord;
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
 *   onError: fail_fast                       # isteğe bağlı varsayılan politika (Artım 5)
 *   source: { type: file, params: { path: data/access-small.log }, onError: skip }
 *   stages:
 *     - type: parse
 *       params: { format: clf }
 *       onError: dead_letter                 # isteğe bağlı; ayrıca isteğe bağlı 'name'
 *   sink: { type: console }
 *   deadLetter: { type: file, params: { path: output/dead-letter.txt } }
 * </pre>
 */
public final class PipelineLoader {

    private static final Set<String> PIPELINE_KEYS = Set.of("name", "onError", "source", "stages", "sink", "deadLetter");
    private static final Set<String> COMPONENT_KEYS = Set.of("type", "params");
    private static final Set<String> SOURCE_KEYS = Set.of("type", "params", "onError");
    private static final Set<String> STAGE_KEYS = Set.of("type", "name", "params", "onError");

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
        ErrorPolicy defaultPolicy = p.containsKey("onError")
                ? policy(p.get("onError"), "pipeline.onError") : Pipeline.DEFAULT_POLICY;
        List<String> needDeadLetter = new ArrayList<>();

        // Kaynak
        Map<String, Object> srcSpec = component(p, "source", SOURCE_KEYS);
        // Kaynakta tekrar deneme anlamsız: pipeline varsayılanı retry(n, sonra) ise kaynak "sonra"yı kullanır
        ErrorPolicy srcPolicy = srcSpec.containsKey("onError")
                ? policy(srcSpec.get("onError"), "source.onError") : defaultPolicy.whenExhausted();
        if (srcPolicy.kind() == ErrorPolicy.Kind.RETRY) {
            throw new ConfigException("source.onError: kaynak için retry kullanılamaz (aynı baytları yeniden okumak "
                    + "sonucu değiştirmez); skip, dead_letter ya da fail_fast seçin");
        }
        if (srcPolicy.needsDeadLetter()) {
            needDeadLetter.add("source");
        }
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
        List<Pipeline.Step> steps = new ArrayList<>();
        for (int i = 0; i < stageSpecs.size(); i++) {
            String at = "stages[" + i + "]";
            Map<String, Object> spec = asMap(stageSpecs.get(i), at);
            checkKeys(spec, STAGE_KEYS, at);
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
            String stageName = spec.containsKey("name") ? asString(spec.get("name"), at + ".name") : type;
            ErrorPolicy stagePolicy = spec.containsKey("onError")
                    ? policy(spec.get("onError"), where + ".onError") : defaultPolicy;
            if (stagePolicy.needsDeadLetter()) {
                needDeadLetter.add(at + " (" + stageName + ")");
            }
            steps.add(new Pipeline.Step(stageName, stage, stagePolicy));
            components.add(stage);
            current = f.outputType();
        }

        // Hedef
        Map<String, Object> sinkSpec = component(p, "sink", COMPONENT_KEYS);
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

        // Dead-letter hedefi (ikinci, bağımsız çıkış yolu)
        Sink<?> deadLetter = null;
        if (p.get("deadLetter") != null) {
            Map<String, Object> dlSpec = component(p, "deadLetter", COMPONENT_KEYS);
            String dlType = asString(dlSpec.get("type"), "deadLetter.type");
            SinkFactory dlFactory = registry.sink(dlType).orElseThrow(() -> new ConfigException(
                    "deadLetter: bilinmeyen hedef türü '" + dlType + "' (kayıtlı türler: "
                            + String.join(", ", registry.sinkTypes()) + ")"));
            if (!dlFactory.inputType().isAssignableFrom(FailedRecord.class)) {
                throw new ConfigException("deadLetter (" + dlType + "): bu hedef " + dlFactory.inputType().getSimpleName()
                        + " kabul ediyor, FailedRecord kabul etmiyor");
            }
            Params dlParams = params(dlSpec, "deadLetter (" + dlType + ")");
            deadLetter = dlFactory.create(dlParams);
            dlParams.rejectUnknown();
            components.add(deadLetter);
        } else if (!needDeadLetter.isEmpty()) {
            throw new ConfigException(String.join(", ", needDeadLetter) + ": dead_letter politikası kullanılıyor ama "
                    + "'deadLetter' hedefi tanımlı değil (ör. deadLetter: { type: file, params: { path: output/dead-letter.txt } })");
        }

        Pipeline pipeline;
        try {
            pipeline = Pipeline.assemble(source, srcPolicy, steps, sink, deadLetter);
        } catch (IllegalArgumentException e) {
            throw new ConfigException(e.getMessage());
        }
        return new LoadedPipeline(name, pipeline, components);
    }

    private static ErrorPolicy policy(Object v, String where) {
        if (!(v instanceof String s)) {
            throw new ConfigException(where + ": hata politikası metin olmalı (fail_fast, skip, dead_letter, retry(n)), "
                    + Params.describe(v) + " verildi");
        }
        try {
            return ErrorPolicy.parse(s);
        } catch (IllegalArgumentException e) {
            throw new ConfigException(where + ": " + e.getMessage());
        }
    }

    private String hint(Class<?> have, Class<?> need) {
        Set<String> bridges = registry.stagesConverting(have, need);
        return bridges.isEmpty() ? "" : " — öncesine şu aşamalardan biri gerekli: " + String.join(", ", bridges);
    }

    private static Map<String, Object> component(Map<String, Object> p, String key, Set<String> allowed) {
        if (!p.containsKey(key) || p.get(key) == null) {
            throw new ConfigException("pipeline: '" + key + "' tanımı eksik (ör. " + key + ": { type: file, params: { path: ... } })");
        }
        Map<String, Object> spec = asMap(p.get(key), key);
        checkKeys(spec, allowed, key);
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
