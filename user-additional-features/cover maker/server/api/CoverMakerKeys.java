package pixelstudios.addons.covermaker.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the cover maker uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class CoverMakerKeys {
    private CoverMakerKeys() {}

    public static final String ALIGN = "align", BAND = "band", BGBOX = "bgbox", CHARS = "chars", OUTLINE = "outline", PIC = "pic", ROT = "rot", TILT = "tilt", TURN = "turn";
    public static final String WAY = "way";
}
