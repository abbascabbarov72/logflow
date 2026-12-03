package logflow.core;

/** Pipeline çalışırken oluşan hatayı (çoğunlukla bir StageException'ı) sarar. */
public class PipelineException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public PipelineException(String message, Throwable cause) {
        super(message, cause);
    }
}
