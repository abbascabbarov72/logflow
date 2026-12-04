package logflow.config;

import logflow.core.Stage;
import logflow.model.LogRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Locale;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class StageRegistryTest {

    @Test
    void serviceLoaderVarsayilanFabrikalariBulur() {
        StageRegistry r = StageRegistry.discover();
        assertEquals(Set.of("parse", "filter", "project", "aggregate", "validate"), r.stageTypes());
        assertEquals(Set.of("file"), r.sourceTypes());
        assertEquals(Set.of("file", "console"), r.sinkTypes());
        assertTrue(r.stage("filter").isPresent());
        assertTrue(r.stage("yok").isEmpty());
    }

    @Test
    void ayniTurIkiKezKaydedilemez() {
        StageRegistry r = StageRegistry.discover();
        assertThrows(IllegalStateException.class, () -> r.register(new BuyukHarfFactory("parse")));
    }

    @Test
    void donusturucuOnerileri() {
        StageRegistry r = StageRegistry.discover();
        assertEquals(Set.of("parse"), r.stagesConverting(String.class, LogRecord.class));
    }

    /**
     * Genişletilebilirlik: yeni bir aşama türü, yükleyici ve kayıt kodu DEĞİŞMEDEN eklenir.
     * (Üretimde META-INF/services dosyasına bir satır eklemek yeterlidir.)
     */
    @Test
    void yeniAsamaYukleyiciDegismedenEklenir() throws Exception {
        StageRegistry r = StageRegistry.discover().register(new BuyukHarfFactory("upper"));
        PipelineLoader loader = new PipelineLoader(r);

        LoadedPipeline p = loader.load("""
                pipeline:
                  source: { type: file, params: { path: test/fixtures/access-mini.log } }
                  stages:
                    - type: upper
                  sink: { type: console }
                """, "eklenti.yaml");
        assertEquals("pipeline", p.name());

        CollectingEmitter<String> out = new CollectingEmitter<>();
        @SuppressWarnings("unchecked")
        Stage<String, String> upper = (Stage<String, String>) r.stage("upper").orElseThrow()
                .create(new Params("test", null));
        upper.process("abc", out);
        assertEquals(List.of("ABC"), out.items());
    }

    /** Test eklentisi: satırları büyük harfe çevirir (String → String). */
    private record BuyukHarfFactory(String type) implements StageFactory {
        @Override
        public Class<?> inputType() {
            return String.class;
        }

        @Override
        public Class<?> outputType() {
            return String.class;
        }

        @Override
        public Stage<?, ?> create(Params params) {
            Stage<String, String> s = (line, out) -> out.emit(line.toUpperCase(Locale.ROOT));
            return s;
        }
    }
}
