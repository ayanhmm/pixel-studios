package pixelstudios.templates.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only templates uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class TemplateKeys {
    private TemplateKeys() {}

    public static final String BASE = "base", BG_MOTION = "bg_motion", BIG_TEXT = "big_text", CAMERA_WORDS = "camera_words", CHECK = "check";
    public static final String CURVE = "curve", TURN = "turn", TILT = "tilt";
    public static final String EASING = "easing", ENTER = "enter", EXIT = "exit", FACE = "face", FACES = "faces", INSTRUCTION = "instruction";
    public static final String INSTRUCTIONS_OWN = "instructions_own", KEYFRAMES = "keyframes", KINDS = "kinds", LENGTH_HINT = "length_hint";
    public static final String NEEDS_OWN = "needs_own", POINTS = "points", ROTATE = "rotate", SOUND_EFFECTIVE = "sound_effective";
    public static final String TEMPLATE_CHECK = "template_check", TEMPLATE_EFFECTIVE = "template_effective", TEMPLATE_NOTES = "template_notes";
    public static final String Z = "z";
}
