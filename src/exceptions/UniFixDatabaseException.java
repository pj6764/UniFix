package exceptions;

/**
 * Checked exception thrown when a database connectivity, SQL execution,
 * or transaction error occurs within UniFix.
 */
public class UniFixDatabaseException extends Exception {

    private static final long serialVersionUID = 1L;

    /**
     * Constructs a new exception with the specified detail message.
     *
     * @param message Human-readable error description
     */
    public UniFixDatabaseException(String message) {
        super(message);
    }

    /**
     * Constructs a new exception with the specified detail message and underlying cause.
     *
     * @param message Human-readable error description
     * @param cause   Root throwable cause (e.g., SQLException)
     */
    public UniFixDatabaseException(String message, Throwable cause) {
        super(message, cause);
    }
}
