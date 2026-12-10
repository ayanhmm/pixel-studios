package pixelstudios.connections.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only connections uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class ConnectionKeys {
    private ConnectionKeys() {}

    public static final String ICON_OWN = "icon_own", LIMIT = "limit", LIMIT_DEFAULT = "limit_default", LIMIT_OWN = "limit_own", OWN = "own";
    public static final String PER = "per";
}
