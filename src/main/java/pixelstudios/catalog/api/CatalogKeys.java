package pixelstudios.catalog.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only catalog uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class CatalogKeys {
    private CatalogKeys() {}

    public static final String FROM_VIDEO = "from_video", ANY = "any", ASPECT = "aspect", AXIS = "axis", BIN = "bin", HAVE = "have", ITEM = "item", JOINTS = "joints";
    public static final String LOTTIE_URL = "lottie_url", LOOSE = "loose", MARKS = "marks", MIRROR = "mirror", OFF = "off", OVERLAY = "overlay";
    public static final String POSITIONS = "positions", POSTER_URL = "poster_url", PREVIEW_URL = "preview_url", PREVIOUS = "previous", REACH = "reach", REMOVED = "removed";
    public static final String RIGGED = "rigged", SAMPLES = "samples", SEG = "seg", UNDO = "undo", VARIANT_DESCRIPTION = "variant_description";
    public static final String VARIANT_TAGS = "variant_tags";
    // (2026-12-11) a sound effect's trigger words, and the effects a scene's spoken words suggest
    public static final String BUILT_IN_TRIGGERS = "built_in_triggers", CONCEPTS = "concepts", EN = "en", HI = "hi", MATCH = "match", N = "n";
    public static final String CUES = "cues", FITS = "fits", REPLACES = "replaces";   // (2027-01-02) sound cues
    public static final String SUGGESTIONS = "suggestions", TRIGGER = "trigger", TRIGGERS = "triggers";
    // (2026-12-13) one search of the Catalog: by meaning or by words, and a match close enough to use as it is
    public static final String CLOSE = "close", LIMIT = "limit", MEANING = "meaning", WORDS = "words";
    // (2026-12-17) accuracy filtering (a minimum, a formula, unscored items), scores that are left out, source tags
    public static final String ACCURACY_SCORE = "accuracy_score", FORMULA = "formula", INVALID = "invalid", MIN_ACCURACY = "min_accuracy";
    public static final String NOTE = "note", SOURCES = "sources", UNSCORED = "unscored", VARIANT = "variant";
    /** (2026-12-18) a picture's warnings (ImageWarnings), in its page copy. */
    public static final String WARNINGS = "warnings";
    /** (2026-12-29) what the owner decided about an item's alerts (Alerts), and the ones found but turned off, in its page copy. */
    public static final String ALERTS = "alerts", MISSING_TEXT = "missing_text", WARNINGS_OFF = "warnings_off";
    /** (2026-12-18) the search's order: az, za, newest, oldest (the Library pages' Sort). */
    public static final String SORT = "sort";
    /** (2026-12-28) the paged search of pictures and sounds (MediaFindService): who made a sound, its licence, the page and its size, how many match. */
    public static final String CREATOR = "creator", FIELDS = "fields", LICENSE = "license", PAGE = "page", PAGES = "pages", PER = "per", TOTAL = "total";
}
