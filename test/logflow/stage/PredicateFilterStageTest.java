package logflow.stage;

import logflow.model.LogRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static logflow.testing.Records.kayit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;

class PredicateFilterStageTest {

    private static List<LogRecord> calistir(PredicateFilterStage stage, LogRecord... kayitlar) {
        CollectingEmitter<LogRecord> out = new CollectingEmitter<>();
        for (LogRecord r : kayitlar) {
            stage.process(r, out);
        }
        return out.items();
    }

    @Test
    void kosulSaglanirsaAyniKaydiIletir() {
        LogRecord r = kayit(404, "/x");
        List<LogRecord> sonuc = calistir(new PredicateFilterStage(x -> true), r);
        assertSame(r, sonuc.get(0));
    }

    @Test
    void kosulSaglanmazsaHicbirSeyYaymaz() {
        assertEquals(List.of(), calistir(new PredicateFilterStage(x -> false), kayit(200, "/")));
    }

    @Test
    void minStatusSinirDegeri() {
        PredicateFilterStage f = new PredicateFilterStage(Filters.minStatus(400));
        List<LogRecord> sonuc = calistir(f, kayit(399, "/a"), kayit(400, "/b"), kayit(503, "/c"));
        assertEquals(List.of("/b", "/c"), sonuc.stream().map(LogRecord::path).toList());
    }

    @Test
    void pathPrefixYalnizcaOnekiEsleyenler() {
        PredicateFilterStage f = new PredicateFilterStage(Filters.pathPrefix("/api"));
        List<LogRecord> sonuc = calistir(f, kayit(200, "/api/items"), kayit(200, "/static/api.js"),
                kayit(200, "/api"), kayit(200, "/"));
        assertEquals(List.of("/api/items", "/api"), sonuc.stream().map(LogRecord::path).toList());
    }

    @Test
    void zamanAraligiBaslangicDahilBitisHaric() {
        PredicateFilterStage f = new PredicateFilterStage(Filters.between(
                Instant.parse("2026-09-28T07:00:00Z"), Instant.parse("2026-09-28T08:00:00Z")));
        List<LogRecord> sonuc = calistir(f,
                kayit(200, "/once", "2026-09-28T06:59:59Z"),
                kayit(200, "/bas", "2026-09-28T07:00:00Z"),
                kayit(200, "/orta", "2026-09-28T07:30:00Z"),
                kayit(200, "/bitis", "2026-09-28T08:00:00Z"));
        assertEquals(List.of("/bas", "/orta"), sonuc.stream().map(LogRecord::path).toList());
    }

    @Test
    void zamanAraligiAcikUclar() {
        PredicateFilterStage sadeceBas = new PredicateFilterStage(
                Filters.between(Instant.parse("2026-09-28T07:00:00Z"), null));
        assertEquals(1, calistir(sadeceBas, kayit(200, "/", "2030-01-01T00:00:00Z")).size());
        PredicateFilterStage sadeceSon = new PredicateFilterStage(
                Filters.between(null, Instant.parse("2026-09-28T07:00:00Z")));
        assertEquals(1, calistir(sadeceSon, kayit(200, "/", "2000-01-01T00:00:00Z")).size());
    }

    @Test
    void sayaclarDegerlendirmeVeGecenleriTutar() {
        PredicateFilterStage f = new PredicateFilterStage("hatalar", Filters.minStatus(400));
        calistir(f, kayit(200, "/"), kayit(404, "/"), kayit(500, "/"));
        assertEquals("hatalar", f.name());
        assertEquals(3, f.evaluatedCount());
        assertEquals(2, f.passedCount());
    }

    @Test
    void nullKosulKabulEdilmez() {
        assertThrows(NullPointerException.class, () -> new PredicateFilterStage(null));
    }
}
