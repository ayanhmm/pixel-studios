package pixelstudios.addons.filmeditor.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the film editor uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class FilmEditorKeys {
    private FilmEditorKeys() {}

    public static final String C = "c", D = "d", DUCK = "duck", E = "e", END_FADE = "end_fade", IN = "in", L = "l", LEN = "len";
    public static final String MEDIA_URLS = "media_urls", O = "o", OUTSIDE = "outside", R = "r", RATIO = "ratio", ROUND = "round";
    public static final String SAVES = "saves", SCENES_SEEN = "scenes_seen", SCENE_LEN = "scene_len", SPACE = "space", SRC_LEN = "src_len";
    public static final String T = "t", VOICES_SEEN = "voices_seen", WH = "wh", WM = "wm";
}
