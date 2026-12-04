package logflow.core;

import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Bir çalışmanın hesap dökümü: ne okundu, ne yazıldı, her aşamada ne kadar elendi / atlandı /
 * dead-letter'a gitti ve ne kadar sürdü. Her çalışmadan sonra yazdırılır.
 *
 * <p>Muhasebe denklemi (tüm sayaçlar birbirinden BAĞIMSIZ yerlerde tutulur — kaynakta, her aşamada,
 * hedefte — bu yüzden denklem bir kaydın sessizce kaybolmadığının kanıtıdır):
 * <pre>okunan + üretilen = yazılan + elenen + atlanan + dead-letter</pre>
 *
 * <p>{@link #metrics()} aynı verileri düz anahtar/değer olarak verir; 8–9. haftadaki metrik
 * dışa aktarımının (ör. Prometheus sayaçları) temeli budur.
 *
 * @param components        kaynak (ilk öğe) ve aşamalar, pipeline sırasıyla
 * @param written           ana hedefe yazılan kayıt sayısı
 * @param deadLetterWritten dead-letter hedefine yazılan kayıt sayısı
 * @param wallClock         duvar saati süresi
 * @param completed         çalışma sonuna kadar tamamlandı mı
 * @param failure           tamamlanmadıysa nedeni; aksi hâlde null
 */
public record RunSummary(List<ComponentStats> components, long written, long deadLetterWritten,
                         Duration wallClock, boolean completed, String failure) {

    public RunSummary {
        components = List.copyOf(components);
    }

    public ComponentStats source() {
        return components.get(0);
    }

    public List<ComponentStats> stages() {
        return components.subList(1, components.size());
    }

    /** Adı verilen bileşenin sayaçları. */
    public ComponentStats component(String name) {
        for (ComponentStats c : components) {
            if (c.name().equals(name)) {
                return c;
            }
        }
        throw new IllegalArgumentException("bileşen yok: " + name);
    }

    /** Kaynaktan okunan veri kaydı sayısı (reddedilenler dahil). */
    public long recordsRead() {
        return source().in();
    }

    public long dropped() {
        return sum(ComponentStats::dropped);
    }

    public long skipped() {
        return sum(ComponentStats::skipped);
    }

    public long deadLettered() {
        return sum(ComponentStats::deadLettered);
    }

    public long failed() {
        return sum(ComponentStats::failed);
    }

    public long generated() {
        return sum(ComponentStats::generated);
    }

    /**
     * Denklem tutuyor mu? Her bileşen kendi içinde dengeli olmalı, ardışık bileşenlerde
     * birinin çıktısı sonrakinin girdisine eşit olmalı, dead-letter sayısı dead-letter hedefine
     * yazılanla ve son aşamanın çıktısı ana hedefe yazılanla eşleşmeli.
     */
    public boolean reconciles() {
        for (int i = 0; i < components.size(); i++) {
            ComponentStats c = components.get(i);
            if (!c.balanced()) {
                return false;
            }
            if (i > 0 && components.get(i - 1).out() != c.in()) {
                return false;
            }
        }
        return components.get(components.size() - 1).out() == written
                && deadLettered() == deadLetterWritten
                && recordsRead() + generated() == written + dropped() + skipped() + deadLettered() + failed();
    }

    /** İnsan için özet satırları. */
    public List<String> lines() {
        List<String> out = new ArrayList<>();
        out.add("çalışma özeti (" + (completed ? "tamamlandı" : "YARIDA KESİLDİ: " + failure) + ", "
                + String.format(Locale.ROOT, "%.3f", wallClock.toNanos() / 1e9) + " sn)");
        for (ComponentStats c : components) {
            StringBuilder b = new StringBuilder("  ").append(c.name()).append(" [").append(c.policy()).append("]: ")
                    .append(c == source() ? "okunan " : "giriş ").append(c.in())
                    .append(", çıkış ").append(c.out());
            if (c != source()) {
                b.append(", elenen ").append(c.dropped());
            }
            b.append(", atlanan ").append(c.skipped()).append(", dead-letter ").append(c.deadLettered());
            if (c.failed() > 0) {
                b.append(", durduran ").append(c.failed());
            }
            if (c.retries() > 0) {
                b.append(", tekrar deneme ").append(c.retries());
            }
            if (c.generated() > 0) {
                b.append(", üretilen ").append(c.generated());
            }
            out.add(b.toString());
        }
        out.add("  hedefe yazılan " + written + ", dead-letter'a yazılan " + deadLetterWritten);
        String left = "okunan " + recordsRead() + (generated() > 0 ? " + üretilen " + generated() : "");
        String right = "yazılan " + written + " + elenen " + dropped() + " + atlanan " + skipped()
                + " + dead-letter " + deadLettered() + (failed() > 0 ? " + durduran " + failed() : "");
        long l = recordsRead() + generated();
        long r = written + dropped() + skipped() + deadLettered() + failed();
        if (completed) {
            out.add("  denklem: " + left + " = " + right + (reconciles() ? "  [tutarlı]" : "  [TUTARSIZ: " + l + " != " + r + "]"));
        } else {
            out.add("  denklem: çalışma yarıda kesildi; " + left + ", " + right);
        }
        return out;
    }

    /** Metrik dışa aktarımı için düz sayaçlar (anahtar sırası sabittir). */
    public Map<String, Long> metrics() {
        Map<String, Long> m = new LinkedHashMap<>();
        m.put("records_read", recordsRead());
        m.put("records_written", written);
        m.put("records_dropped", dropped());
        m.put("records_skipped", skipped());
        m.put("records_dead_lettered", deadLettered());
        m.put("records_failed", failed());
        m.put("records_generated", generated());
        m.put("dead_letter_written", deadLetterWritten);
        m.put("wall_clock_ms", wallClock.toMillis());
        m.put("completed", completed ? 1L : 0L);
        for (ComponentStats c : components) {
            String p = "component." + c.name() + ".";
            m.put(p + "in", c.in());
            m.put(p + "out", c.out());
            m.put(p + "dropped", c.dropped());
            m.put(p + "skipped", c.skipped());
            m.put(p + "dead_lettered", c.deadLettered());
            m.put(p + "failed", c.failed());
            m.put(p + "retries", c.retries());
            m.put(p + "generated", c.generated());
        }
        return m;
    }

    private long sum(java.util.function.ToLongFunction<ComponentStats> f) {
        return components.stream().mapToLong(f).sum();
    }
}
