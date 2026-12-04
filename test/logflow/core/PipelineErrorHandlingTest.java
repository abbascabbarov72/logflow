package logflow.core;

import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Artım 5: hata politikaları, dead-letter kanalı ve çalışma özeti (dosya kullanmadan). */
class PipelineErrorHandlingTest {

    private static Source<String> kaynak(String... s) {
        return out -> {
            for (String x : s) {
                out.emit(x);
            }
        };
    }

    /** "x" ile başlayan girdileri reddeden, diğerlerini büyük harfe çeviren aşama. */
    private static final Stage<String, String> BUYUT = (in, out) -> {
        if (in.startsWith("x")) {
            throw new StageException("bozuk: " + in);
        }
        out.emit(in.toUpperCase());
    };

    /** open/close olaylarını kaydeden hedef. */
    private static final class Hedef<T> implements Sink<T> {
        final List<T> items = new ArrayList<>();
        final List<String> olaylar;
        final String ad;

        Hedef(String ad, List<String> olaylar) {
            this.ad = ad;
            this.olaylar = olaylar;
        }

        @Override
        public void open() {
            olaylar.add(ad + "-open");
        }

        @Override
        public void consume(T item) {
            items.add(item);
        }

        @Override
        public void close() {
            olaylar.add(ad + "-close");
        }
    }

    @Test
    void skipKaydiAtarVeSayar() {
        CollectingEmitter<String> c = new CollectingEmitter<>();
        RunSummary s = PipelineBuilder.from(kaynak("a", "x1", "b", "x2"))
                .via("buyut", BUYUT, ErrorPolicy.skip())
                .to(c::emit).run();
        assertEquals(List.of("A", "B"), c.items());
        assertEquals(2, s.component("buyut").skipped());
        assertEquals(4, s.recordsRead());
        assertEquals(2, s.written());
        assertTrue(s.completed());
        assertTrue(s.reconciles());
    }

    @Test
    void deadLetterTanilamaBilgisiyleIkinciHedefeGider() {
        Instant t = Instant.parse("2026-10-15T10:00:00Z");
        List<String> olaylar = new ArrayList<>();
        Hedef<Object> ana = new Hedef<>("ana", olaylar);
        Hedef<FailedRecord> dl = new Hedef<>("dl", olaylar);
        Pipeline p = PipelineBuilder.from(kaynak("a", "x1"))
                .via("buyut", BUYUT, ErrorPolicy.deadLetter())
                .deadLetterTo(dl)
                .to(ana)
                .withClock(Clock.fixed(t, ZoneOffset.UTC));
        RunSummary s = p.run();

        assertEquals(List.of("A"), ana.items);
        FailedRecord f = dl.items.get(0);
        assertEquals(1, dl.items.size());
        assertEquals("x1", f.rawInput());
        assertEquals("buyut", f.stageName());
        assertEquals("bozuk: x1", f.reason());
        assertEquals(t, f.timestamp());
        assertEquals("2026-10-15T10:00:00Z stage=buyut reason=\"bozuk: x1\" raw=\"x1\"", f.toString());
        assertEquals(1, s.deadLettered());
        assertEquals(1, s.deadLetterWritten());
        assertTrue(s.reconciles());
        // Yaşam döngüsü: dead-letter hedefi ana hedeften sonra açılır, ondan önce kapanır
        assertEquals(List.of("ana-open", "dl-open", "dl-close", "ana-close"), olaylar);
    }

    @Test
    void failFastDururOzetHataDurumundaDaVardir() {
        List<String> olaylar = new ArrayList<>();
        Hedef<Object> ana = new Hedef<>("ana", olaylar);
        Pipeline p = PipelineBuilder.from(kaynak("a", "x1", "b"))
                .via("buyut", BUYUT, ErrorPolicy.failFast())
                .to(ana);
        PipelineException e = assertThrows(PipelineException.class, p::run);
        assertInstanceOf(StageException.class, e.getCause());
        assertTrue(e.getMessage().contains("'buyut' bir kaydı işleyemedi ve politika fail_fast — durduruldu: bozuk: x1"),
                e.getMessage());
        assertEquals(List.of("A"), ana.items, "hatadan sonraki 'b' işlenmemeli");
        assertEquals(List.of("ana-open", "ana-close"), olaylar);

        RunSummary s = p.lastRun();
        assertFalse(s.completed());
        assertEquals(e.getMessage(), s.failure());
        assertEquals(1, s.component("buyut").failed());
        assertEquals(2, s.recordsRead());
        assertTrue(s.lines().get(0).contains("YARIDA KESİLDİ"));
    }

