package pixelstudios.util;

/**
 * Whose turn it is on this computer (2026-12-29, owner: "all on this Mac share ONE turn"). The heavy work done here
 * (voices, scenes and video builds, background removal, painting a picture) goes one step at a time, and work waiting in
 * a queue lets more urgent work go first: voices, then scenes and video builds, then background removal, then painting.
 *
 * <p>Only counts are kept here: who waits and who works, at which level. The work itself keeps its own locks (the model
 * host's one job at a time, the build line), unchanged. A queue's step ({@link #queueStep}) waits while anything more
 * urgent waits or works, and is marked while it runs; a build ({@link #take}) waits for a queue's step that is running
 * to finish (a picture being painted is never cut off). Nothing here is held while it waits, so it can't lock anything
 * else up; a thread that already holds the model host's lock doesn't wait at all (the caller says so).
 */
public final class MacTurn {
    private MacTurn() {}

    /** The levels, most urgent first. */
    public static final int VOICES = 0, SCENES = 1, CUTOUT = 2, PAINTING = 3;
    private static final String[] WHAT = { "voices", "a scene or a video build", "a background removal", "a picture being painted" };
    private static final Object TURN = new Object();
    /** Waiting and working counts at each level, of work that isn't a queue's (guarded by TURN). */
    private static final int[] waiting = new int[4], working = new int[4];
    /** Queue steps running now (guarded by TURN). */
    private static int queueSteps;
    private static final ThreadLocal<Boolean> QUEUE = ThreadLocal.withInitial(() -> false);

    /** Something marked while it waits or works; close() ends it. */
    public interface Hold extends AutoCloseable { @Override void close(); }

    /** Marks this thread as a queue's worker (its steps let more urgent work go first). */
    public static void asQueue() { QUEUE.set(true); }
    public static boolean isQueue() { return QUEUE.get(); }

    /** Work that isn't a queue's, at a level: marked as waiting until {@link Hold#close()}, or as working after {@link #working}. */
    public static Hold waiting(int level) { return mark(waiting, level); }
    public static Hold working(int level) { return mark(working, level); }

    private static Hold mark(int[] counts, int level) {
        int lv = Math.max(0, Math.min(3, level));
        synchronized (TURN) { counts[lv]++; TURN.notifyAll(); }
        return new Hold() {
            private boolean open = true;
            @Override public void close() { synchronized (TURN) { if (open) { open = false; counts[lv]--; TURN.notifyAll(); } } }
        };
    }

    /** (A build, or a scene) marked as waiting while a queue's running step finishes, then as working; close() when done. */
    public static Hold take(int level) throws InterruptedException {
        Hold w = waiting(level);
        try {
            synchronized (TURN) { while (queueSteps > 0) TURN.wait(1000); }
        } finally {
            w.close();
        }
        return working(level);
    }

    /** What more urgent than this level waits or works now ("voices"…), or null when nothing does. */
    public static String ahead(int level) {
        synchronized (TURN) {
            for (int i = 0; i < Math.min(level, 4); i++) if (waiting[i] > 0 || working[i] > 0) return WHAT[i];
            return null;
        }
    }

    /** A queue's step at this level: waits while anything more urgent waits or works (stop() ends the wait early), then
     *  is marked as running until close(). For a thread that isn't a queue's, nothing is waited for. */
    public static Hold queueStep(int level, java.util.function.BooleanSupplier stop) throws InterruptedException {
        if (!isQueue()) return () -> {};
        synchronized (TURN) {
            while (ahead(level) != null && !stop.getAsBoolean()) TURN.wait(1000);
            queueSteps++;
        }
        return new Hold() {
            private boolean open = true;
            @Override public void close() { synchronized (TURN) { if (open) { open = false; queueSteps--; TURN.notifyAll(); } } }
        };
    }

    /** Wakes whoever waits for their turn (a queue paused or resumed). */
    public static void nudge() { synchronized (TURN) { TURN.notifyAll(); } }
}
