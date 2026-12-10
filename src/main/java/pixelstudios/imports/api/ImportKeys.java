package pixelstudios.imports.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only imports uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class ImportKeys {
    private ImportKeys() {}

    public static final String APPLIED = "applied", CHOSEN = "chosen", ELEMENTS_ADDED = "elements_added", EXPORTED = "exported";
    public static final String IMAGES_ADDED = "images_added", IMAGES_UPDATED = "images_updated", SCENES_NEW = "scenes_new";
    public static final String SCENES_UPDATED = "scenes_updated", VIDEOS_ADDED = "videos_added", VIDEO_IDS = "video_ids";
}