    @Test
    void retryGeciciHatadaBasarir() {
        int[] deneme = {0};
        Stage<String, String> dengesiz = (in, out) -> {
            if (deneme[0]++ < 2) {
                throw new StageException("geçici ağ hatası");
            }
            out.emit(in);
        };
        CollectingEmitter<String> c = new CollectingEmitter<>();
        RunSummary s = PipelineBuilder.from(kaynak("a"))
                .via("g", dengesiz, ErrorPolicy.retry(3)).to(c::emit).run();
        assertEquals(List.of("a"), c.items());
        assertEquals(2, s.component("g").retries());
        assertEquals(0, s.component("g").failed());
        assertTrue(s.reconciles());
    }

    @Test
    void retryTukenincesonrakiPolitikaUygulanir() {
        Stage<String, String> hepHata = (in, out) -> {
            throw new StageException("kalıcı hata");
        };
        Hedef<FailedRecord> dl = new Hedef<>("dl", new ArrayList<>());
        RunSummary s = PipelineBuilder.from(kaynak("a", "b"))
                .via("g", hepHata, ErrorPolicy.retry(2, ErrorPolicy.deadLetter()))
                .deadLetterTo(dl).to(x -> { }).run();
        assertEquals(4, s.component("g").retries());
        assertEquals(2, s.component("g").deadLettered());
        assertEquals("kalıcı hata (2 tekrar denemeden sonra)", dl.items.get(0).reason());
        assertTrue(s.reconciles());

        PipelineException e = assertThrows(PipelineException.class, () -> PipelineBuilder.from(kaynak("a"))
                .via("g", hepHata, ErrorPolicy.retry(1)).to(x -> { }).run());
        assertTrue(e.getMessage().contains("politika retry(1) — durduruldu: kalıcı hata (1 tekrar denemeden sonra)"), e.getMessage());
    }

    /** Çıktı yaydıktan sonra hata veren kayıt tekrar denenmez: aksi hâlde aşağıda çift kayıt oluşur. */
    @Test
    void yarimCiktiUretenKayitTekrarDenenmez() {
        Stage<String, String> yarim = (in, out) -> {
            out.emit(in + "-1");
            throw new StageException("ikinci parçada hata");
        };
        CollectingEmitter<String> c = new CollectingEmitter<>();
        RunSummary s = PipelineBuilder.from(kaynak("a"))
                .via("y", yarim, ErrorPolicy.retry(3, ErrorPolicy.skip())).to(c::emit).run();
        assertEquals(List.of("a-1"), c.items());
        assertEquals(0, s.component("y").retries());
        assertEquals(1, s.component("y").skipped());
        assertEquals(1, s.component("y").generated());
        assertTrue(s.reconciles());
    }

    @Test
    void kaynakReddiKaynakPolitikasiylaIslenir() {
        Source<String> kirli = new Source<>() {
            @Override
            public void produce(Emitter<String> out) {
                throw new AssertionError("pipeline reddetme kanallı sürümü çağırmalı");
            }

            @Override
            public void produce(Emitter<String> out, RecordRejects rejects) {
                out.emit("a");
                rejects.reject("\\xFF", new StageException("geçersiz bayt"));
                out.emit("b");
            }
        };
        Hedef<FailedRecord> dl = new Hedef<>("dl", new ArrayList<>());
        CollectingEmitter<String> c = new CollectingEmitter<>();
        RunSummary s = PipelineBuilder.from(kirli).onSourceError(ErrorPolicy.deadLetter())
                .deadLetterTo(dl).to(c::emit).run();
        assertEquals(List.of("a", "b"), c.items());
        assertEquals("source", dl.items.get(0).stageName());
        assertEquals(3, s.recordsRead());
        assertEquals(1, s.source().deadLettered());
        assertTrue(s.reconciles());

        PipelineException e = assertThrows(PipelineException.class,
                () -> PipelineBuilder.from(kirli).to(x -> { }).run());
        assertTrue(e.getMessage().contains("'source' bir kaydı işleyemedi"), e.getMessage());
    }

