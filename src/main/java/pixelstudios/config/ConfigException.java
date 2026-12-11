package pixelstudios.config;

/** A config file that can't be used; the message names the file, and the field when it's about one. */
public final class ConfigException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    ConfigException(String message) { super(message); }
}
