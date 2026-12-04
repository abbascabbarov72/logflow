package logflow.stage;

import logflow.core.Emitter;
import logflow.core.Stage;
import logflow.core.StageException;
import logflow.core.Summarizable;
import logflow.model.LogFields;
import logflow.model.LogRecord;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Bildirimsel kurallarla anlam doğrulaması (Artım 5). Ayrıştırıcı "satır biçime uyuyor mu?"
 * sorusunu yanıtlar; bu aşama "değerler makul mü?" sorusunu.
 *
 * <p>Bir kayıt bir ya da daha fazla kuralı ihlal ederse TÜM ihlalleri listeleyen tek bir
 * {@link StageException} fırlatılır; kaydın akıbetine aşamanın hata politikası karar verir.
 * Geçerli kayıtlar değişmeden iletilir.
 */
public final class ValidationStage implements Stage<LogRecord, LogRecord>, Summarizable {

    /** Tek bir doğrulama kuralı. */
    public interface Rule {
        /** Kısa ad (özet satırında ve hata mesajında). */
        String name();

        /** @return ihlal açıklaması; kayıt kurala uyuyorsa null */
        String check(LogRecord r);
    }

    private final List<Rule> rules;
    private final Map<String, Long> violations = new LinkedHashMap<>();
    private long checked;
    private long rejected;

    public ValidationStage(List<Rule> rules) {
        if (rules == null || rules.isEmpty()) {
            throw new IllegalArgumentException("en az bir doğrulama kuralı gerekli");
        }
        this.rules = List.copyOf(rules);
        for (Rule r : this.rules) {
            violations.put(r.name(), 0L);
        }
    }

    /** CLF için makul varsayılanlar: durum kodu 100..599, bayt ≥ 0, istemci adresi IP biçiminde. */
    public static ValidationStage defaults() {
        return new ValidationStage(List.of(
                range("status", 100, 599),
                range("bytes", 0, Long.MAX_VALUE),
                ipFormat()));
    }

    @Override
    public void process(LogRecord record, Emitter<LogRecord> out) throws StageException {
        checked++;
        List<String> problems = new ArrayList<>();
        for (Rule rule : rules) {
            String p = rule.check(record);
            if (p != null) {
                problems.add(p);
                violations.merge(rule.name(), 1L, Long::sum);
            }
        }
        if (!problems.isEmpty()) {
            rejected++;
            throw new StageException("doğrulama: " + String.join("; ", problems));
        }
        out.emit(record);
    }

    public List<Rule> rules() {
        return rules;
    }

    public long checkedCount() {
        return checked;
    }

    public long rejectedCount() {
        return rejected;
    }

    /** Kural adı → ihlal sayısı (bir kayıt birden fazla kuralı ihlal edebilir). */
    public Map<String, Long> violationCounts() {
        return Map.copyOf(violations);
    }

    @Override
    public String summary() {
        StringBuilder b = new StringBuilder("doğrulama: ").append(checked).append(" kayıt denetlendi, ")
                .append(rejected).append(" reddedildi");
        List<String> parts = new ArrayList<>();
        violations.forEach((k, v) -> {
            if (v > 0) {
                parts.add(k + ": " + v);
            }
        });
        if (!parts.isEmpty()) {
            b.append(" (").append(String.join(", ", parts)).append(")");
        }
        return b.toString();
    }

    // ---- Kurallar -------------------------------------------------------------------------

    /** Metin alanı boş ya da "-" olmamalı. */
    public static Rule required(String field) {
        if (!LogFields.TEXT.contains(field)) {
            throw new IllegalArgumentException("'required' yalnızca metin alanları için: " + field
                    + " (metin alanları: " + String.join(", ", LogFields.TEXT.stream().sorted().toList()) + ")");
        }
        var get = LogFields.accessor(field);
        return rule("required " + field, r -> {
            String v = (String) get.apply(r);
            return v.isBlank() || v.equals("-") ? field + " zorunlu ama boş" : null;
        });
    }

    /** Sayısal alan [min, max] aralığında olmalı (uçlar dahil). */
    public static Rule range(String field, long min, long max) {
        if (!LogFields.NUMERIC.contains(field)) {
            throw new IllegalArgumentException("'range' yalnızca sayısal alanlar için: " + field
                    + " (sayısal alanlar: " + String.join(", ", LogFields.NUMERIC.stream().sorted().toList()) + ")");
        }
        if (min > max) {
            throw new IllegalArgumentException(field + " aralığı geçersiz: en az " + min + " > en çok " + max);
        }
        var get = LogFields.accessor(field);
        return rule("range " + field, r -> {
            long v = ((Number) get.apply(r)).longValue();
            if (v >= min && v <= max) {
                return null;
            }
            return field + "=" + v + " izin verilen aralığın dışında ("
                    + (max == Long.MAX_VALUE ? "en az " + min : min + ".." + max) + ")";
        });
    }

    /** Zaman damgası [notBefore, notAfter] aralığında olmalı; null uç sınırsız demektir. */
    public static Rule timestampBetween(Instant notBefore, Instant notAfter) {
        if (notBefore == null && notAfter == null) {
            throw new IllegalArgumentException("timestamp kuralı için notBefore ya da notAfter gerekli");
        }
        if (notBefore != null && notAfter != null && notBefore.isAfter(notAfter)) {
            throw new IllegalArgumentException("timestamp aralığı geçersiz: notBefore " + notBefore + " > notAfter " + notAfter);
        }
        return rule("timestamp", r -> {
            Instant t = r.timestamp();
            if (notBefore != null && t.isBefore(notBefore)) {
                return "timestamp=" + t + " çok eski (en erken " + notBefore + ")";
            }
            if (notAfter != null && t.isAfter(notAfter)) {
                return "timestamp=" + t + " çok ileri (en geç " + notAfter + ")";
            }
            return null;
        });
    }

    /** clientIp geçerli bir IPv4 ya da IPv6 adresi olmalı (DNS sorgusu YAPILMAZ). */
    public static Rule ipFormat() {
        return rule("ip clientIp", r -> IpAddresses.isValid(r.clientIp()) ? null
                : "clientIp='" + r.clientIp() + "' geçerli bir IPv4/IPv6 adresi değil");
    }

    private static Rule rule(String name, java.util.function.Function<LogRecord, String> check) {
        Objects.requireNonNull(name);
        return new Rule() {
            @Override
            public String name() {
                return name;
            }

            @Override
            public String check(LogRecord r) {
                return check.apply(r);
            }

            @Override
            public String toString() {
                return name;
            }
        };
    }
}
