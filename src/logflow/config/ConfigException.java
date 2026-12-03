package logflow.config;

/**
 * YAPILANDIRMA ZAMANI hatası: bilinmeyen aşama, eksik/yanlış tipte parametre, sözdizimi hatası...
 * Hiçbir veri işlenmeden, yükleme sırasında fırlatılır (fail fast, fail loudly).
 * Çalışma zamanı VERİ hatalarından (bozuk log satırı) ayrıdır — onlar 5. haftanın konusu.
 */
public class ConfigException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public ConfigException(String message) {
        super(message);
    }
}
