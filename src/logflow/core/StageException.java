package logflow.core;

/** Bir Stage işlem sırasında başarısız olduğunda fırlatılır. */
public class StageException extends Exception {
    public StageException(String message) {
        super(message);
    }

    public StageException(String message, Throwable cause) {
        super(message, cause);
    }
}
