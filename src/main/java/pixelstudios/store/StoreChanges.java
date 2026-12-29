package pixelstudios.store;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/** The change counter and autosave. */
public final class StoreChanges {
    // ------------------------------------------------------------ files
    // ------------------------------------------------------------ change counter (for GET /api/outline?since=)
    /** Starts at the start time, so a page that saw an earlier run always gets everything again. */
    public static final long START = System.currentTimeMillis() * 100;
    private static final AtomicLong REV = new AtomicLong(START);

    /** The number of the latest change. */
    public static long rev() { return REV.get(); }

    /** Counts a change, so pages ask again. */
    public static long bump() { return REV.incrementAndGet(); }
    private static final Map<String, Long> TOUCHED = new HashMap<>();   // "reel:<folder>" -> rev of its last change
    private static volatile long globalRev = START;                      // last change to projects, sites, accounts or settings

    /** Note a change to this file: reels are tracked one by one, ideas are always sent whole, the rest means "send everything". */
    public static void touch(Path p) {
        synchronized (Store.LOCK) {
            long rev = REV.incrementAndGet();
            String rel = Store.udRel(p);
            rel = Layout.oldRel(rel);   // compared in the old layout's names
            if (rel.startsWith("reels/")) {
                String[] bits = rel.split("/");
                if (bits.length > 1) TOUCHED.put("reel:" + bits[1], rev);
            } else if (!rel.startsWith("ideas/") && !rel.startsWith("images/ideas/") && !rel.startsWith("versions/")) {
                globalRev = rev;
            }
        }
        ChangedItems.note(p);   // the search's to-do list (2026-12-29)
    }
    public static void touchReel(Map<String, Object> reel) {
        synchronized (Store.LOCK) { TOUCHED.put("reel:" + Util.str(reel, Keys.FOLDER), REV.incrementAndGet()); }
    }
    public static long reelRev(Map<String, Object> reel) {
        synchronized (Store.LOCK) { return TOUCHED.getOrDefault("reel:" + Util.str(reel, Keys.FOLDER), START); }
    }
    public static long globalRev() { return globalRev; }

    // ------------------------------------------------------------ saving now, or on Save / autosave
    /** True while handling a page edit that should wait for Save (header X-Defer: 1). */
    static final ThreadLocal<Boolean> DEFER = ThreadLocal.withInitial(() -> false);

    /** Whether this thread's saves wait for Save from now on. */
    public static void defer(boolean wait) { DEFER.set(wait); }
    record Pending(boolean json, Object body, long since) {}
    static final Map<Path, Pending> PENDING = new LinkedHashMap<>();   // guarded by LOCK
    /** What each file last held (body without stamps), so unchanged writes are skipped without reading the file back. */
    static final Map<Path, String> LAST = new HashMap<>();
    private static volatile String savedAt = "";

    public static int unsaved() { synchronized (Store.LOCK) { return PENDING.size(); } }
    public static String savedAt() { return savedAt; }

    /** Write every file that is waiting. Returns how many were written. */
    public static int flush() {
        synchronized (Store.LOCK) {
            if (PENDING.isEmpty()) return 0;
            int n = 0;
            for (var e : new ArrayList<>(PENDING.entrySet())) {
                try {
                    Pending pd = e.getValue();
                    if (pd.json()) StoreFiles.writeJsonNow(e.getKey(), Util.map(pd.body()), false);
                    else StoreFiles.writeTextNow(e.getKey(), (String) pd.body());
                    PENDING.remove(e.getKey());
                    n++;
                } catch (RuntimeException | IOException ex) {
                    Log.warn("Couldn't save " + e.getKey() + ": " + ex.getMessage());   // stays waiting; tried again next save
                }
            }
            savedAt = Util.stamp();
            REV.incrementAndGet();
            return n;
        }
    }

    /** Autosave: every second, save if the oldest waiting change is older than settings.autosave seconds (0 = off). */
    public static void startAutosave() {
        Util.daemon(() -> {
            while (true) {
                Util.sleep(1);
                long oldest;
                synchronized (Store.LOCK) { oldest = PENDING.values().stream().mapToLong(Pending::since).min().orElse(0); }
                if (oldest == 0) continue;
                long every = autosaveSeconds();
                if (every > 0 && System.currentTimeMillis() - oldest >= every * 1000) flush();
            }
        });
    }
    public static long autosaveSeconds() { return StudioSettings.load().autosaveSeconds(); }
}
