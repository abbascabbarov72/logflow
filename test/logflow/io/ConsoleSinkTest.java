package logflow.io;

import logflow.model.LogRecord;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class ConsoleSinkTest {

    private static LogRecord ornek() {
        return new LogRecord(Instant.parse("2026-09-28T07:00:08Z"), "192.0.2.36", "GET",
                "/products", 200, 24499, "curl/8.4.0", Map.of(), "raw");
    }

    @Test
    void kaydiTekSatirOlarakYazar() {
        ByteArrayOutputStream buf = new ByteArrayOutputStream();
        ConsoleSink sink = new ConsoleSink(new PrintStream(buf, true, StandardCharsets.UTF_8));
        sink.consume(ornek());
        assertEquals("2026-09-28T07:00:08Z 192.0.2.36 GET /products 200 24499B \"curl/8.4.0\"",
                buf.toString(StandardCharsets.UTF_8).strip());
    }

    @Test
    void yazilanKayitlariSayar() {
        ConsoleSink sink = new ConsoleSink(new PrintStream(new ByteArrayOutputStream()));
        sink.consume(ornek());
        sink.consume(ornek());
        assertEquals(2, sink.count());
    }
}
