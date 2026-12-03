package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.core.Summarizable;
import logflow.model.LogRecord;

import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Common Log Format (ve Combined uzantısı) satırını LogRecord'a ayrıştırır.
 *
 * <pre>host ident user [dd/MMM/yyyy:HH:mm:ss Z] "METHOD path PROTOCOL" status bytes ["referer" "user-agent"]</pre>
 *
 * Hatalı satırlar bu hafta yalnızca ATLANIR ve SAYILIR. Doğru ele alınmaları
 * (hata kuyruğu, raporlama) 5. haftada eklenecek — mimari katman katman büyür.
 */
public final class ParserStage implements Stage<String, LogRecord>, Summarizable {

    private static final Pattern CLF = Pattern.compile(
            "^(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+\\[([^\\]]+)]\\s+"
            + "\"(\\S+)\\s+(\\S+)(?:\\s+(\\S+))?\"\\s+"
            + "(\\S+)\\s+(\\S+)"
            + "(?:\\s+\"([^\"]*)\"\\s+\"([^\"]*)\")?$");

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);

    private long skipped;

    @Override
    public void process(String line, Emitter<LogRecord> out) {
        LogRecord record = parse(line);
        if (record == null) {
            skipped++;
        } else {
            out.emit(record);
        }
    }

    @Override
    public String summary() {
        return "ayrıştırıcı: " + skipped + " hatalı satır atlandı";
    }

    /** Ayrıştırılamayan (atlanan) satır sayısı. */
    public long skippedCount() {
        return skipped;
    }

    private static LogRecord parse(String line) {
        if (line == null || line.isBlank()) {
            return null;
        }
        Matcher m = CLF.matcher(line.strip());
        if (!m.matches()) {
            return null;
        }
        Instant timestamp;
        try {
            timestamp = OffsetDateTime.parse(m.group(4), TIME).toInstant();
        } catch (DateTimeParseException e) {
            return null;
        }
        int status;
        try {
            status = Integer.parseInt(m.group(8));
        } catch (NumberFormatException e) {
            return null;
        }
        if (status < 100 || status > 599) {
            return null;
        }
        long bytes;
        String size = m.group(9);
        if (size.equals("-")) {
            bytes = 0;
        } else {
            try {
                bytes = Long.parseLong(size);
            } catch (NumberFormatException e) {
                return null;
            }
            if (bytes < 0) {
                return null;
            }
        }
        String userAgent = m.group(11) == null ? "-" : m.group(11);
        return new LogRecord(timestamp, m.group(1), m.group(5), m.group(6),
                status, bytes, userAgent, Map.of(), line);
    }
}
