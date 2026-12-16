package pixelstudios.search.api;

/**
 * Names of fields in requests and replies of the studio's one search across sources (2026-12-16): the fields only search
 * uses. Each is the exact text on the wire and in saved JSON, so changing a value changes the format.
 */
public final class SearchKeys {
    private SearchKeys() {}

    public static final String ABOUT = "about", CLOSE = "close", FIELDS = "fields", GET = "get", INDEXED = "indexed", INSTRUCTION = "instruction", LABEL = "label";
    public static final String LIMIT = "limit", MEANING = "meaning", REF = "ref", SOURCES = "sources", TOPIC = "topic", WORDS = "words";
}
