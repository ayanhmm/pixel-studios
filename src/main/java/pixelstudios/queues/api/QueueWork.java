package pixelstudios.queues.api;

import java.util.Map;
import java.util.function.BooleanSupplier;

/** One kind of work done from a line (2026-12-29): the core's queues know nothing of what a job makes. */
public interface QueueWork {
    /** The kind of job it does (the job's "kind"). */
    String kind();

    /** Does one job, outside the studio's lock. skipped(): the job was taken out of its line meanwhile, so nothing of it may
     *  be kept. Never throws for a job that can't be done: it says why. */
    Outcome run(Map<String, Object> job, BooleanSupplier skipped) throws InterruptedException;

    /** (2027-01-01) When a line stopped by a daily limit at since may go on (ms): asked each time, so a changed limit counts at once. */
    default long resumeAt(String queue, long since) { return since + 3_600_000L; }

    /** (2027-01-01) When a line of this kind may start its next job (ms; its connection's limit), 0 for now. */
    default long startAt(String queue) { return 0; }

    /** (2027-01-01) Its turn on this Mac (MacTurn's levels): a job waits while anything more urgent waits or works. Voices go first. */
    default int macLevel() { return 3; }

    /** (2027-01-01) What the page shows beside a line of this kind (when its next job goes, and the like); {} for nothing. */
    default Map<String, Object> notes(String queue) { return Map.of(); }

    /** done: made; dropped: no longer wanted (its card deleted, its settings changed), nothing written; failed: why not;
     *  (2027-01-01) daily: the service's limit for the day is reached: the job waits, first in its line, and the line waits
     *  until its reset (or is paused, with why, when pause is true). */
    record Outcome(String result, String reason, boolean pause) {
        public static Outcome done() { return new Outcome("done", "", false); }
        public static Outcome dropped(String why) { return new Outcome("dropped", why, false); }
        public static Outcome failed(String why) { return new Outcome("failed", why, false); }
        public static Outcome daily(String why, boolean pause) { return new Outcome("daily", why, pause); }
    }
}
