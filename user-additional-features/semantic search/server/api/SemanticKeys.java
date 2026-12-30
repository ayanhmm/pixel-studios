package pixelstudios.addons.semantic.api;

/**
 * Names of fields in the semantic search add-on's saved JSON, requests and replies. Each is the exact text on disk and on
 * the wire, so changing a value changes the saved format.
 */
public final class SemanticKeys {
    private SemanticKeys() {}

    /** The add-on's id (addon.json). */
    public static final String ADDON = "semantic-search";
    public static final String ABOUT = "about", ALL_FIELDS = "all_fields", FIELDS = "fields", LABEL = "label", ON = "on", SOURCES = "sources";
    public static final String ADDED = "added", BY_KIND = "by_kind", CHANGED = "changed", CLOSE_SCORE = "close_score", DIMS = "dims";
    public static final String EMBEDDERS = "embedders", ENTRIES = "entries", FP = "fp", INDEXED = "indexed", LAST_SYNC = "last_sync";
    public static final String MIN_SCORE = "min_score", PROBLEM = "problem", PROVIDER = "provider", LIST_READ_BY = "list_read_by", PROVIDER_NAME = "provider_name";
    /** (2026-12-29) The split files and the to-do list. */
    public static final String AUTO_CHECK = "auto_check", CHECK_NEEDED = "check_needed", CHECKING = "checking", FILES = "files", MAX_FILES = "max_files";
    public static final String SHIPPED = "shipped", TODO_MAX = "todo_max", WAITING = "waiting";
    public static final String READS = "reads", READY = "ready", REMOVED = "removed", SYNCING = "syncing", TOTAL = "total", VEC = "vec";
}
