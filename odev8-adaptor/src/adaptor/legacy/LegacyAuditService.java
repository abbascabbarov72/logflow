package adaptor.legacy;

import java.util.ArrayList;
import java.util.List;

/**
 * UYARLANAN (Adaptee): eski bir denetim (audit) servisinin istemcisi — "üçüncü taraf" koddur, DEĞİŞTİRİLMEZ.
 *
 * <p>Arayüzü {@code LogSource}'a uymaz:
 * <ul>
 *   <li>okumadan önce {@link #connect()}, sonra {@link #disconnect()} çağrılmalıdır;</li>
 *   <li>kayıtlar {@link #fetchSince(long)} ile bir başlangıç zamanından itibaren istenir;</li>
 *   <li>dönen tip {@link AuditRecord}'dur ({@code LogEntry} değil).</li>
 * </ul>
 * Gerçek bir servis bunları ağ üzerinden getirirdi; bu örnekte kayıtlar bellekte tutulur.
 */
public class LegacyAuditService {

    private final List<AuditRecord> records;
    private boolean connected;
    private int connectCount;

    public LegacyAuditService(List<AuditRecord> records) {
        this.records = List.copyOf(records);
    }

    public void connect() {
        connected = true;
        connectCount++;
    }

    public void disconnect() {
        connected = false;
    }

    public boolean isConnected() {
        return connected;
    }

    /** Kaç kez bağlanıldığı (testlerde bağlantı yönetimini doğrulamak için). */
    public int getConnectCount() {
        return connectCount;
    }

    /**
     * @param epochMillis bu andan (dahil) sonraki kayıtlar
     * @throws IllegalStateException bağlantı açılmadan çağrılırsa
     */
    public List<AuditRecord> fetchSince(long epochMillis) {
        if (!connected) {
            throw new IllegalStateException("servise bağlı değil: önce connect() çağrılmalı");
        }
        List<AuditRecord> out = new ArrayList<>();
        for (AuditRecord r : records) {
            if (r.getEpochMillis() >= epochMillis) {
                out.add(r);
            }
        }
        return out;
    }
}
