package logflow.config;

import logflow.io.FileSink;
import logflow.stage.ParserStage;
import logflow.stage.PredicateFilterStage;
import logflow.stage.ProjectionStage;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Yükleyici testleri: geçerli yapılandırma ve fail-fast yapılandırma hataları. */
class PipelineLoaderTest {

    private static final String FIXTURE = "test/fixtures/access-mini.log";

    @TempDir
    Path dir;

    private final PipelineLoader loader = PipelineLoader.withDiscoveredFactories();

    private String out() {
        return dir.resolve("cikti.txt").toString().replace('\\', '/');
    }

    private String yaml(String stages) {
        return "pipeline:\n"
                + "  name: test\n"
                + "  source: { type: file, params: { path: " + FIXTURE + " } }\n"
                + "  stages:\n" + stages
                + "  sink: { type: file, params: { path: '" + out() + "' } }\n";
    }

    /** Hata mesajını döndürür; ayrıca çıktı dosyasının OLUŞMADIĞINI (veri işlenmediğini) doğrular. */
    private String hata(String yaml) {
        ConfigException e = assertThrows(ConfigException.class, () -> loader.load(yaml, "test.yaml"));
        assertFalse(Files.exists(Path.of(out())), "yapılandırma hatasında hiçbir veri işlenmemeli");
        assertTrue(e.getMessage().startsWith("test.yaml: "), e.getMessage());
        return e.getMessage();
    }

    // ---- 1) Geçerli yapılandırma ----------------------------------------------------

    @Test
    void gecerliYapilandirmaPipelineKurarVeCalisir() throws IOException {
        LoadedPipeline p = loader.load(yaml("""
                    - type: parse
                      params: { format: clf }
                    - type: filter
                      params: { field: status, op: ">=", value: 400 }
                    - type: project
                      params: { fields: [timestamp, status, path] }
                """), "test.yaml");

        assertEquals("test", p.name());
        assertEquals(3, p.pipeline().stageCount());
        assertInstanceOf(ParserStage.class, p.components().get(1));
        assertInstanceOf(PredicateFilterStage.class, p.components().get(2));
        assertInstanceOf(ProjectionStage.class, p.components().get(3));
        assertInstanceOf(FileSink.class, p.components().get(4));

        p.pipeline().run();
        assertEquals(List.of(
                "timestamp=2026-09-28T07:00:02Z status=404 path=/api/items/7",
                "timestamp=2026-09-28T07:00:04Z status=401 path=/login",
                "timestamp=2026-09-28T07:00:05Z status=500 path=/api/orders"),
                Files.readAllLines(Path.of(out())));
        assertEquals(List.of("ayrıştırıcı: 1 hatalı satır atlandı",
                "filtre status >= 400: 6 kayıt değerlendirildi, 3 geçti",
                "3 kayıt " + out().replace('/', java.io.File.separatorChar) + " dosyasına yazıldı"),
                p.summaries());
    }

    @Test
    void parametresizAsamaVeVarsayilanlar() {
        LoadedPipeline p = loader.load(yaml("    - type: parse\n"), "test.yaml");
        assertEquals(1, p.pipeline().stageCount());
    }

    // ---- 2) Bilinmeyen aşama türü ---------------------------------------------------

    @Test
    void bilinmeyenAsamaTuru() {
        String m = hata(yaml("    - type: parse\n    - type: filtre\n"));
        assertTrue(m.contains("stages[1]: bilinmeyen aşama türü 'filtre'"), m);
        assertTrue(m.contains("kayıtlı türler: aggregate, filter, parse, project"), m);
    }

    @Test
    void bilinmeyenKaynakVeHedefTuru() {
        String m1 = hata(yaml("    - type: parse\n").replace("type: file, params: { path: " + FIXTURE, "type: kafka, params: { path: x"));
        assertTrue(m1.contains("bilinmeyen kaynak türü 'kafka'"), m1);
        String m2 = hata(yaml("    - type: parse\n").replace("sink: { type: file", "sink: { type: email"));
        assertTrue(m2.contains("bilinmeyen hedef türü 'email' (kayıtlı türler: console, file)"), m2);
    }

    // ---- 3) Eksik parametre ---------------------------------------------------------

