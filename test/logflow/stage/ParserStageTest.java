package logflow.stage;

import logflow.model.LogRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** ParserStage testleri — dosya okumaz; dizgi verir, CollectingEmitter ile yakalar. */
class ParserStageTest {

    private static final String VALID =
            "192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET /products HTTP/1.1\" 200 24499 \"-\" \"curl/8.4.0\"";

    private ParserStage parser;
    private CollectingEmitter<LogRecord> out;

    @BeforeEach
    void setUp() {
        parser = new ParserStage();
        out = new CollectingEmitter<>();
    }

    private void feed(String line) {
        parser.process(line, out);
    }

    @Test
    void gecerliSatirTumAlanlariAyristirir() {
        feed(VALID);
        LogRecord r = out.only();
        assertEquals(Instant.parse("2026-09-28T07:00:08Z"), r.timestamp());
        assertEquals("192.0.2.36", r.clientIp());
        assertEquals("GET", r.method());
        assertEquals("/products", r.path());
        assertEquals(200, r.status());
        assertEquals(24499, r.bytes());
        assertEquals("curl/8.4.0", r.userAgent());
        assertEquals(VALID, r.raw());
        assertTrue(r.attributes().isEmpty());
        assertEquals(0, parser.skippedCount());
    }

    @Test
    void eksikAlanAtlanirVeSayilir() {
        feed("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET /products HTTP/1.1\" 200");
        assertEquals(0, out.size());
        assertEquals(1, parser.skippedCount());
    }

    @Test
    void hataliZamanDamgasiAtlanir() {
        feed("192.0.2.36 - - [31/Foo/2026:99:00:08 +0000] \"GET / HTTP/1.1\" 200 10");
        assertEquals(0, out.size());
        assertEquals(1, parser.skippedCount());
    }

    @Test
    void sayisalOlmayanDurumKoduAtlanir() {
        feed("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" OK 10");
        assertEquals(0, out.size());
        assertEquals(1, parser.skippedCount());
    }

    @Test
    void aralikDisiDurumKoduAtlanir() {
        feed("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 999 10");
        assertEquals(0, out.size());
        assertEquals(1, parser.skippedCount());
    }

    @Test
    void bosSatirAtlanir() {
        feed("");
        feed("   ");
        assertEquals(0, out.size());
        assertEquals(2, parser.skippedCount());
    }

    @Test
    void fazladanBosluklarTolereEdilir() {
        feed("   192.0.2.36   -  -   [28/Sep/2026:07:00:08 +0000]   \"GET   /products   HTTP/1.1\"   200   512   ");
        LogRecord r = out.only();
        assertEquals("/products", r.path());
        assertEquals(512, r.bytes());
    }

    @Test
    void bosluklarIcerenTirnakliUserAgent() {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 200 100 \"-\" "
                + "\"Mozilla/5.0 (Windows NT 10.0; Win64; x64)\"");
        assertEquals("Mozilla/5.0 (Windows NT 10.0; Win64; x64)", out.only().userAgent());
    }

    @Test
    void sorguDizesiYoldaKorunur() {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET /search?q=java&page=2 HTTP/1.1\" 200 100");
        assertEquals("/search?q=java&page=2", out.only().path());
    }

    @Test
    void clfUserAgentsizVeTireBoyut() {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 304 -");
        LogRecord r = out.only();
        assertEquals(0, r.bytes());
        assertEquals("-", r.userAgent());
    }

    @Test
    void zamanDilimiUtcyeCevrilir() {
        feed("192.0.2.1 - - [28/Sep/2026:10:00:00 +0300] \"GET / HTTP/1.1\" 200 1");
        assertEquals(Instant.parse("2026-09-28T07:00:00Z"), out.only().timestamp());
    }

    @Test
    void hataliSatirSonrakiGecerliSatiriEngellemez() {
        feed("bozuk satir");
        feed(VALID);
        assertEquals(1, out.size());
        assertEquals(1, parser.skippedCount());
    }
}
