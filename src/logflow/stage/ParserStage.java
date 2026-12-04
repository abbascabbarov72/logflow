package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.core.StageException;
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
 * <p>Artım 5'ten itibaren ayrıştırıcı yalnızca SÖZDİZİMİNE bakar: satır biçime uymuyorsa
 * nedeni söyleyen bir {@link StageException} fırlatır; ne olacağına (atla / dead-letter / dur)
 * aşamanın hata politikası karar verir. Anlam denetimleri (durum kodu aralığı, negatif bayt,
 * makul zaman aralığı, IP biçimi) {@link ValidationStage}'in işidir.
 */
public final class ParserStage implements Stage<String, LogRecord> {

    private static final Pattern CLF = Pattern.compile(
            "^(\\S+)\\s+(\\S+)\\s+(\\S+)\\s+\\[([^\\]]+)]\\s+"
            + "\"(\\S+)\\s+(\\S+)(?:\\s+(\\S+))?\"\\s+"
            + "(\\S+)\\s+(\\S+)"
            + "(?:\\s+\"([^\"]*)\"\\s+\"([^\"]*)\")?$");

    private static final DateTimeFormatter TIME =
            DateTimeFormatter.ofPattern("dd/MMM/yyyy:HH:mm:ss Z", Locale.ENGLISH);

    @Override
    public void process(String line, Emitter<LogRecord> out) throws StageException {
        out.emit(parse(line));
    }

    /** @throws StageException satır CLF sözdizimine uymuyorsa (mesaj nedeni söyler) */
    static LogRecord parse(String line) throws StageException {
        if (line == null || line.isBlank()) {
            throw new StageException("boş satır");
        }
        Matcher m = CLF.matcher(line.strip());
        if (!m.matches()) {
            throw new StageException("CLF biçimine uymuyor (eksik alan ya da kesik satır)");
        }
        Instant timestamp;
        try {
            timestamp = OffsetDateTime.parse(m.group(4), TIME).toInstant();
        } catch (DateTimeParseException e) {
            throw new StageException("geçersiz zaman damgası '" + m.group(4) + "'");
        }
        int status;
        try {
            status = Integer.parseInt(m.group(8));
        } catch (NumberFormatException e) {
            throw new StageException("durum kodu tamsayı değil: '" + m.group(8) + "'");
        }
        long bytes;
        String size = m.group(9);
        if (size.equals("-")) {
            bytes = 0;
        } else {
            try {
                bytes = Long.parseLong(size);
            } catch (NumberFormatException e) {
                throw new StageException("bayt sayısı tamsayı değil: '" + size + "'");
            }
        }
        String userAgent = m.group(11) == null ? "-" : m.group(11);
        return new LogRecord(timestamp, m.group(1), m.group(5), m.group(6),
                status, bytes, userAgent, Map.of(), line);
    }
}
