package logflow;

import logflow.config.LoadedPipeline;
import logflow.config.PipelineLoader;
import logflow.core.PipelineException;
import logflow.core.RunSummary;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Kaos testi (Artım 5): depodaki GERÇEK yapılandırma (configs/dirty-data.yaml) ve hocanın verdiği
 * kasıtlı bozuk dosya (data/access-dirty.log). Pipeline çökmeden bitmeli, geçerli 3 kayıt ana hedefe,
 * bozuk 7 kaydın her biri dead-letter'a gitmeli ve özet denklemi tam tutmalı.
 *
 * <pre>
 * satır  içerik                                   kim yakalar        politika
 *  1     # yorum                                  kaynak (yok sayar) —
 *  2,3,6 geçerli                                  —                  ana hedef
 *  4     kesik zaman damgası                      parse              dead_letter
 *  5     negatif bayt (-45)                       validate (ranges)  dead_letter
 *  7     1970 zaman damgası                       validate (timestamp) dead_letter
 *  8     2099 zaman damgası                       validate (timestamp) dead_letter
 *  9     eksik bayt ve sonraki alanlar            parse              dead_letter
 * 10     user-agent'ta 0xFF 0xFE 0xFA             kaynak (UTF-8)     dead_letter
 * 11     102400 baytlık tek satır                 kaynak (maxLineBytes) dead_letter
 * </pre>
 */
class DirtyDataChaosTest {

    @TempDir
    Path dir;

    private Path main;
    private Path dead;

    private LoadedPipeline yukle(String config, String... degisimler) throws IOException {
        main = dir.resolve(config + ".txt");
        dead = dir.resolve(config + ".dead-letter.txt");
        String yaml = Files.readString(Path.of("configs", config + ".yaml"))
                .replace("output/" + config + ".txt", "'" + main.toString().replace('\\', '/') + "'")
                .replace("output/" + config + ".dead-letter.txt", "'" + dead.toString().replace('\\', '/') + "'");
        for (int i = 0; i < degisimler.length; i += 2) {
            assertTrue(yaml.contains(degisimler[i]), degisimler[i]);
            yaml = yaml.replace(degisimler[i], degisimler[i + 1]);
        }
        return PipelineLoader.withDiscoveredFactories().load(yaml, config);
    }

    @Test
    void kirliDosyaTamamlanirGecerlilerAnaHedefeBozuklarDeadLetteraGider() throws IOException {
        RunSummary s = yukle("dirty-data").pipeline().run();

        assertEquals(List.of(
                "timestamp=2026-10-15T10:15:32Z clientIp=192.0.2.10 method=GET path=/index.html status=200 bytes=1234",
                "timestamp=2026-10-15T10:16:05Z clientIp=198.51.100.22 method=POST path=/api/login status=401 bytes=287",
                "timestamp=2026-10-15T10:17:41Z clientIp=203.0.113.7 method=GET path=/images/logo.png status=304 bytes=0"),
                Files.readAllLines(main));

        List<String> dl = Files.readAllLines(dead);
        assertEquals(7, dl.size());
        String[][] beklenen = {
                {"stage=parse", "CLF biçimine uymuyor", "raw=\"192.0.2.44 - - [15/Oct/2026:10:18:\""},
                {"stage=validate", "bytes=-45 izin verilen aralığın dışında", "/download"},
                {"stage=validate", "timestamp=1970-01-01T00:00:00Z çok eski", "/old"},
                {"stage=validate", "timestamp=2099-12-31T23:59:59Z çok ileri", "/future"},
                {"stage=parse", "CLF biçimine uymuyor", "/broken"},
                {"stage=source", "satır 10: geçersiz UTF-8 bayt dizisi", "\\\\xFF\\\\xFE\\\\xFA"},
                {"stage=source", "satır 11: satır çok uzun (102400 bayt; sınır maxLineBytes=8192)", "/huge"},
        };
        for (int i = 0; i < beklenen.length; i++) {
            for (String parca : beklenen[i]) {
                assertTrue(dl.get(i).contains(parca), "dead-letter satır " + (i + 1) + ": " + parca + " yok → " + dl.get(i));
            }
        }
        assertTrue(dl.get(6).length() < 500, "100 KiB'lık satırın tamamı değil, önizlemesi yazılmalı");

        // Muhasebe: okunan 10 = yazılan 3 + elenen 0 + atlanan 0 + dead-letter 7
        assertTrue(s.completed());
        assertTrue(s.reconciles());
        assertEquals(10, s.recordsRead());
        assertEquals(3, s.written());
        assertEquals(7, s.deadLettered());
        assertEquals(7, s.deadLetterWritten());
        assertEquals(0, s.skipped());
        assertEquals(0, s.dropped());
        assertEquals(2, s.source().deadLettered());
        assertEquals(8, s.component("parse").in());
        assertEquals(2, s.component("parse").deadLettered());
        assertEquals(6, s.component("validate").in());
        assertEquals(3, s.component("validate").deadLettered());
        assertEquals(3, s.component("project").out());
        assertEquals("  denklem: okunan 10 = yazılan 3 + elenen 0 + atlanan 0 + dead-letter 7  [tutarlı]",
                s.lines().get(s.lines().size() - 1));
        assertEquals(7L, s.metrics().get("records_dead_lettered"));
    }

    @Test
    void ayniDosyaSkipPolitikasiylaAtlarVeSayar() throws IOException {
        RunSummary s = yukle("dirty-data", "onError: dead_letter ", "onError: skip ").pipeline().run();
        assertEquals(3, Files.readAllLines(main).size());
        assertEquals(List.of(), Files.readAllLines(dead));
        assertEquals(7, s.skipped());
        assertEquals(0, s.deadLettered());
        assertTrue(s.reconciles());
    }

    @Test
    void ayniDosyaFailFastIleIlkBozukSatirdaDurur() throws IOException {
        LoadedPipeline p = yukle("dirty-data", "onError: dead_letter ", "onError: fail_fast ");
        PipelineException e = assertThrows(PipelineException.class, () -> p.pipeline().run());
        assertTrue(e.getMessage().contains("'parse' bir kaydı işleyemedi"), e.getMessage());
        RunSummary s = p.pipeline().lastRun();
        assertFalse(s.completed());
        assertEquals(2, s.written(), "durmadan önceki iki geçerli kayıt yazılmış ve dosya kapatılmış olmalı");
        assertEquals(2, Files.readAllLines(main).size());
        assertEquals(3, s.recordsRead());
    }

    @Test
    void satirSiniriYukseltilinceDevSatirGecerliKayitOlur() throws IOException {
        RunSummary s = yukle("dirty-data", "maxLineBytes: 8192", "maxLineBytes: 200000").pipeline().run();
        assertEquals(4, s.written());
        assertEquals(6, s.deadLettered());
        assertTrue(s.reconciles());
    }

    @Test
    void bosDosyaCokmedenSifirSayaclaBiter() throws IOException {
        RunSummary s = yukle("empty-input").pipeline().run();
        assertTrue(s.completed());
        assertTrue(s.reconciles());
        assertEquals(0, s.recordsRead());
        assertEquals(0, s.written());
        assertEquals(0, s.deadLettered());
        assertEquals(List.of(), Files.readAllLines(main));
        assertEquals(List.of(), Files.readAllLines(dead));
    }
}
