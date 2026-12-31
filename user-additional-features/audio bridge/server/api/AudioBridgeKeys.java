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
    /** The add-on's own field on a video (kept by the studio wherever the video goes): which song it is cut to, the part
     *  of the song it uses (from, to: song seconds), the beats in a bar, how scene edges snap, and which beats it was cut to. */
    public static final String VIDEO_FIELD = "audio_bridge";
    public static final String FROM = "from", TO = "to", SNAP = "snap", BEATS_MADE = "beats_made";
    /** (2026-12-31) Each scene's length before the video was first cut to a song (0: as long as its voice), so turning it off can put them back. */
    public static final String WAS = "was";
    /** How a dragged scene edge snaps: not at all, to every beat, to strong beats. */
    public static final String SNAP_OFF = "off", SNAP_ALL = "all", SNAP_STRONG = "strong";
    /** The scenes' named marks it writes: the song's beats and its strong beats, from each scene's start. */
    public static final String MARK_BEATS = "beats", MARK_STRONG = "strong-beats";
    public static final String LABEL_BEATS = "The song's beats", LABEL_STRONG = "The song's strong beats";
    /** The longest song it listens to, in seconds. */
    public static final double LONGEST = 600;
}
