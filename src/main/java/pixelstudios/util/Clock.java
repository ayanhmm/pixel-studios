package pixelstudios.util;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.BooleanSupplier;

/**
 * The time that waiting work goes by (2027-01-01, the owner: "Use a stand-in service and a made-up clock, never a real key
 * and never real waiting"). Normally the computer's own clock. With {@code PIXEL_STUDIOS_FAKE_CLOCK=1} (the tests only) it
 * is a made-up clock that moves only when {@link #advance} is called, and a wait on it never waits for real: it wakes when
 * the made-up time reaches its end, or when something changed ({@link #nudge}).
 */
public final class Clock {
    private Clock() {}

    private static final boolean FAKE = "1".equals(System.getenv("PIXEL_STUDIOS_FAKE_CLOCK"));
    private static final Object TICK = new Object();
    private static final List<Runnable> MOVED = new CopyOnWriteArrayList<>();
    private static volatile long offset;

    /** Whether this is the tests' made-up clock. */
    public static boolean fake() { return FAKE; }

    /** Now, in milliseconds. */
    public static long now() { return FAKE ? FAKE_START + offset : System.currentTimeMillis(); }
    private static final long FAKE_START = System.currentTimeMillis();

    /** The made-up clock moves on (the tests); refused on the real one. */
    public static boolean advance(long ms) {
        if (!FAKE || ms < 0) return false;
        offset += ms;
        nudge();
        for (Runnable r : MOVED) r.run();
        return true;
    }

    /** Run when the made-up clock moves (the queues look again). */
    public static void onMove(Runnable r) { MOVED.add(r); }

    /** Something a wait depends on changed (a limit was edited): every wait looks again at once. */
    public static void nudge() { synchronized (TICK) { TICK.notifyAll(); } }

    /**
     * Waits until until() says so, at most a second at a time of real time, looking again whenever the time moves or
     * something changed: until() is asked again each time, so a changed limit counts at once. Ends early when stop() says
     * so; false then.
     */
    public static boolean waitUntil(java.util.function.LongSupplier until, BooleanSupplier stop) throws InterruptedException {
        while (true) {
            if (stop.getAsBoolean()) return false;
            long left = until.getAsLong() - now();
            if (left <= 0) return true;
            synchronized (TICK) { TICK.wait(FAKE ? 1000 : Math.min(left, 1000)); }
        }
    }
}
