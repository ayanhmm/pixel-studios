package pixelstudios.addons.autopilot.api;

import java.util.function.BooleanSupplier;

/**
 * Auto-pilot: whether the owner pressed Stop on the chat this thread is working for (2026-12-12, Ayan: "stop/pause button
 * not working"). A chat's worker sets it for the length of a turn; the model call and the router's waits look at it every
 * quarter second, so Stop ends a long call or a wait at once instead of after it. Threads that aren't a chat's worker never stop.
 * (Not Thread.interrupt: that would also break the studio's file writes on the same thread.)
 */
public final class StopSignal {
    private StopSignal() {}

    private static final ThreadLocal<BooleanSupplier> NOW = new ThreadLocal<>();

    /** This thread works for a chat: asked is true once its Stop is pressed. */
    public static void set(BooleanSupplier asked) { if (asked == null) NOW.remove(); else NOW.set(asked); }

    public static void clear() { NOW.remove(); }

    /** True once Stop was pressed for the chat this thread works for. */
    public static boolean stopped() {
        BooleanSupplier s = NOW.get();
        try { return s != null && s.getAsBoolean(); } catch (RuntimeException e) { return false; }
    }

    /** Sleeps up to ms, in short steps; false when Stop was pressed meanwhile (or the thread was interrupted). */
    public static boolean sleep(long ms) {
        long until = System.currentTimeMillis() + ms;
        while (true) {
            if (stopped()) return false;
            long left = until - System.currentTimeMillis();
            if (left <= 0) return true;
            try { Thread.sleep(Math.min(250L, left)); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return false; }
        }
    }
}
