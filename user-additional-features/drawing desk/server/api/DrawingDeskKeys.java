package pixelstudios.addons.drawingdesk.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the drawing desk uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class DrawingDeskKeys {
    private DrawingDeskKeys() {}

    public static final String COLORS = "colors", FOR = "for", JOINTED = "jointed", SKIN = "skin", OWN_VIEW = "own_view", PACK = "pack", PACKS = "packs";
    public static final String PACK_NAME = "pack_name";
    public static final String PROBLEMS = "problems", SKIP_MISSING = "skip_missing", VIEW_BOX = "viewBox";
}
