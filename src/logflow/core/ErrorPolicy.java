package logflow.core;

import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Bir bileşen TEK BİR KAYDI işleyemediğinde ({@link StageException}) ne yapılacağı.
 * Yapılandırmada bileşen başına {@code onError:} ile seçilir.
 *
 * <ul>
 *   <li>{@code fail_fast} — pipeline'ı durdur (PipelineException). Varsayılan: sessiz veri kaybı yok.</li>
 *   <li>{@code skip} — kaydı at ve say.</li>
 *   <li>{@code dead_letter} — kaydı tanılama bilgisiyle ikincil hedefe (dead-letter) gönder.</li>
 *   <li>{@code retry(n)} / {@code retry(n, sonra)} — aynı kaydı n kez daha dene; yine olmazsa
 *       {@code sonra} politikasını uygula (varsayılan fail_fast). Geçici hatalar (ağ, disk) içindir;
 *       ayrıştırma gibi deterministik hatalarda tekrar denemek işe yaramaz.</li>
 * </ul>
 */
public final class ErrorPolicy {

    public enum Kind { FAIL_FAST, SKIP, DEAD_LETTER, RETRY }

    /** Tekrar deneme sayısının üst sınırı (yanlışlıkla sonsuza yakın döngüleri engeller). */
    public static final int MAX_RETRIES = 10;

    private static final ErrorPolicy FAIL_FAST = new ErrorPolicy(Kind.FAIL_FAST, 0, null);
    private static final ErrorPolicy SKIP = new ErrorPolicy(Kind.SKIP, 0, null);
    private static final ErrorPolicy DEAD_LETTER = new ErrorPolicy(Kind.DEAD_LETTER, 0, null);

    private static final Pattern RETRY = Pattern.compile("retry\\(\\s*(\\d+)\\s*(?:,\\s*([a-z_]+)\\s*)?\\)");

    private final Kind kind;
    private final int retries;
    private final ErrorPolicy exhausted;

    private ErrorPolicy(Kind kind, int retries, ErrorPolicy exhausted) {
        this.kind = kind;
        this.retries = retries;
        this.exhausted = exhausted;
    }

    public static ErrorPolicy failFast() {
        return FAIL_FAST;
    }

    public static ErrorPolicy skip() {
        return SKIP;
    }

    public static ErrorPolicy deadLetter() {
        return DEAD_LETTER;
    }

    public static ErrorPolicy retry(int retries) {
        return retry(retries, FAIL_FAST);
    }

    /** @param then deneme hakları bitince uygulanacak politika (retry olamaz) */
    public static ErrorPolicy retry(int retries, ErrorPolicy then) {
        if (retries < 1 || retries > MAX_RETRIES) {
            throw new IllegalArgumentException("retry sayısı 1.." + MAX_RETRIES + " aralığında olmalı, " + retries + " verildi");
        }
        Objects.requireNonNull(then, "then");
        if (then.kind == Kind.RETRY) {
            throw new IllegalArgumentException("retry'dan sonra yine retry olamaz");
        }
        return new ErrorPolicy(Kind.RETRY, retries, then);
    }

    /**
     * Yapılandırma metnini çözer: fail_fast | skip | dead_letter | retry(n) | retry(n, skip|dead_letter|fail_fast).
     *
     * @throws IllegalArgumentException geçersiz metinde (mesaj geçerli seçenekleri listeler)
     */
    public static ErrorPolicy parse(String text) {
        String t = text == null ? "" : text.strip();
        switch (t) {
            case "fail_fast":
                return FAIL_FAST;
            case "skip":
                return SKIP;
            case "dead_letter":
                return DEAD_LETTER;
            default:
                break;
        }
        Matcher m = RETRY.matcher(t);
        if (m.matches()) {
            int n;
            try {
                n = Integer.parseInt(m.group(1));
            } catch (NumberFormatException e) {
                n = Integer.MAX_VALUE;
            }
            ErrorPolicy then = m.group(2) == null ? FAIL_FAST : parse(m.group(2));
            return retry(n, then);
        }
        throw new IllegalArgumentException("geçersiz hata politikası '" + t
                + "' (geçerli: fail_fast, skip, dead_letter, retry(n), retry(n, skip|dead_letter|fail_fast))");
    }

    public Kind kind() {
        return kind;
    }

    /** RETRY için ek deneme sayısı; diğerlerinde 0. */
    public int retries() {
        return retries;
    }

    /** Deneme hakları bittiğinde uygulanacak politika (RETRY dışındakiler için kendisi). */
    public ErrorPolicy whenExhausted() {
        return kind == Kind.RETRY ? exhausted : this;
    }

    /** Bu politika (veya tükenme sonrası politikası) bir dead-letter hedefi gerektiriyor mu? */
    public boolean needsDeadLetter() {
        return whenExhausted().kind == Kind.DEAD_LETTER;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ErrorPolicy p && p.kind == kind && p.retries == retries
                && Objects.equals(p.exhausted, exhausted);
    }

    @Override
    public int hashCode() {
        return Objects.hash(kind, retries, exhausted);
    }

    @Override
    public String toString() {
        return switch (kind) {
            case FAIL_FAST -> "fail_fast";
            case SKIP -> "skip";
            case DEAD_LETTER -> "dead_letter";
            case RETRY -> exhausted == FAIL_FAST ? "retry(" + retries + ")" : "retry(" + retries + ", " + exhausted + ")";
        };
    }
}
