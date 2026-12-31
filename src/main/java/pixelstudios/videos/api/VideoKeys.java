package pixelstudios.videos.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only videos uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class VideoKeys {
    private VideoKeys() {}

    public static final String ALREADY = "already", AUDIO_EFFECTIVE = "audio_effective", AUDIO_PICK = "audio_pick", BEAT_MS = "beat_ms";
    public static final String BUILD = "build", BUILDING = "building", CHECKED = "checked", CAMERA_NOTE = "camera_note", CAMERA_NOTES = "camera_notes";
    public static final String CANCELLED_RUN = "cancelled_run", CAPTIONS_OFF = "captions_off", CROPPED_FORMAT = "cropped_format", CUTS = "cuts";
    public static final String DOWNLOADS_FOLDER = "downloads_folder", EXPECT_MS = "expect_ms", FILE_MISSING = "file_missing";
    public static final String FINAL_FILE = "final_file", B64 = "b64", FINDINGS = "findings", FINAL_VERSIONS = "final_versions", FROM_PROJECT = "from_project";
    public static final String FROM_SITE = "from_site", FULL_PROMPT = "full_prompt", HAS_SCRIPT = "has_script", SCRIPT_SCENES = "script_scenes", LINKED = "linked";
    public static final String MANUAL = "manual", MEASURED = "measured", MOVED_MS = "moved_ms", NO_WATERMARK = "no_watermark", ORIGINAL_FILE = "original_file";
    public static final String PIXEL_STUDIOS_BUILD_STUCK_MS = "PIXEL_STUDIOS_BUILD_STUCK_MS";
    public static final String PIXEL_STUDIOS_PREP_STUCK_MS = "PIXEL_STUDIOS_PREP_STUCK_MS";
    public static final String PIXEL_STUDIOS_STALLED_FAIL_MS = "PIXEL_STUDIOS_STALLED_FAIL_MS";
    public static final String PIXEL_STUDIOS_STALL_MS = "PIXEL_STUDIOS_STALL_MS", POOL = "pool", POSTED = "posted";
    public static final String PROMPT_PREFIX = "prompt_prefix", P_AUDIO = "p_audio", P_BRAND = "p_brand", P_CROP = "p_crop";
    public static final String P_CROPS = "p_crops", P_FORMAT = "p_format", QUIET = "quiet", RENDERER = "renderer", RENDERING = "rendering";
    public static final String REQUESTED = "requested", REQUESTED_MS = "requested_ms", RR = "rr", RUN = "run", SIG_PLAIN = "sig_plain", MOVES_SIG = "moves_sig";
    public static final String STARTED = "started", STARTED_MS = "started_ms", STEP = "step", STUCK = "stuck", THUMB_PICK = "thumb_pick";
    public static final String THUMB_WAS = "thumb_was", VERSIONS = "versions", VERSIONS_MISSING = "versions_missing", VERTICAL = "vertical";
    public static final String VOICE_MISSING = "voice_missing", VOICE_STALE = "voice_stale", WATERMARKS_DRAWN = "watermarks_drawn";
    public static final String WHY_NOT = "why_not";
    /** (2026-12-31) true: the scenes' own voices are neither made at Compile nor heard; one long voice speaks for the video. Their words stay. */
    public static final String SCENES_SILENT = "scenes_silent";
    /** (2026-12-28) a 3D scene's timed sound: how long it plays (seconds of the scene), and the seconds of a looping one already gone when the scene began. */
    public static final String SFX_SECS = "secs", SFX_SKIP = "skip";
    // (2026-12-28) the music of a scene's Audio card: in the mix (its own track, whether it goes down under a voice, and when), and what the finished video was compiled with
    public static final String CARD = "card", CARD_DUCK = "card_duck", QUIET_AT = "quiet_at", FINAL_MUSIC = "final_music", MUSIC_FROM = "music_from";
}
