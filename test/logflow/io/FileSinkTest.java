package logflow.io;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static logflow.testing.Records.kayit;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class FileSinkTest {

    @TempDir
    Path dir;

    @Test
    void openConsumeCloseDosyayaSatirlariYazar() throws IOException {
        Path f = dir.resolve("cikti.txt");
        FileSink sink = new FileSink(f);
        sink.open();
        sink.consume("birinci");
        sink.consume(kayit(404, "/api/x"));
        sink.close();

        assertEquals(List.of("birinci",
                        "2026-09-28T07:00:00Z 192.0.2.1 GET /api/x 404 100B \"Mozilla/5.0 (X11; Linux x86_64)\""),
                Files.readAllLines(f));
        assertEquals(2, sink.count());
    }

    /** Dersin asıl noktası: close() çağrılmazsa arabellekteki çıktı dosyaya ulaşmaz. */
    @Test
    void closeCagrilmadanArabellektekiVeriDosyadaYoktur() throws IOException {
        Path f = dir.resolve("kapanmamis.txt");
        FileSink sink = new FileSink(f);
        sink.open();
        sink.consume("arabellekte bekliyor");

        assertEquals(0, Files.size(f), "close() öncesi veri hâlâ arabellekte olmalı");

        sink.close();
        assertEquals(List.of("arabellekte bekliyor"), Files.readAllLines(f));
    }

    @Test
    void openCagrilmadanYazmakHatadir() {
        FileSink sink = new FileSink(dir.resolve("x.txt"));
        assertThrows(IllegalStateException.class, () -> sink.consume("x"));
    }

    @Test
    void closeBirdenFazlaCagrilabilir() {
        FileSink sink = new FileSink(dir.resolve("y.txt"));
        sink.close();
        sink.open();
        sink.close();
        sink.close();
    }

    @Test
    void ustKlasorYoksaOlusturur() throws IOException {
        Path f = dir.resolve("yeni-klasor").resolve("alt").resolve("z.txt");
        FileSink sink = new FileSink(f);
        sink.open();
        sink.consume("x");
        sink.close();
        assertEquals(List.of("x"), Files.readAllLines(f));
    }

    @Test
    void acilamayanDosyaAnlasilirHataVerir() throws IOException {
        Path dosya = Files.writeString(dir.resolve("bir-dosya"), "klasör değil");
        FileSink sink = new FileSink(dosya.resolve("z.txt"));
        assertThrows(UncheckedIOException.class, sink::open);
    }
}
