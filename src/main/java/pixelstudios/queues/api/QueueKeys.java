package pixelstudios.queues.api;

/** The fields of a job and of a line, as saved ({@code user-data/work/queues/}) and as the page gets them (2026-12-29). */
public final class QueueKeys {
    private QueueKeys() {}

    /** A job: its id (one per thing it makes, so the same thing waits once at most), its line and kind of work. */
    public static final String ID = "id", QUEUE = "queue", KIND = "kind";
    /** What it makes and for what, in words, and the page it is on ({@code /<project>/<video>}). */
    public static final String NAME = "name", TITLE = "title", LINK = "link";
    /** Where its line works: "mac" (one at a time, with everything else on this Mac) or "online" (each line at once). */
    public static final String WHERE = "where", MAC = "mac", ONLINE = "online";
    /** queued, waiting (its turn on this Mac), running or failed; why (a failure, or what it waits for). */
    public static final String STATE = "state", REASON = "reason";
    public static final String QUEUED = "queued", WAITING = "waiting", RUNNING = "running", FAILED = "failed";
    /** Its place (smaller goes first), when it was asked for and when it started (ms). */
    public static final String ORDER = "order", ASKED_MS = "asked_ms", STARTED_MS = "started_ms";
    /** A line: its name, whether it is paused, how many jobs it has done and how long they took in all (ms). */
    public static final String PAUSED = "paused", RUNS = "runs", TOOK_MS = "took_ms";
    /** The listing: the lines, each with its jobs; the failed jobs; whether any line works now. */
    public static final String QUEUES = "queues", JOBS = "jobs", BUSY = "busy";
    /** (2027-01-01) A job held by its video's Pause (it waits, and starts nothing); a job that may not start before a moment (ms).
     *  A line stopped by a service's daily limit: since when (ms), and until when it waits (ms, worked out from the limits each time). */
    public static final String HELD = "held", NOT_BEFORE_MS = "not_before_ms", DAILY_SINCE_MS = "daily_since_ms", RESUME_MS = "resume_ms";
    /** (2027-01-01) A line's count: jobs done since it was last empty, and jobs asked for in that time. */
    public static final String DONE = "done", ASKED = "asked";
    /** Asking for one that already waits. */
    public static final String ALREADY = "already";
}
