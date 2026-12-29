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

    /** done: made; dropped: no longer wanted (its card deleted, its settings changed), nothing written; failed: why not. */
    record Outcome(String result, String reason) {
        public static Outcome done() { return new Outcome("done", ""); }
        public static Outcome dropped(String why) { return new Outcome("dropped", why); }
        public static Outcome failed(String why) { return new Outcome("failed", why); }
    }
}
