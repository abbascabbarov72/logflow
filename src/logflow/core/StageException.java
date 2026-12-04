package logflow.core;

/**
 * TEK BİR KAYIT işlenemedi (kurtarılabilir): bozuk satır, geçersiz alan, geçici G/Ç hatası.
 * Pipeline bu durumda bileşenin {@link ErrorPolicy}'sini uygular (atla, dead-letter, tekrar dene, dur).
 * Pipeline'ın tamamının devam edemediği durumlar için {@link PipelineException} kullanılır.
 */
public class StageException extends Exception {
    private static final long serialVersionUID = 1L;

    public StageException(String message) {
        super(message);
    }

    public StageException(String message, Throwable cause) {
        super(message, cause);
    }
}
