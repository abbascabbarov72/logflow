package logflow.cli;

import java.nio.file.Path;
import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Komut satırı seçenekleri. Yalnızca ayrıştırır ve doğrular; pipeline kurmaz.
 *
 * <pre>logflow &lt;girdi&gt; [--out dosya] [--min-status N] [--path-prefix P]
 *         [--since ISO-zaman] [--until ISO-zaman] [--fields a,b,c]</pre>
 */
public record CliOptions(
        Path input,
        Path output,
        Integer minStatus,
        String pathPrefix,
        Instant since,
        Instant until,
        List<String> fields) {

    public static final String USAGE = String.join(System.lineSeparator(),
            "Kullanım: logflow <log-dosyası> [seçenekler]",
            "  --out <dosya>          çıktıyı konsol yerine dosyaya yaz",
            "  --min-status <N>       yalnızca status >= N olan kayıtlar (ör. 400)",
            "  --path-prefix <önek>   yalnızca path bu önekle başlayanlar (ör. /api)",
            "  --since <ISO-zaman>    bu andan itibaren (dahil), ör. 2026-09-28T07:30:00Z",
            "  --until <ISO-zaman>    bu andan öncesi (hariç)",
            "  --fields <a,b,c>       yalnızca bu alanları yaz: timestamp, clientIp, method,",
            "                         path, status, bytes, userAgent");

    public CliOptions {
        fields = fields == null ? List.of() : List.copyOf(fields);
    }

    public static CliOptions parse(String... args) {
        Path input = null;
        Path output = null;
        Integer minStatus = null;
        String pathPrefix = null;
        Instant since = null;
        Instant until = null;
        List<String> fields = List.of();

        for (int i = 0; i < args.length; i++) {
            String a = args[i];
            if (!a.startsWith("--")) {
                if (input != null) {
                    throw new IllegalArgumentException("Birden fazla girdi dosyası verildi: " + a);
                }
                input = Path.of(a);
                continue;
            }
            if (i + 1 >= args.length) {
                throw new IllegalArgumentException(a + " için değer eksik");
            }
            String v = args[++i];
            switch (a) {
                case "--out" -> output = Path.of(v);
                case "--min-status" -> minStatus = parseStatus(v);
                case "--path-prefix" -> pathPrefix = v;
                case "--since" -> since = parseInstant(a, v);
                case "--until" -> until = parseInstant(a, v);
                case "--fields" -> fields = parseFields(v);
                default -> throw new IllegalArgumentException("Bilinmeyen seçenek: " + a);
            }
        }
        if (input == null) {
            throw new IllegalArgumentException("Girdi log dosyası belirtilmedi");
        }
        if (since != null && until != null && !since.isBefore(until)) {
            throw new IllegalArgumentException("--since, --until'den önce olmalı");
        }
        return new CliOptions(input, output, minStatus, pathPrefix, since, until, fields);
    }

    private static int parseStatus(String v) {
        try {
            int s = Integer.parseInt(v);
            if (s < 100 || s > 599) {
                throw new IllegalArgumentException("--min-status 100..599 arasında olmalı: " + v);
            }
            return s;
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException("--min-status sayı olmalı: " + v);
        }
    }

    private static Instant parseInstant(String option, String v) {
        try {
            return Instant.parse(v);
        } catch (DateTimeParseException e) {
            throw new IllegalArgumentException(option + " ISO-8601 biçiminde olmalı (ör. 2026-09-28T07:30:00Z): " + v);
        }
    }

    private static List<String> parseFields(String v) {
        List<String> out = new ArrayList<>();
        for (String f : v.split(",")) {
            if (!f.isBlank()) {
                out.add(f.strip());
            }
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException("--fields boş olamaz");
        }
        return out;
    }
}
