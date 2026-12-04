package logflow.core;

/**
 * Pipeline'ın DEVAM EDEMEDİĞİ durum: yapılandırılmış fail_fast politikası, okunamayan kaynak,
 * yazılamayan hedef (disk dolu), aşamadaki program hatası. Tek bir kaydın başarısızlığı
 * ({@link StageException}) ancak politika "dur" derse buna dönüşür.
 */
public class PipelineException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public PipelineException(String message) {
        super(message);
    }

    public PipelineException(String message, Throwable cause) {
        super(message, cause);
    }
}
