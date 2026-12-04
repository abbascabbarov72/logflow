package adaptor;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class TextFileLogSourceTest {

    @TempDir
    Path dir;

    private Path write(String content) throws IOException {
        Path f = dir.resolve("app.log");
        Files.writeString(f, content, StandardCharsets.UTF_8);
        return f;
    }

    @Test
    void readsEntriesAndSkipsBlankAndCommentLines() throws IOException {
        Path f = write("# açıklama\n\n2026-12-04T09:00:00Z INFO Uygulama başlatıldı\r\n"
                + "2026-12-04T09:10:00Z WARN Disk doluluk oranı %85\n");

        List<LogEntry> entries = new TextFileLogSource("uygulama", f).read();

        assertEquals(List.of(
                new LogEntry(Instant.parse("2026-12-04T09:00:00Z"), LogLevel.INFO, "uygulama", "Uygulama başlatıldı"),
                new LogEntry(Instant.parse("2026-12-04T09:10:00Z"), LogLevel.WARN, "uygulama", "Disk doluluk oranı %85")),
                entries);
    }

    @Test
    void malformedLineIsReportedWithLineNumber() throws IOException {
        Path f = write("2026-12-04T09:00:00Z INFO tamam\nbozuk satır\n");
        IllegalArgumentException e = assertThrows(IllegalArgumentException.class,
                () -> new TextFileLogSource("uygulama", f).read());
        assertTrue(e.getMessage().startsWith("app.log:2:"), e.getMessage());
    }

    @Test
    void badTimeAndUnknownLevelAreReported() throws IOException {
        Path f1 = write("dün INFO x\n");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> new TextFileLogSource("u", f1).read())
                .getMessage().contains("geçersiz zaman 'dün'"));

        Path f2 = write("2026-12-04T09:00:00Z FATAL x\n");
        assertTrue(assertThrows(IllegalArgumentException.class, () -> new TextFileLogSource("u", f2).read())
                .getMessage().contains("bilinmeyen seviye 'FATAL'"));
    }

    @Test
    void missingFileIsReported() {
        Path missing = dir.resolve("yok.log");
        UncheckedIOException e = assertThrows(UncheckedIOException.class,
                () -> new TextFileLogSource("u", missing).read());
        assertTrue(e.getMessage().endsWith("okunamadı: dosya bulunamadı"), e.getMessage());
    }
}
