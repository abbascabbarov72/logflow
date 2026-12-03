package logflow;

import logflow.config.ConfigException;
import logflow.config.PipelineLoader;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

/**
 * Depodaki GERÇEK yapılandırma dosyaları: aynı kod, üç farklı yapılandırma → üç farklı çıktı.
 * Girdi küçük fixture ile, çıktı geçici klasöre yönlendirilir; geri kalan her şey dosyadaki gibidir.
 */
class ConfigsIntegrationTest {

    @TempDir
    Path dir;

    private List<String> calistir(String config) throws IOException {
        String yaml = Files.readString(Path.of("configs", config + ".yaml"))
                .replace("data/access-small.log", "test/fixtures/access-mini.log")
                .replace("output/" + config + ".txt", "'" + dir.resolve(config + ".txt").toString().replace('\\', '/') + "'");
        PipelineLoader.withDiscoveredFactories().load(yaml, config).pipeline().run();
        return Files.readAllLines(dir.resolve(config + ".txt"));
    }

    @Test
    void hataRaporu() throws IOException {
        assertEquals(List.of(
                "timestamp=2026-09-28T07:00:02Z clientIp=192.0.2.2 status=404 path=/api/items/7",
                "timestamp=2026-09-28T07:00:04Z clientIp=192.0.2.4 status=401 path=/login",
                "timestamp=2026-09-28T07:00:05Z clientIp=192.0.2.5 status=500 path=/api/orders"),
                calistir("error-report"));
    }

    @Test
    void apiTrafigi() throws IOException {
        assertEquals(List.of(
                "timestamp=2026-09-28T07:00:02Z method=GET path=/api/items/7 status=404 bytes=120",
                "timestamp=2026-09-28T07:00:03Z method=POST path=/api/items status=201 bytes=64",
                "timestamp=2026-09-28T07:00:05Z method=GET path=/api/orders status=500 bytes=0"),
                calistir("api-traffic"));
    }

    @Test
    void istemciBazindaBantGenisligi() throws IOException {
        assertEquals(List.of(
                "clientIp=192.0.2.1 requests=1 bytes=512",
                "clientIp=192.0.2.2 requests=1 bytes=120",
                "clientIp=192.0.2.4 requests=1 bytes=88",
                "clientIp=192.0.2.3 requests=1 bytes=64",
                "clientIp=192.0.2.5 requests=1 bytes=0",
                "clientIp=192.0.2.6 requests=1 bytes=0"),
                calistir("bandwidth-by-client"));
    }

    @Test
    void ucYapilandirmaUcFarkliCikti() throws IOException {
        List<String> a = calistir("error-report");
        List<String> b = calistir("api-traffic");
        List<String> c = calistir("bandwidth-by-client");
        assertNotEquals(a, b);
        assertNotEquals(b, c);
        assertNotEquals(a, c);
    }

    @Test
    void depodakiHataliOrneklerinHepsiYuklemedeReddedilir() throws IOException {
        try (var files = Files.list(Path.of("configs", "invalid"))) {
            List<Path> list = files.filter(f -> f.toString().endsWith(".yaml")).sorted().toList();
            assertEquals(5, list.size());
            for (Path f : list) {
                assertThrows(ConfigException.class, () -> PipelineLoader.withDiscoveredFactories().load(f), f.toString());
            }
        }
    }
}
