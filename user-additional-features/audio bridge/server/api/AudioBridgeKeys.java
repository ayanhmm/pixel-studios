package pixelstudios.addons.audiobridge.api;

/** The names the Audio bridge's routes and saved beats use. */
public final class AudioBridgeKeys {
    private AudioBridgeKeys() {}

    public static final String AUDIO = "audio", BAR = "bar", BEATS = "beats", CONFIDENCE = "confidence", ERROR = "error";
    public static final String MADE = "made", PROGRESS = "progress", SAY = "say", SOURCE = "source", STATE = "state";
    public static final String STRONG = "strong", TEMPO = "tempo";
    /** What the page reads in the studio's config: the sounds whose beats are kept. */
    public static final String WITH_BEATS = "audio_bridge_beats";
    /** Confidence in plain words. */
    public static final String CLEAR = "clear", CHECK = "check";
    public static final String SAY_CLEAR = "The beat is clear", SAY_CHECK = "Check these by ear", SAY_NONE = "No steady beat found";
    /** Where beats came from: listened for, a rhythm the sound already had, or changed by hand. */
    public static final String FOUND = "found", RHYTHM = "rhythm", EDITED = "edited";
    /** A job's states. */
    public static final String IDLE = "idle", WORKING = "working", DONE = "done", FAILED = "failed", CANCELLED = "cancelled";
    /** The longest song it listens to, in seconds. */
    public static final double LONGEST = 600;
}
