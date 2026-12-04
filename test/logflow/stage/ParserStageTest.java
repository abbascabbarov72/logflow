package logflow.stage;

import logflow.core.StageException;
import logflow.model.LogRecord;
import logflow.testing.CollectingEmitter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * ParserStage testleri — dosya okumaz; dizgi verir, CollectingEmitter ile yakalar.
 * Artım 5: bozuk satır atlanmaz, nedeni söyleyen bir StageException fırlatılır
 * (ne olacağına pipeline'daki hata politikası karar verir).
 */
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

    private void feed(String line) throws StageException {
        parser.process(line, out);
    }

    /** Satır reddedilmeli, hiçbir şey yayılmamalı; hata mesajı döner. */
    private String reddet(String line) {
        StageException e = assertThrows(StageException.class, () -> feed(line));
        assertEquals(0, out.size());
        return e.getMessage();
    }

    @Test
    void gecerliSatirTumAlanlariAyristirir() throws StageException {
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
    }

    @Test
    void eksikAlanNedeniyleReddedilir() {
        String m = reddet("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET /products HTTP/1.1\" 200");
        assertTrue(m.contains("CLF biçimine uymuyor"), m);
    }

    @Test
    void kesikZamanDamgasiReddedilir() {
        assertTrue(reddet("192.0.2.44 - - [15/Oct/2026:10:18:").contains("CLF biçimine uymuyor"));
    }

    @Test
    void hataliZamanDamgasiReddedilir() {
        String m = reddet("192.0.2.36 - - [31/Foo/2026:99:00:08 +0000] \"GET / HTTP/1.1\" 200 10");
        assertTrue(m.contains("geçersiz zaman damgası '31/Foo/2026:99:00:08 +0000'"), m);
    }

    @Test
    void sayisalOlmayanDurumKoduReddedilir() {
        String m = reddet("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" OK 10");
        assertTrue(m.contains("durum kodu tamsayı değil: 'OK'"), m);
    }

    @Test
    void sayisalOlmayanBaytReddedilir() {
        String m = reddet("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 200 12kb");
        assertTrue(m.contains("bayt sayısı tamsayı değil: '12kb'"), m);
    }

    /** Aralık denetimleri ayrıştırıcının değil, ValidationStage'in işi (sözdizimi ≠ anlam). */
    @Test
    void aralikDisiAmaSozdizimiDogruDegerlerAyristirilir() throws StageException {
        feed("192.0.2.36 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 999 -45");
        LogRecord r = out.only();
        assertEquals(999, r.status());
        assertEquals(-45, r.bytes());
    }

    @Test
    void bosSatirReddedilir() {
        assertEquals("boş satır", reddet(""));
        assertEquals("boş satır", reddet("   "));
    }

    @Test
    void fazladanBosluklarTolereEdilir() throws StageException {
        feed("   192.0.2.36   -  -   [28/Sep/2026:07:00:08 +0000]   \"GET   /products   HTTP/1.1\"   200   512   ");
        LogRecord r = out.only();
        assertEquals("/products", r.path());
        assertEquals(512, r.bytes());
    }

    @Test
    void bosluklarIcerenTirnakliUserAgent() throws StageException {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 200 100 \"-\" "
                + "\"Mozilla/5.0 (Windows NT 10.0; Win64; x64)\"");
        assertEquals("Mozilla/5.0 (Windows NT 10.0; Win64; x64)", out.only().userAgent());
    }

    @Test
    void sorguDizesiYoldaKorunur() throws StageException {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET /search?q=java&page=2 HTTP/1.1\" 200 100");
        assertEquals("/search?q=java&page=2", out.only().path());
    }

    @Test
    void clfUserAgentsizVeTireBoyut() throws StageException {
        feed("192.0.2.1 - - [28/Sep/2026:07:00:08 +0000] \"GET / HTTP/1.1\" 304 -");
        LogRecord r = out.only();
        assertEquals(0, r.bytes());
        assertEquals("-", r.userAgent());
    }

    @Test
    void zamanDilimiUtcyeCevrilir() throws StageException {
        feed("192.0.2.1 - - [28/Sep/2026:10:00:00 +0300] \"GET / HTTP/1.1\" 200 1");
        assertEquals(Instant.parse("2026-09-28T07:00:00Z"), out.only().timestamp());
    }

    @Test
    void hataliSatirSonrakiGecerliSatiriEngellemez() throws StageException {
        assertThrows(StageException.class, () -> feed("bozuk satir"));
        feed(VALID);
        assertEquals(1, out.size());
    }
}
