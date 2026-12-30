package pixelstudios.addons.voicestudio.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the voice studio uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class VoiceStudioKeys {
    private VoiceStudioKeys() {}

    public static final String ABC = "abc", ABOUT = "about", ADD9 = "add9", ATTACK = "attack", AUG = "aug", BEATS = "beats", BLIP = "blip";
    public static final String CHORDS = "chords", COIN = "coin", COMPRESS = "compress", DECAY = "decay", DEESS = "deess", DIM7 = "dim7";
    public static final String DOR = "dor", DORIAN = "dorian", DUR = "dur", ECHO = "echo", EXPLOSION = "explosion", FEEDBACK = "feedback";
    public static final String FILTER = "filter", FILTERS = "filters", FINISH = "finish", FLUTE = "flute", FREQ = "freq", FREQ_END = "freq_end";
    public static final String GAIN = "gain", GATE = "gate", HARMONICS = "harmonics", INSTRUMENTS = "instruments", JUMP = "jump";
    public static final String LASER = "laser", LIMITS = "limits", LOC = "loc", LOCRIAN = "locrian", LYD = "lyd", LYDIAN = "lydian";
    public static final String LYRICS = "lyrics", M = "m", M6 = "m6", M7 = "m7", M7_2 = "M7", M9 = "m9", MAJ = "maj", MAJ7 = "maj7";
    public static final String MAJ9 = "maj9", MELODY = "melody", MIN7 = "min7", MIX = "mix", MIXOLYDIAN = "mixolydian", MOOD = "mood";
    public static final String MOODS = "moods", MUSIC = "music", NORMALIZE = "normalize", OLD_PARAMS = "oldParams", PHR = "phr";
    public static final String PHRYGIAN = "phrygian", PIANO = "piano", POWERUP = "powerup", P_ARP_MOD = "p_arp_mod";
    public static final String P_ARP_SPEED = "p_arp_speed", P_BASE_FREQ = "p_base_freq", P_DUTY = "p_duty", P_DUTY_RAMP = "p_duty_ramp";
    public static final String P_ENV_ATTACK = "p_env_attack", P_ENV_DECAY = "p_env_decay", P_ENV_PUNCH = "p_env_punch";
    public static final String P_ENV_SUSTAIN = "p_env_sustain", P_FREQ_LIMIT = "p_freq_limit", P_FREQ_RAMP = "p_freq_ramp";
    public static final String P_HPF_FREQ = "p_hpf_freq", P_LPF_FREQ = "p_lpf_freq", P_PHA_OFFSET = "p_pha_offset", P_PHA_RAMP = "p_pha_ramp";
    public static final String P_REPEAT_SPEED = "p_repeat_speed", P_VIB_SPEED = "p_vib_speed", P_VIB_STRENGTH = "p_vib_strength";
    public static final String RELEASE = "release", REPEAT = "repeat", RUMBLE = "rumble", SAMPLE_RATE = "sample_rate";
    public static final String SAMPLE_SIZE = "sample_size", SEED = "seed", SFXR = "sfxr", SOURCES = "sources", STARTERS = "starters";
    public static final String STUDIO = "studio", SUS = "sus", SUS2 = "sus2", SUS4 = "sus4", TEMPO = "tempo", TONIC = "tonic";
    public static final String TRIM_SILENCE = "trim_silence", WAVE_TYPE = "wave_type", WOBBLE_DEPTH = "wobble_depth";
    public static final String WOBBLE_RATE = "wobble_rate";
    // (2026-12-18) the equaliser
    public static final String BANDS = "bands", BUILT_IN = "built_in", EQ = "eq", EQUALISER = "equaliser", EQUALISED = "equalised", EQUALISERS = "equalisers", SLOPE = "slope", TYPES = "types";
    // (2026-12-30) the music bed's beat and its instruments' volumes
    public static final String BARS = "bars", BEAT = "beat", PATTERNS = "patterns", ROWS = "rows", STEPS = "steps", VOLUMES = "volumes";
    // (2026-12-30) backing music while recording
    public static final String BACKING = "backing", BACKING_AT = "backing_at", COUNT_IN = "count_in", LISTEN = "listen", NUDGE = "nudge", SAVE = "save";
}
