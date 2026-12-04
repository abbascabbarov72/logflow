package adaptor;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * Hedef arayüze ZATEN uyan bir kaynak (adaptöre gerek yok): uygulamanın kendi metin günlüğü.
 *
 * <p>Satır biçimi: {@code <ISO-8601 zaman> <SEVİYE> <mesaj>}, ör.
 * {@code 2026-12-04T09:00:00Z INFO Uygulama başlatıldı}. Boş satırlar ve {@code #} ile başlayan
 * satırlar atlanır.
 */
public final class TextFileLogSource implements LogSource {

    private final String name;
    private final Path file;

    public TextFileLogSource(String name, Path file) {
        this.name = Objects.requireNonNull(name, "name");
        this.file = Objects.requireNonNull(file, "file");
    }

    @Override
    public String name() {
        return name;
    }

    /**
     * @throws UncheckedIOException     dosya okunamazsa
     * @throws IllegalArgumentException bir satır biçime uymazsa (mesaj satır numarasını içerir)
     */
    @Override
    public List<LogEntry> read() {
        List<String> lines;
        try {
            lines = Files.readAllLines(file, StandardCharsets.UTF_8);
        } catch (NoSuchFileException e) {
            throw new UncheckedIOException(file + " okunamadı: dosya bulunamadı", e);
        } catch (IOException e) {
            throw new UncheckedIOException(file + " okunamadı: " + e.getMessage(), e);
        }
        List<LogEntry> entries = new ArrayList<>();
        for (int i = 0; i < lines.size(); i++) {
            String line = lines.get(i).strip();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            entries.add(parse(line, i + 1));
        }
        return entries;
    }

    private LogEntry parse(String line, int lineNo) {
        String[] parts = line.split(" ", 3);
        if (parts.length < 3 || parts[2].isBlank()) {
            throw new IllegalArgumentException(file.getFileName() + ":" + lineNo
                    + ": beklenen biçim '<zaman> <SEVİYE> <mesaj>', bulunan: " + line);
        }
        Instant time;
        try {
            time = Instant.parse(parts[0]);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(file.getFileName() + ":" + lineNo + ": geçersiz zaman '" + parts[0] + "'", e);
        }
        LogLevel level;
        try {
            level = LogLevel.valueOf(parts[1]);
        } catch (IllegalArgumentException e) {
            throw new IllegalArgumentException(file.getFileName() + ":" + lineNo + ": bilinmeyen seviye '" + parts[1]
                    + "' (geçerli: DEBUG, INFO, WARN, ERROR)", e);
        }
        return new LogEntry(time, level, name, parts[2].strip());
    }
}