    @Test
    void programHatasiKayitHatasiSayilmaz() {
        Stage<String, String> bug = (in, out) -> {
            throw new NullPointerException("hata");
        };
        PipelineException e = assertThrows(PipelineException.class, () -> PipelineBuilder.from(kaynak("a"))
                .via("bug", bug, ErrorPolicy.skip()).to(x -> { }).run());
        assertTrue(e.getMessage().contains("'bug' beklenmeyen hata (program hatası"), e.getMessage());
        assertInstanceOf(NullPointerException.class, e.getCause());
    }

    @Test
    void hedefYazmaHatasiPipelineiDurdurur() {
        Sink<Object> dolu = item -> {
            throw new java.io.UncheckedIOException(new java.io.IOException("disk dolu"));
        };
        PipelineException e = assertThrows(PipelineException.class,
                () -> PipelineBuilder.from(kaynak("a")).via("b", BUYUT, ErrorPolicy.skip()).to(dolu).run());
        assertTrue(e.getMessage().startsWith("hedefe yazılamadı"), e.getMessage());
    }

    @Test
    void deadLetterPolitikasiHedefsizKurulamaz() {
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> PipelineBuilder.from(kaynak("a"))
                .via("b", BUYUT, ErrorPolicy.deadLetter()).to(x -> { }));
        assertTrue(e.getMessage().contains("b: dead_letter politikası bir dead-letter hedefi gerektirir"), e.getMessage());
        assertThrows(IllegalArgumentException.class, () -> PipelineBuilder.from(kaynak("a"))
                .onSourceError(ErrorPolicy.retry(2)).to(x -> { }));
    }

    @Test
    void ayniAdliAsamalarBenzersizlestirilir() {
        Pipeline p = PipelineBuilder.from(kaynak("a"))
                .via("f", BUYUT, ErrorPolicy.skip())
                .via("f", BUYUT, ErrorPolicy.skip())
                .via("source", BUYUT, ErrorPolicy.skip())
                .to(x -> { });
        assertEquals(List.of("f", "f#2", "source#2"), p.stageNames());
    }

    @Test
    void ozetMetrikleriVeDenklemSatiri() {
        RunSummary s = PipelineBuilder.from(kaynak("a", "x"))
                .via("buyut", BUYUT, ErrorPolicy.skip()).to(x -> { }).run();
        assertEquals(2L, s.metrics().get("records_read"));
        assertEquals(1L, s.metrics().get("records_written"));
        assertEquals(1L, s.metrics().get("component.buyut.skipped"));
        assertEquals(1L, s.metrics().get("completed"));
        assertTrue(s.metrics().containsKey("wall_clock_ms"));
        String denklem = s.lines().get(s.lines().size() - 1);
        assertEquals("  denklem: okunan 2 = yazılan 1 + elenen 0 + atlanan 1 + dead-letter 0  [tutarlı]", denklem);
    }

    @Test
    void lastRunCalismadanOnceNullTekrarCalistirmaSifirdanSayar() {
        CollectingEmitter<String> c = new CollectingEmitter<>();
        Pipeline p = PipelineBuilder.from(kaynak("a")).to(c::emit);
        assertNull(p.lastRun());
        RunSummary s1 = p.run();
        RunSummary s2 = p.run();
        assertSame(s2, p.lastRun());
        assertEquals(1, s1.written());
        assertEquals(1, s2.written());
    }

    @Test
    void tutarsizSayaclarYakalanir() {
        ComponentStats src = new ComponentStats("source", "skip", 3, 3, 0, 0, 0, 0, 0, 0);
        ComponentStats st = new ComponentStats("s", "skip", 3, 2, 0, 0, 0, 0, 0, 0); // bir kayıt kayboldu
        RunSummary s = new RunSummary(List.of(src, st), 2, 0, java.time.Duration.ZERO, true, null);
        assertFalse(s.reconciles());
        assertTrue(s.lines().get(s.lines().size() - 1).contains("[TUTARSIZ"));
    }
}
