package pixelstudios.util;

/**
 * Names of fields in saved JSON, requests and replies: the fields that more than one part of the studio uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class Keys {
    private Keys() {}

    public static final String A = "a", ACCEPT_UNKNOWN_SOURCE = "accept_unknown_source", ACCOUNT = "account", ACCOUNTS = "accounts";
    public static final String ACCURACY = "accuracy", ACROSS = "across", ACTION = "action", ACTIONS = "actions", ADD = "add", ADDED = "added";
    public static final String ADDON = "addon", ADDONS = "addons", ADDRESS = "address", AFTER = "after", ALIASES = "aliases", ALL = "all", ALLOW = "allow";
    public static final String AMOUNT = "amount", APART = "apart", APP = "app", APPLY = "apply", APP_DIR = "app_dir", AR = "ar";
    public static final String AREAS = "areas", ASPECTS = "aspects", AT = "at", AUDIO = "audio", AUDIOS = "audios", AUDIO_TABS = "audio_tabs";
    public static final String AUTHORIZATION = "Authorization", AUTO = "auto", AUTOSAVE = "autosave", AUTOTUNE = "autotune", A_NAME = "a_name";
    public static final String B = "b", BACKGROUND = "background", BACKGROUND_MUSIC = "background_music", BG = "bg", BLOCK = "block";
    public static final String BLOCKED = "blocked", BLOCKS = "blocks", BLOCK_SETTINGS = "block_settings", BOTTOM = "bottom", BOX = "box", BRAND = "brand", BUILT = "built";
    public static final String BUILTIN = "builtin", BY = "by", BYTES = "bytes", BY_NAME = "by_name", BY_SHAPE = "by_shape", B_NAME = "b_name";
    public static final String CAMERA = "camera", CAMERA_EFFECTIVE = "camera_effective", CAPS = "caps", CAPTION = "caption";
    public static final String CAPTIONED = "captioned", CAPTIONS = "captions", CAPTION_SITE = "caption_site", CARD = "card", CARRY = "carry";
    public static final String CAST = "cast", CATALOG = "catalog", CATALOG_USERS = "catalog_users", CATEGORIES = "categories";
    public static final String CATEGORY = "category", CHANGED = "changed", CHANNEL_ID = "channel_id", CHANNEL_TITLE = "channel_title";
    public static final String CHARACTERS = "characters", CHOICES = "choices", CIPHER = "cipher", CLEAN = "clean", CLEANED = "cleaned", CLIENT_ID = "client_id";
    public static final String CLIENT_SECRET = "client_secret", CLIP = "clip", CLIPS = "clips", CLIP_IDS = "clip_ids";
    public static final String CLIP_LENGTH = "clip_length", CLIP_ORDER = "clip_order", CLIP_VOLUME = "clip_volume", COLOR = "color";
    public static final String COMMENTS = "comments", CONFIG = "config", CONNECTIONS = "connections", CONNECTIONS_COUNT = "connections_count";
    public static final String CONNECTIONS_CRYPTO = "connections_crypto", COUNT = "count", CREATED = "created", CREDIT = "credit";
    public static final String CROP = "crop", CROPPED = "cropped", CROPS = "crops", CSS = "css", CUSTOM = "custom";
    public static final String CUSTOM_SIZES = "custom_sizes", CUTOUT_BY = "cutout_by", CUTOUT_WAIT = "cutout_wait", CUT_FROM = "cut_from";
    public static final String DAMAGED_CLIPS = "damaged_clips", DATA = "data", DEFAULT = "default", DEG = "deg", DELAY = "delay";
    public static final String DELETED = "deleted", DEMO = "demo", DESCRIPTION = "description", DETAIL = "detail", DETAILS = "details";
    public static final String DIM = "dim", DOC = "doc", DOMAINS = "domains", DONE = "done", DRAWN_FACING = "drawn_facing";
    public static final String DURATION = "duration", EASE = "ease", EDIT = "edit", EDITED = "edited", EFFECTS = "effects";
    public static final String EFFECTS_SKIPPED = "effects_skipped", ELEMENT = "element", ELEMENTS = "elements", EMOTION = "emotion";
    public static final String EMOTIONS = "emotions", EMOTIONS_BY_LANGUAGE = "emotions_by_language", ENABLED = "enabled", END = "end", ERROR = "error", ERRORS = "errors", EVERY = "every";
    public static final String EXISTS = "exists", EXTRAS = "extras", FADE_IN = "fade_in", FADE_OUT = "fade_out", FAILED = "failed";
    public static final String FFMPEG_THREADS = "ffmpeg_threads", FILE = "file", FILES = "files", FINAL = "final", FINAL_BUILT = "final_built";
    public static final String FINAL_COMPILED = "final_compiled", FINAL_DURATION = "final_duration", FINAL_FORMAT = "final_format";
    public static final String FINAL_STALE = "final_stale", FINAL_UNMARKED = "final_unmarked", FINISHED = "finished", FIRST = "first";
    public static final String FIT = "fit", FLIP = "flip", FOLDER = "folder", FOLDERS = "folders", FORCE = "force", FORMAT = "format";
    public static final String FPS = "fps", FRAME = "frame", FROM = "from", FROM_IMAGE = "from_image", FROZEN = "frozen", FULL = "full";
    public static final String GEN = "gen", GENERATORS = "generators", GEN_DUE = "gen_due", GOOGLE_APP = "google_app", GROUP = "group";
    public static final String GUIDES = "guides", GUIDE_TOPICS = "guide_topics", H = "h", HANDLE = "handle", HEADER = "header", HEARD = "heard";
    public static final String HEARD_PARTIAL = "heard_partial", HEARD_WORDS = "heard_words", HEIGHT = "height", HELP_TEXTS = "help_texts", HIDDEN = "hidden";
    public static final String HIDE = "hide", HIT = "hit", HOLD = "hold", HOLDS = "holds", HOST = "host", HTML = "html", ICON = "icon";
    public static final String ID = "id", IDEA = "idea", IDEAS = "ideas", IDS = "ids", IG_USER_ID = "ig_user_id", IMAGE = "image";
    public static final String IMAGES = "images", IMAGE_ID = "image_id", IMAGE_REFS = "image_refs", IMAGE_TABS = "image_tabs", INBOX = "inbox";
    public static final String INDEX = "index", INSTAGRAM = "instagram", INSTRUCTIONS = "instructions";
    public static final String INSTRUCTION_TOPICS = "instruction_topics", INTENSITY = "intensity", ISSUES = "issues", ITEMS = "items";
    public static final String ITERATIONS = "iterations", IV = "iv", JOBS = "jobs", KDF = "kdf", KEY = "key", KEYS = "keys", KIND = "kind";
    public static final String LABEL = "label", LANGUAGE = "language", LAST_TEST = "last_test", LAYERS = "layers", LAYOUT = "layout";
    public static final String LEFT = "left", LENGTH = "length", LENGTH_AUTO = "length_auto", LIBRARY = "library";
    public static final String LIBRARY_EXAMPLES = "library_examples", LIFT = "lift", LIGHT = "light", LIKES = "likes", LINES = "lines", LIPSYNC = "lipsync";
    public static final String LOCAL = "local", LOCAL_MODELS = "local_models", LOCK = "lock", LOG = "log", LOOP = "loop", LOTTIE = "lottie";
    public static final String EQUALISER = "equaliser", EQUALISER_FILTERS = "equaliser_filters";   // (2026-12-18) a video's equaliser (the voice studio add-on's)
    /** (2026-12-30) a scene's named lists of times (scenes/TimeMarks) and a sound's rhythm (catalog/AudioRhythm). */
    public static final String TIME_MARKS = "time_marks", RHYTHM = "rhythm";
    public static final String VIDEO_STYLE = "video_style", VIDEO_STYLE_SETTINGS = "video_style_settings";   // (2026-12-27) a video style (the video styles add-on's) on a project, video or scene, and its own settings
    public static final String AUTO_DUCKING = "auto_ducking", DUCKING_FILTERS = "ducking_filters", DUCK_KEY_ONLY = "duck_key_only";   // (2026-12-18) music lowered under the voice (the voice studio add-on's)
    public static final String LOUDNESS = "loudness", MADE = "made", MAKER = "maker", MAKER_EFFECTIVE = "maker_effective", MARK = "mark";
    public static final String MAPS = "maps", MATERIAL = "material";
    public static final String MARKED_FILE = "marked_file", MATCH_DOMAINS = "match_domains", MAX = "max", MEDIA = "media", MEDIUM = "medium";
    public static final String MESSAGE = "message", META = "meta", MIME = "mime", MIN = "min", MISMATCH = "mismatch", MISSING = "missing";
    public static final String MODE = "mode", MODEL = "model", MODELS = "models", MORE = "more", MORPHS = "morphs", MOTION = "motion", MOUTH = "mouth", MOUTH_LEN = "mouth_len";
    public static final String MOVE = "move", MOVEMENT = "movement", MOVEMENTS = "movements", MOVES = "moves", MS = "ms";
    public static final String MUSIC_MOOD = "music_mood", MUTE = "mute", NAME = "name", NAMES = "names", NARRATION = "narration", NARRATION_KEPT = "narration_kept", CAPTION_TEXT = "caption_text";
    public static final String NEEDS = "needs", NEUTRAL = "neutral", NEW_VIDEOS = "new_videos", NOTE = "note", NOTES = "notes", NOW = "now";
    public static final String OFFSET = "offset", OK = "ok", ON = "on", ONCE = "once", ON_SCREEN_TEXT = "on_screen_text", OPACITY = "opacity";
    public static final String OPEN = "open", OPTIONS = "options", ORDER = "order", ORIGINAL = "original", OUTPUT = "output";
    public static final String OVERLAP_OK = "overlap_ok", OVERRIDES = "overrides", OWNER = "owner", OWNER_ID = "owner_id";
    public static final String PAGE_VERSION = "page_version", PARAMETERS = "parameters", PARAMS = "params", PARENT = "parent", PART = "part";
    public static final String PARTS = "parts", PASSPHRASE = "passphrase", PATH = "path", PAUSE = "pause", PAUSE_AFTER = "pause_after";
    public static final String PERCENT = "percent", PERMALINK = "permalink", PHASE = "phase", PICK = "pick", PICKED = "picked";
    public static final String PICTURE = "picture", PIECE = "piece", PIECES = "pieces", PINNED = "pinned", PITCH = "pitch", PIVOT = "pivot";
    public static final String PLACE = "place", PLACES = "places", PLAN = "plan", PLATFORM = "platform", PORT = "port", POSE = "pose";
    public static final String POSES = "poses", POSITION = "position", POST = "post", POSTED_AT = "posted_at", POSTER = "poster";
    public static final String POST_SAVES = "post_saves", POST_STATUS = "post_status", PRESET = "preset", PRESETS = "presets";
    public static final String PREVIEW = "preview", PROBLEM = "problem", PROJECT = "project", PROJECTS = "projects";
    public static final String PROJECT_EXAMPLES = "project_examples", PROJECT_ID = "project_id", PROMPT = "prompt", PROMPTS = "prompts";
    public static final String PROMPT_SUFFIX = "prompt_suffix", PUBLISH = "publish", Q = "q", QUALITY = "quality", QUERY = "query";
    public static final String QUEUED = "queued", RECIPE = "recipe", RECIPES = "recipes", REEL = "reel", REELS = "reels", REEL_IDS = "reel_ids";
    public static final String REFRESH_TOKEN = "refresh_token", REMOVE_EXTRA = "remove_extra", RENDERED = "rendered";
    public static final String RENDER_OPTIONS = "render_options", RESET = "reset", RESULT = "result", RESULTS = "results", REV = "rev";
    public static final String REVEAL = "reveal", REVERB = "reverb", RIG = "rig", RIGHT = "right", ROLE = "role", SAID = "said", SALT = "salt";
    public static final String SAME = "same", SAVE = "save", SAVED = "saved", SAVED_AT = "saved_at", SCALE = "scale", SCANS = "scans";
    public static final String SCENE = "scene", SCENES = "scenes", SCHEDULE = "schedule", SCOPE = "scope", SCORE = "score", SCRIPT = "script";
    public static final String SCRIPTS = "scripts", SENT = "sent", SERVER = "server", SET = "set", SETTINGS = "settings", SETUP = "setup";
    public static final String SFX = "sfx", SFX_TIMES = "sfx_times", SHAPE = "shape", SHAPES = "shapes", SIG = "sig", SINCE = "since";
    public static final String SITE = "site", SITES = "sites", SIZE = "size", SKIP = "skip", SKIP_MOTIONS = "skip_motions", SKIPPED = "skipped", SLOTS = "slots";
    public static final String SMALLER = "smaller", SOUND = "sound", SOURCE = "source", SOURCE_MANUAL = "source_manual";
    public static final String SOURCE_NAME = "source_name", SOURCE_PAGE = "source_page", SOURCE_SITE = "source_site", SOURCE_URL = "source_url";
    public static final String SPEC = "spec", SPEECH = "speech", SPEED = "speed", SPEED_X = "speed_x", SRC = "src", STAGE = "stage";
    public static final String STALE = "stale", START = "start", STATE = "state", STATS = "stats", STATUS = "status", STEPS = "steps";
    public static final String STORY = "story", STYLE = "style", STYLES = "styles", STYLE_HEADERS = "style_headers", SUBTITLES = "subtitles";
    public static final String SUMMARY = "summary", SVG = "svg", SWING = "swing", SWITCH = "switch", TABS = "tabs", TAGS = "tags";
    public static final String TALKS = "talks", TEMPLATE = "template", TEMPLATES = "templates", TEMPLATE_SETTINGS = "template_settings";
    public static final String TEST = "test", TEST_BODY = "test_body", TEXT = "text", THINGS = "things", THINGS_ONLY = "things_only";
    public static final String THINGS_ONLY_WHY = "things_only_why", THING_SIZES = "thing_sizes", THUMB = "thumb", THUMBNAIL = "thumbnail";
    public static final String THUMB_MODE = "thumb_mode", THUMB_POOL = "thumb_pool", TIMES = "times", TIMES_NOTE = "times_note";
    public static final String TIMING_MODEL = "timing_model", TITLE = "title", TO = "to", TOKEN = "token", TOP = "top", TRACK = "track";
    public static final String TRACKS = "tracks", TRANSPARENT = "transparent", TRIM = "trim", TRIM_END = "trim_end", TRIM_OWN = "trim_own";
    public static final String TRIM_START = "trim_start", TWIST = "twist", TYPE = "type", UNCLEANED = "uncleaned", UNSAVED = "unsaved", UPDATED = "updated", URL = "url";
    public static final String UNREADABLE = "unreadable", USE = "use", USED = "used", SITE_USED = "site_used", USED_BY = "used_by", USERNAME = "username", USER_DATA = "user_data", V = "v";
    public static final String VALUE = "value", VALUES = "values", VARIANT = "variant", VARIANTS = "variants", VARIANT_ID = "variant_id";
    public static final String VARIANT_NAME = "variant_name", VERSION = "version", VIA = "via", VIDEO = "video", VIDEOS = "videos";
    public static final String VIDEO_CHECKS = "video_checks", VIDEO_FOLDERS = "video_folders", VIDEO_ID = "video_id", VIDEO_PROJECTS = "video_projects";
    public static final String VIDEO_QUALITIES = "video_qualities", VIDEO_TABS = "video_tabs", VIEWS = "views", VISUAL = "visual";
    public static final String VOICE = "voice", VOICES = "voices", VOICE_EMOTIONS = "voice_emotions", VOICE_MODEL = "voice_model";
    public static final String VOICE_MORE = "voice_more", VOICE_NAME = "voice_name", VOICE_PICK = "voice_pick", VOICE_REMAKE = "voice_remake";
    public static final String VOICE_STYLE = "voice_style", VOICE_TIMES = "voice_times", VOICE_VOLUME = "voice_volume", VOLUME = "volume";
    public static final String W = "w", WAIT = "wait", WAITING = "waiting", WAITING_SINCE = "waiting_since", WARNING = "warning", WAS = "was";
    public static final String WATCH_FOLDERS = "watch_folders", WATERMARKS = "watermarks", WATERMARKS_BY_SHAPE = "watermarks_by_shape";
    public static final String WATERMARKS_DEFAULT = "watermarks_default", WATERMARKS_NOTE = "watermarks_note";
    public static final String WATERMARKS_OWN = "watermarks_own", WATERMARK_FOLDERS = "watermark_folders", WATERMARK_FONTS = "watermark_fonts";
    public static final String WEIGHT = "weight", WHAT = "what", WHEN = "when", WHERE = "where", WIDTH = "width", WORD = "word";
    public static final String WORDS = "words", WORDS_LOST = "words_lost", X = "x", Y = "y", YOUTUBE = "youtube", YT_THUMB = "yt_thumb";
    public static final String YT_THUMB_STYLE = "yt_thumb_style", _AT = "_at", _NAMES = "_names", _NOTE = "_note", _V = "_v";
    public static final String _VOICE_NAME = "_voice_name";
    // (2026-12-29) voice models that act: their abilities, a line's direction, and a voice card's description and sample
    public static final String ACTING = "acting", DIRECTION = "direction", DIRECTIONS = "directions", SAMPLE = "sample", SAMPLE_OK = "sample_ok";
    public static final String SEED = "seed", TAKES_SPEED = "takes_speed", VOICE_DESCRIPTION = "voice_description", VOICE_SAMPLE = "voice_sample";
    public static final String EMOTION_SAMPLE = "emotion_sample";   // (2027-01-01) the recording a line's feeling is borrowed from
    // (2026-12-29) ways of saying a line: Catalog → Audio → Dialogue delivery
    public static final String DELIVERY = "delivery", DELIVERIES = "deliveries", VOICE_SAMPLES = "voice_samples";   // (2026-12-31) voice_samples: Catalog → Audio → Voice samples
}
