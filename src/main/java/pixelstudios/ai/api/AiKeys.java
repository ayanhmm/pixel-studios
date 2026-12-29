package pixelstudios.ai.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only ai uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class AiKeys {
    private AiKeys() {}

    public static final String ATTEMPTS = "attempts", CANCELLED = "cancelled", CUTOUT = "cutout", EXPECT_PICTURES = "expect_pictures";
    public static final String FOLDER_MISSING = "folder_missing", FOLDER_PATH = "folder_path", HAS_MANIFEST = "has_manifest", HEALTH = "health";
    public static final String IDLE_MINUTES = "idle_minutes", LANGUAGES = "languages", LIST = "list", ON_FAIL = "on_fail";
    public static final String PAGE_PATH = "page_path", PASSED = "passed", PICKED_AT = "picked_at", PIXEL_STUDIOS_MODEL = "PIXEL_STUDIOS_MODEL";
    public static final String PIXEL_STUDIOS_RATE_WAIT = "PIXEL_STUDIOS_RATE_WAIT", PORT = "PORT", RESOLVED = "resolved";
    public static final String RESOLVED_AT = "resolved_at", REVIEW = "review", REVIEWS = "reviews", SHOW_IN = "show_in";
    public static final String STARTED_HERE = "started_here", START_TIMEOUT = "start_timeout", THRESHOLD = "threshold", TRIES = "tries";
    public static final String _ALLOW_EMPTY = "_allow_empty";
    /** (2026-12-29) A card picture a queue made, waiting for an OK (gen.pending); a queue job's video or project id. */
    public static final String PENDING = "pending", OF = "of";
    /** A cut-out's clean-up (2026-12-29): how strong, how many gaps opened and specks removed. */
    public static final String STRENGTH = "strength", OPENED = "opened", SPECKS = "specks", EDGES = "edges", UNDO = "undo";
    // (2026-12-13) the embedder role: POST /embed {texts} answers {vectors}
    public static final String TEXTS = "texts", VECTORS = "vectors";
}