    @Test
    void eksikZorunluParametre() {
        String m = hata(yaml("""
                    - type: parse
                    - type: filter
                      params: { field: status, value: 400 }
                """));
        assertTrue(m.contains("stages[1] (filter): zorunlu parametre 'op' eksik"), m);
    }

    @Test
    void paramsBlogunHicOlmamasi() {
        String m = hata(yaml("    - type: parse\n    - type: project\n"));
        assertTrue(m.contains("stages[1] (project): zorunlu parametre 'fields' eksik"), m);
    }

    // ---- 4) Yanlış türde parametre --------------------------------------------------

    @Test
    void yanlisTurdeParametre_sayiYerineMetin() {
        String m = hata(yaml("""
                    - type: parse
                    - type: filter
                      params: { field: status, op: ">=", value: "dört yüz" }
                """));
        assertTrue(m.contains("'status' sayısal bir alan; 'value' tamsayı olmalı, metin \"dört yüz\" verildi"), m);
    }

    @Test
    void yanlisTurdeParametre_listeYerineMetin() {
        String m = hata(yaml("""
                    - type: parse
                    - type: project
                      params: { fields: timestamp }
                """));
        assertTrue(m.contains("'fields' parametresi boş olmayan bir metin listesi (ör. [a, b]) olmalı, metin \"timestamp\" verildi"), m);
    }

    @Test
    void gecersizAlanVeIslec() {
        assertTrue(hata(yaml("    - type: parse\n    - type: filter\n      params: { field: renk, op: '==', value: x }\n"))
                .contains("Bilinmeyen alan: 'renk'"));
        assertTrue(hata(yaml("    - type: parse\n    - type: filter\n      params: { field: path, op: '>=', value: /a }\n"))
                .contains("geçersiz işleç '>='"));
    }

    @Test
    void bilinmeyenParametreYazimHatasi() {
        String m = hata(yaml("    - type: parse\n      params: { formt: clf }\n"));
        assertTrue(m.contains("stages[0] (parse): bilinmeyen parametre 'formt' (geçerli parametreler: format)"), m);
    }

    // ---- 5) Boş işlem hattı ---------------------------------------------------------

    @Test
    void bosIslemHatti() {
        String m = hata(yaml("").replace("  stages:\n", "  stages: []\n"));
        assertTrue(m.contains("işlem hattı boş"), m);
    }

    @Test
    void stagesAnahtariHicYok() {
        String m = hata(yaml("").replace("  stages:\n", ""));
        assertTrue(m.contains("'stages' listesi eksik"), m);
    }

    // ---- Diğer yapılandırma hataları --------------------------------------------------

    @Test
    void asamaSirasiTipUyumsuz() {
        String m = hata(yaml("""
                    - type: filter
                      params: { field: status, op: ">=", value: 400 }
                    - type: parse
                """));
        assertTrue(m.contains("stages[0] (filter): bu aşama LogRecord bekliyor ama önceki adım String üretiyor"), m);
        assertTrue(m.contains("öncesine şu aşamalardan biri gerekli: parse"), m);
    }

    @Test
    void kaynakDosyasiYok() {
        String m = hata(yaml("    - type: parse\n").replace(FIXTURE, "data/olmayan.log"));
        assertTrue(m.contains("source (file): kaynak dosyası bulunamadı"), m);
    }

    @Test
    void yapisalHatalar() {
        assertTrue(hata("baska: 1\n").contains("bilinmeyen anahtar 'baska'"));
        assertTrue(hata("pipeline: 5\n").contains("pipeline: bir eşleme"));
        assertTrue(hata("").contains("'pipeline:' anahtarı yok"));
        assertTrue(hata(yaml("    - type: parse\n").replace("  sink:", "  sinks:")).contains("bilinmeyen anahtar 'sinks'"));
        assertTrue(hata(yaml("    - parse\n")).contains("stages[0]: bir eşleme"));
        assertTrue(hata(yaml("    - type: parse\n      prams: {}\n")).contains("bilinmeyen anahtar 'prams'"));
    }

    @Test
    void yamlSozdizimiHatasi() {
        assertTrue(hata("pipeline:\n  source: { type: file\n").contains("YAML satır 2"));
    }

    @Test
    void dosyaOkunamazsa() {
        ConfigException e = assertThrows(ConfigException.class, () -> loader.load(dir.resolve("yok.yaml")));
        assertTrue(e.getMessage().contains("yapılandırma dosyası okunamadı"), e.getMessage());
    }
}
