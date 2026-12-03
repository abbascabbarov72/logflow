package logflow.config;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MiniYamlTest {

    @SuppressWarnings("unchecked")
    private static Map<String, Object> map(Object o) {
        return (Map<String, Object>) o;
    }

    @Test
    void odevdekiOrnekBicimiOkur() {
        String yaml = """
                pipeline:
                  name: error-report

                  source:
                    type: file
                    params: { path: data/access.log }

                  stages:
                    - type: parse
                      params: { format: clf }

                    - type: filter
                      params: { field: status, op: ">=", value: 400 }

                    - type: project
                      params: { fields: [timestamp, clientIp, status, path] }

                  sink:
                    type: file
                    params: { path: out/errors.txt }
                """;
        Map<String, Object> p = map(map(MiniYaml.parse(yaml)).get("pipeline"));
        assertEquals("error-report", p.get("name"));
        assertEquals(Map.of("type", "file", "params", Map.of("path", "data/access.log")), p.get("source"));

        List<?> stages = (List<?>) p.get("stages");
        assertEquals(3, stages.size());
        assertEquals(Map.of("type", "parse", "params", Map.of("format", "clf")), stages.get(0));
        assertEquals(Map.of("field", "status", "op", ">=", "value", 400L), map(stages.get(1)).get("params"));
        assertEquals(List.of("timestamp", "clientIp", "status", "path"),
                map(map(stages.get(2)).get("params")).get("fields"));
    }

    @Test
    void skalerTipleri() {
        Map<String, Object> m = map(MiniYaml.parse("""
                tam: 42
                eksi: -7
                ondalik: 1.5
                dogru: true
                bos: null
                tilde: ~
                tirnakliSayi: "400"
                metin: merhaba dünya, nasılsın
                tek: 'it''s'
                """));
        assertEquals(42L, m.get("tam"));
        assertEquals(-7L, m.get("eksi"));
        assertEquals(1.5, m.get("ondalik"));
        assertEquals(Boolean.TRUE, m.get("dogru"));
        assertNull(m.get("bos"));
        assertNull(m.get("tilde"));
        assertEquals("400", m.get("tirnakliSayi"));
        assertEquals("merhaba dünya, nasılsın", m.get("metin"));
        assertEquals("it's", m.get("tek"));
    }

    @Test
    void blokListeVeYorumlar() {
        Map<String, Object> m = map(MiniYaml.parse("""
                # baştaki yorum
                alanlar:           # satır sonu yorumu
                - timestamp
                - "path # yorum değil"
                ic:
                  - [a, b]
                  - {}
                """));
        assertEquals(List.of("timestamp", "path # yorum değil"), m.get("alanlar"));
        assertEquals(List.of(List.of("a", "b"), Map.of()), m.get("ic"));
    }

    @Test
    void kelimeIciKesmeIsaretiYorumuBozmaz() {
        Map<String, Object> m = map(MiniYaml.parse("name: Abbas'ın raporu # yorum\nb: 'tırnaklı # değil' # yorum\n"));
        assertEquals("Abbas'ın raporu", m.get("name"));
        assertEquals("tırnaklı # değil", m.get("b"));
    }

    @Test
    void windowsYollari() {
        Map<String, Object> m = map(MiniYaml.parse("a: 'C:\\out\\x.txt'\nb: C:\\out\\x.txt\nc: \"C:/out/x.txt\"\n"));
        assertEquals("C:\\out\\x.txt", m.get("a"));
        assertEquals("C:\\out\\x.txt", m.get("b"));
        assertEquals("C:/out/x.txt", m.get("c"));
        // Çift tırnakta \o geçersiz kaçış dizisidir — sessizce bozmak yerine açık hata verilir.
        ConfigException e = assertThrows(ConfigException.class, () -> MiniYaml.parse("p: \"C:\\out\\x.txt\""));
        assertTrue(e.getMessage().contains("geçersiz kaçış dizisi"), e.getMessage());
        assertEquals("a\"b\\c", map(MiniYaml.parse("q: \"a\\\"b\\\\c\"")).get("q"));
    }

    @Test
    void bosBelgeBosEsleme() {
        assertTrue(map(MiniYaml.parse("  \n# sadece yorum\n")).isEmpty());
    }

    @Test
    void hatalarSatirNumarasiylaBildirilir() {
        ConfigException e = assertThrows(ConfigException.class, () -> MiniYaml.parse("a: 1\n\tb: 2\n"));
        assertTrue(e.getMessage().contains("satır 2"), e.getMessage());
        assertTrue(e.getMessage().contains("sekme"), e.getMessage());

        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: { b: 1"));        // kapanmamış
        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: [1, 2"));          // kapanmamış
        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: 1\na: 2"));        // tekrar eden anahtar
        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: \"tırnak"));       // kapanmamış tırnak
        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: 1\n    b: 2"));    // beklenmeyen girinti
        assertThrows(ConfigException.class, () -> MiniYaml.parse("sadece metin"));      // anahtar yok
        assertThrows(ConfigException.class, () -> MiniYaml.parse("a: |\n  çok satır")); // desteklenmiyor
    }
}
