package pixelstudios.addons.autopilot.api;

/**
 * Names of fields in saved JSON, requests and replies: the fields only the agent autopilot uses.
 * Each is the exact text on disk and on the wire, so changing a value changes the saved format.
 */
public final class AutopilotKeys {
    private AutopilotKeys() {}

    public static final String ADD_KEY = "add_key", AGENT_GUIDE_FILES = "agent_guide_files", AGENT_SCRIPTS = "agent_scripts", ANSWER = "answer";
    public static final String ANSWERED = "answered", APPROVAL = "approval", APPROVALS = "approvals", APPROVED = "approved", ARGS = "args";
    public static final String ARGUMENTS = "arguments", AS_IS = "as_is", AUTO_RANK = "auto_rank", B64 = "b64", BLOCK_REASON = "blockReason";
    public static final String BRIEF = "brief", CACHE_CONTROL = "cache_control", CACHE_CREATION_INPUT_TOKENS = "cache_creation_input_tokens";
    public static final String CACHE_READ_INPUT_TOKENS = "cache_read_input_tokens", CALL = "call", CALLS = "calls", CALL_ID = "call_id";
    public static final String CANDIDATES = "candidates", CANDIDATES_TOKEN_COUNT = "candidatesTokenCount", CANT = "cant";
    public static final String CAP_NOTED = "cap_noted", CHAT = "chat", CHATS = "chats", CHOICES_JSON = "choices_json", CHROME = "chrome";
    public static final String CLOTHES = "clothes", COMPLETION_TOKENS = "completion_tokens", CONTENT = "content", CONTENTS = "contents";
    public static final String CONTEXT = "context", COST = "cost", COVER = "cover", COVERS = "covers", CURRENCY = "currency", DAY = "day";
    public static final String DAYS = "days", DENIED = "denied", DENY_REASON = "deny_reason", DISABLED = "disabled";
    public static final String DOCUMENT_JSON = "document_json", DRAFTS = "drafts", DRAFT_ID = "draft_id", ENGINE = "engine", FIELDS = "fields";
    public static final String FIX = "fix", FUNCTION = "function", FUNCTION_CALL = "functionCall";
    public static final String FUNCTION_DECLARATIONS = "functionDeclarations", FUNCTION_RESPONSE = "functionResponse";
    public static final String GENERATION_CONFIG = "generationConfig", GROUPS = "groups", HAS_KEY = "has_key", HIDDEN_PAGE = "hidden_page";
    public static final String HITS = "hits", HOW = "how", IMAGE_URL = "image_url", INLINE_DATA = "inlineData", INPUT = "input";
    public static final String INPUT_SCHEMA = "input_schema", INPUT_TOKENS = "input_tokens", INSTALLED = "installed", JOB = "job", NEEDS = "needs";
    public static final String KEYS_AT = "keys_at", KEY_COUNT = "key_count", LAST = "last", LIMIT_REQUESTS = "limit_requests", LOG_N = "log_n";
    public static final String MATCH = "match", MAX_OUTPUT_TOKENS = "maxOutputTokens", MAX_STEPS = "max_steps", MAX_SWITCHES = "max_switches";
    public static final String MAX_TOKENS = "max_tokens", MEDIA_TYPE = "media_type", MESSAGES = "messages", MIME_TYPE = "mimeType";
    public static final String MODEL_ID = "model_id", MODEL_STYLE = "model_style", MODIFIED = "modified", MOVABLE_PARTS = "movable_parts";
    public static final String N = "n", NEED_GUIDES = "need_guides", NEED_SEARCH = "need_search", ON_THIS_MAC = "on_this_mac", OUTLOOK = "outlook";
    public static final String OUTPUT_TOKENS = "output_tokens", OWNERS_GUIDES = "owners_guides", PAGE_JOBS = "page_jobs", PAID = "paid";
    public static final String PAID_CHAT = "paid_chat", PAID_ONCE = "paid_once", PAUSED = "paused", PENDING = "pending";
    public static final String PERMISSIONS = "permissions", PICTURES = "pictures";
    public static final String PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS = "PIXEL_STUDIOS_AUTOPILOT_REMOTE_PORTS";
    public static final String PIXEL_STUDIOS_PORT = "PIXEL_STUDIOS_PORT", PM = "pm", PRICE_IN = "price_in", PRICE_OUT = "price_out";
    public static final String PROJECT_INSTRUCTIONS = "project_instructions", PROJECT_UNKNOWN = "project_unknown";
    public static final String PROMPT_FEEDBACK = "promptFeedback", PROMPT_TOKENS = "prompt_tokens", PROMPT_TOKEN_COUNT = "promptTokenCount", CACHED_CONTENT_TOKEN_COUNT = "cachedContentTokenCount", CACHED_INPUT_HEADER = "x-ps-cached-input-tokens";
    public static final String MEMORY = "memory", PROPERTIES = "properties", PROVIDER = "provider", PROVIDERS = "providers", QUESTION = "question", RAW = "raw";
    public static final String RAW_MODEL = "raw_model", RAW_STYLE = "raw_style", READING = "reading", READY = "ready", REASON = "reason";
    public static final String REMAINING_REQUESTS = "remaining_requests", REMAINING_TOKENS = "remaining_tokens", REMOVE = "remove";
    public static final String REPORT = "report", REQUESTS = "requests", REQUIRED = "required", RESPONSE = "response";
    public static final String RESTING_UNTIL = "resting_until", RESTING_WHY = "resting_why", REVERTED = "reverted", REVIEW_ID = "review_id";
    public static final String RPD = "rpd", RULES = "rules", RUNNER = "runner", RUNNING = "running", RUNS_OUT_AT = "runs_out_at";
    public static final String REVIEW_ROUNDS = "review_rounds", REVIEWED = "reviewed", WARNINGS = "warnings";   // (2026-12-14) review_video
    // (2026-12-17) accuracy scores in search_catalog: the owner's setting {on, use_at, review_at, formula} and each hit's advice
    public static final String ADVICE = "advice", CATALOG_ACCURACY = "catalog_accuracy", REVIEW_AT = "review_at", USE_AT = "use_at";
    public static final String SAVE_RECIPE = "save_recipe", SCHEMA = "schema", SCORES = "scores", SEEN = "seen", SKIN = "skin", SKINS = "skins";
    public static final String SLIDERS = "sliders", SLIM = "slim", SNAPSHOT = "snapshot", SNAPSHOTS = "snapshots", START_WITH = "start_with";
    public static final String STOP_REASON = "stop_reason", STOPPING = "stopping", SUMMARISING = "summarising";
    public static final String SUPPORTED_GENERATION_METHODS = "supportedGenerationMethods", SYSTEM = "system";
    public static final String SYSTEM_INSTRUCTION = "systemInstruction", TAKEN_MS = "taken_ms", TALKING = "talking", THOUGHT = "thought";
    public static final String THOUGHTS_TOKEN_COUNT = "thoughtsTokenCount", THOUGHT_SIGNATURE = "thoughtSignature", TODAY = "today";
    public static final String TOKENS = "tokens", TOKENS_IN = "tokens_in", TOKENS_OUT = "tokens_out", TOOL = "tool", TOOLS = "tools";
    public static final String TOOL_CALLS = "tool_calls", TOOL_CALL_ID = "tool_call_id", TOOL_GROUPS = "tool_groups";
    public static final String TOOL_USE_ID = "tool_use_id", TOPIC = "topic", TURN_STEPS = "turn_steps", UNTIL = "until", USAGE = "usage";
    public static final String VARIANTS_TODO = "variants_todo";
    public static final String WRITER_GUIDES = "writer_guides", TURN = "turn", TURN_SNAPS = "turn_snaps", LAST_STATUS = "last_status", UNDOABLE = "undoable";   // (2026-12-17) auto-pilot efficiency
    public static final String CHECK_TODO = "check_todo", CHECK_NUDGED = "check_nudged";
    // (2026-12-19) the video a chat works on, whether it was read since it changed, its last compile's review (chat/AutopilotWorkingVideo)
    public static final String WORKING_VIDEO = "working_video", REREAD = "reread", REVIEW_STATE = "review_state", CLOSE_NUDGED = "close_nudged";
    public static final String USAGE_METADATA = "usageMetadata", VISION = "vision", WEBSITES_THE_OWNER_RUNS = "websites_the_owner_runs";
    public static final String WRITING = "writing", YOUTUBE_DESCRIPTION = "youtube_description", YOUTUBE_TAGS = "youtube_tags";
    public static final String YOUTUBE_TITLE = "youtube_title", _UNREADABLE = "_unreadable";
    // (2026-12-19) workflows: their files, runs, and the fields a step's chat carries
    public static final String WORKFLOWS = "workflows", WORKFLOW = "workflow", NODES = "nodes", LINKS = "links", INPUTS = "inputs", FIELD = "field", OP = "op";
    public static final String BACK = "back", AT_LIMIT = "at_limit", SENT_BY = "sent_by", NODE = "node", RUN = "run", RUNS = "runs", INSTRUCTION = "instruction", OPTIONAL = "optional", PAUSE_BEFORE = "pause_before";
    public static final String STARTED = "started", ENDED = "ended", GATE = "gate", TRIES = "tries", ALERTS = "alerts", LEVEL = "level", BUILT_IN = "built_in";
    public static final String WF_RUN = "wf_run", WF_NODE = "wf_node", WF_GROUPS = "wf_groups", WF_MODELS = "wf_models", WF_WAITED = "wf_waited", WF_OUTPUT = "wf_output", WF_NUDGED = "wf_nudged";
    public static final String WF_BRIEF = "wf_brief", WF_STEP = "wf_step", STEPS_AT_ONCE = "workflow_steps_at_once", LAST_RUN = "last_run";
    public static final String WHEN_TAKEN = "taken", RESULT = "result", GATE_NODE = "gate_node";
    // (2026-12-20) a step's step-wise prompts: done in order after its instruction (workflow panel → Prompts)
    public static final String PROMPTS = "prompts";
    // (2026-12-27) a step with fresh eyes, and one that reads an input line by line (AutopilotFreshReader)
    public static final String FRESH = "fresh", ONE_BY_ONE = "one_by_one", EXPECT = "expect", SWIPE = "swipe", WHY = "why", LINE = "line";
    public static final String WF_LINES = "wf_lines", WF_READ = "wf_read", WF_READ_AT = "wf_read_at", WF_READ_ALL = "wf_read_all";
}
