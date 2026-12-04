package logflow.config;

import logflow.core.PipelineException;
import logflow.core.RunSummary;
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
                      onError: skip
                    - type: filter
                      params: { field: status, op: ">=", value: 400 }
                    - type: project
                      params: { fields: [timestamp, status, path] }
                """), "test.yaml");

        assertEquals("test", p.name());
        assertEquals(3, p.pipeline().stageCount());
        assertEquals(List.of("parse", "filter", "project"), p.pipeline().stageNames());
        assertInstanceOf(ParserStage.class, p.components().get(1));
        assertInstanceOf(PredicateFilterStage.class, p.components().get(2));
        assertInstanceOf(ProjectionStage.class, p.components().get(3));
        assertInstanceOf(FileSink.class, p.components().get(4));

        RunSummary s = p.pipeline().run();
        assertEquals(List.of(
                "timestamp=2026-09-28T07:00:02Z status=404 path=/api/items/7",
                "timestamp=2026-09-28T07:00:04Z status=401 path=/login",
                "timestamp=2026-09-28T07:00:05Z status=500 path=/api/orders"),
                Files.readAllLines(Path.of(out())));
        assertEquals(List.of(
                "kaynak " + FIXTURE.replace('/', java.io.File.separatorChar)
                        + ": 7 satır okundu (0 boş/yorum satırı yok sayıldı, 0 satır reddedildi)",
                "filtre status >= 400: 6 kayıt değerlendirildi, 3 geçti",
                "3 kayıt " + out().replace('/', java.io.File.separatorChar) + " dosyasına yazıldı"),
                p.summaries());
        assertEquals(1, s.component("parse").skipped());
        assertEquals("skip", s.component("parse").policy());
        assertEquals("fail_fast", s.component("filter").policy());
        assertTrue(s.reconciles());
    }

    @Test
    void varsayilanPolitikaFailFastBozukSatirdaDurur() {
        LoadedPipeline p = loader.load(yaml("    - type: parse\n"), "test.yaml");
        PipelineException e = assertThrows(PipelineException.class, () -> p.pipeline().run());
        assertTrue(e.getMessage().contains("'parse' bir kaydı işleyemedi ve politika fail_fast"), e.getMessage());
        assertFalse(p.pipeline().lastRun().completed());
        assertEquals(1, p.pipeline().lastRun().component("parse").failed());
    }

    // ---- Artım 5: hata politikaları ve dead-letter yapılandırması ---------------------

    @Test
    void pipelineDuzeyiVarsayilanVeAsamaDuzeyiGecersizKilma() throws IOException {
        String dl = dir.resolve("dl.txt").toString().replace('\\', '/');
        LoadedPipeline p = loader.load("pipeline:\n"
                + "  onError: dead_letter\n"
                + "  source: { type: file, params: { path: " + FIXTURE + " } }\n"
                + "  stages:\n"
                + "    - type: parse\n"
                + "    - type: filter\n"
                + "      name: hatalar\n"
                + "      params: { field: status, op: '>=', value: 400 }\n"
                + "      onError: 'retry(2, skip)'\n"
                + "  sink: { type: file, params: { path: '" + out() + "' } }\n"
                + "  deadLetter: { type: file, params: { path: '" + dl + "' } }\n", "test.yaml");
        RunSummary s = p.pipeline().run();
        assertEquals("dead_letter", s.source().policy());
        assertEquals("dead_letter", s.component("parse").policy());
        assertEquals("retry(2, skip)", s.component("hatalar").policy());
        assertEquals(1, s.deadLettered());
        List<String> dead = Files.readAllLines(Path.of(dl));
        assertEquals(1, dead.size());
        assertTrue(dead.get(0).contains("stage=parse"), dead.get(0));
        assertTrue(dead.get(0).endsWith("raw=\"bu satir bozuk\""), dead.get(0));
        assertTrue(s.reconciles());
    }

    @Test
    void deadLetterPolitikasiHedefsizKullanilamaz() {
        String m = hata(yaml("    - type: parse\n      onError: dead_letter\n"));
        assertTrue(m.contains("stages[0] (parse): dead_letter politikası kullanılıyor ama 'deadLetter' hedefi tanımlı değil"), m);
        String m2 = hata(yaml("    - type: parse\n").replace("  stages:", "  onError: 'retry(3, dead_letter)'\n  stages:"));
        assertTrue(m2.contains("source, stages[0] (parse): dead_letter"), m2);
    }

    @Test
    void gecersizPolitikaMetni() {
        String m = hata(yaml("    - type: parse\n      onError: atla\n"));
        assertTrue(m.contains("stages[0] (parse).onError: geçersiz hata politikası 'atla' (geçerli: fail_fast, skip, dead_letter"), m);
        assertTrue(hata(yaml("    - type: parse\n      onError: 'retry(0)'\n")).contains("retry sayısı 1..10"));
        assertTrue(hata(yaml("    - type: parse\n      onError: 'retry(99)'\n")).contains("retry sayısı 1..10"));
        assertTrue(hata(yaml("    - type: parse\n      onError: 'retry(2, retry(1))'\n")).contains("geçersiz hata politikası"));
        assertTrue(hata(yaml("    - type: parse\n      onError: 5\n")).contains("hata politikası metin olmalı"));
    }

    @Test
    void kaynakIcinRetryKullanilamaz() {
        String m = hata(yaml("    - type: parse\n").replace("params: { path: " + FIXTURE + " } }",
                "params: { path: " + FIXTURE + " }, onError: 'retry(2)' }"));
        assertTrue(m.contains("source.onError: kaynak için retry kullanılamaz"), m);
    }

    @Test
    void hedefIcinOnErrorTanimsizAnahtardir() {
        String m = hata(yaml("    - type: parse\n").replace("cikti.txt' } }", "cikti.txt' }, onError: skip }"));
        assertTrue(m.contains("sink: bilinmeyen anahtar 'onError'"), m);
    }

    @Test
    void deadLetterHedefiDogrulanir() {
        String y = yaml("    - type: parse\n");
        assertTrue(hata(y + "  deadLetter: { type: kafka }\n").contains("deadLetter: bilinmeyen hedef türü 'kafka'"));
        assertTrue(hata(y + "  deadLetter: { type: file }\n").contains("deadLetter (file): zorunlu parametre 'path' eksik"));
    }

    @Test
    void kaynakParametreleri() {
        String base = "params: { path: " + FIXTURE + " }";
        assertTrue(hata(yaml("    - type: parse\n").replace(base, "params: { path: " + FIXTURE + ", maxLineBytes: 0 }"))
                .contains("'maxLineBytes' 1..16777216 aralığında olmalı, 0 verildi"));
        assertTrue(hata(yaml("    - type: parse\n").replace(base, "params: { path: " + FIXTURE + ", maxLineBytes: '8k' }"))
                .contains("'maxLineBytes' parametresi bir tamsayı olmalı"));
        loader.load(yaml("    - type: parse\n").replace(base, "params: { path: " + FIXTURE + ", maxLineBytes: 100, commentPrefix: '' }"), "t");
    }

    @Test
    void dogrulamaKurallariYuklemedeDenetlenir() {
        String pre = "    - type: parse\n    - type: validate\n      params: ";
        assertTrue(hata(yaml("    - type: parse\n    - type: validate\n"))
                .contains("en az bir doğrulama kuralı gerekli"));
        assertTrue(hata(yaml(pre + "{ ranges: { status: [100] } }\n"))
                .contains("ranges.status [en az, en çok] biçiminde iki tamsayı olmalı"));
        assertTrue(hata(yaml(pre + "{ ranges: { path: [1, 2] } }\n"))
                .contains("'range' yalnızca sayısal alanlar için: path"));
        assertTrue(hata(yaml(pre + "{ ranges: { status: [600, 100] } }\n"))
                .contains("status aralığı geçersiz"));
        assertTrue(hata(yaml(pre + "{ required: [bytes] }\n"))
                .contains("'required' yalnızca metin alanları için: bytes"));
        assertTrue(hata(yaml(pre + "{ timestamp: { notBefore: dün } }\n"))
                .contains("timestamp.notBefore ISO-8601 zaman olmalı"));
        assertTrue(hata(yaml(pre + "{ timestamp: { after: \"2000-01-01T00:00:00Z\" } }\n"))
                .contains("timestamp: bilinmeyen anahtar 'after'"));
        assertTrue(hata(yaml(pre + "{ timestamp: { notBefore: \"2030-01-01T00:00:00Z\", notAfter: \"2000-01-01T00:00:00Z\" } }\n"))
                .contains("timestamp aralığı geçersiz"));
        assertTrue(hata(yaml(pre + "{ ipFormat: evet }\n"))
                .contains("'ipFormat' parametresi true ya da false olmalı"));
        assertTrue(hata(yaml(pre + "{ ipFormat: true, strict: true }\n"))
                .contains("bilinmeyen parametre 'strict'"));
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
        assertTrue(m.contains("kayıtlı türler: aggregate, filter, parse, project, validate"), m);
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
