package logflow.core;

/** Pipeline çalışırken oluşan hatayı (çoğunlukla bir StageException'ı) sarar. */
public class PipelineException extends RuntimeException {
    public PipelineException(String message, Throwable cause) {
        super(message, cause);
    }
}
