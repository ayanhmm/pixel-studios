package pixelstudios.store;

/**
 * Counts the files the store reads, on each thread by itself, so what one request read can be told apart from what the
 * watcher or a build read meanwhile. The studio keeps its data in memory; the disk_reads test uses this to fail when a
 * request starts reading more files than it did.
 */
public final class ReadCounter {
    private ReadCounter() {}

    private static final ThreadLocal<long[]> MINE = ThreadLocal.withInitial(() -> new long[1]);

    static void count() { MINE.get()[0]++; }

    /** How many files this thread has read through the store. */
    public static long soFar() { return MINE.get()[0]; }
}
