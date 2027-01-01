package pixelstudios.util;

/**
 * (2027-01-02, the storage layer) A store that can't be read or written. Its message is plain words, answered to the page as
 * they are (a 500, or a 409 for {@link Changed}).
 */
public class StorageException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public StorageException(String message) { super(message); }

    public StorageException(String message, Throwable cause) { super(message, cause); }

    /** What was to be saved changed meanwhile: it was saved from an older version. Nothing was saved. */
    public static final class Changed extends StorageException {
        private static final long serialVersionUID = 1L;

        public Changed(String message) { super(message); }
    }
}
