package pixelstudios.projects.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only projects uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class ProjectKeys {
    private ProjectKeys() {}

    public static final String CLASH = "clash", PROJECT_CARD = "project_card", RECROPPING = "recropping", VIDEOS_KEPT = "videos_kept";
}
