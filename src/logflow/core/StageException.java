package logflow.core;

/** Bir Stage işlem sırasında başarısız olduğunda fırlatılır. */
public class StageException extends Exception {
    private static final long serialVersionUID = 1L;

    public StageException(String message) {
        super(message);
    }

    public StageException(String message, Throwable cause) {
        super(message, cause);
    }
}
