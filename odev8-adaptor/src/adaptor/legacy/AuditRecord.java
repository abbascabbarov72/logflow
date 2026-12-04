package adaptor.legacy;

/**
 * UYARLANAN (Adaptee) tarafın veri tipi — "üçüncü taraf" kütüphaneden geldiği varsayılır, DEĞİŞTİRİLMEZ.
 * Rapor kodunun beklediği {@code LogEntry}'den farklıdır: zaman epoch milisaniye, önem bir sayı,
 * işlemi yapan kişi ayrı bir alandır.
 */
public final class AuditRecord {

    private final long epochMillis;
    private final int severityCode;
    private final String actor;
    private final String text;

    /**
     * @param epochMillis  1970-01-01T00:00Z'den beri geçen milisaniye
     * @param severityCode 1 = hata ayıklama, 2 = bilgi, 3 = uyarı, 4 = hata
     * @param actor        işlemi yapan kullanıcı
     * @param text         olayın açıklaması
     */
    public AuditRecord(long epochMillis, int severityCode, String actor, String text) {
        this.epochMillis = epochMillis;
        this.severityCode = severityCode;
        this.actor = actor;
        this.text = text;
    }

    public long getEpochMillis() {
        return epochMillis;
    }

    public int getSeverityCode() {
        return severityCode;
    }

    public String getActor() {
        return actor;
    }

    public String getText() {
        return text;
    }
}
