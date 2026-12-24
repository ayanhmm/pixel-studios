package pixelstudios.util;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * (2026-12-24, owner) A tool (ffmpeg, a model install…) that runs past its usual time is not cut off: it is listed here,
 * the page shows a pop-up, and the person chooses: keep waiting (asked again after another while) or stop it. With
 * nobody to answer, the tool simply keeps running, as it did before the limit existed.
 *
 * Kept apart from the request routes on purpose: a stuck tool may be holding the studio's lock, and the pop-up must
 * still reach the page and be answered, so reading and answering this list never takes that lock.
 */
public final class SlowTools {
    private SlowTools() {}

    private record Open(String id, String tool, long limit, long started, java.util.concurrent.atomic.AtomicInteger answered) {}   // 0 none, 1 keep, 2 stop

    private static final Map<String, Open> OPEN = new ConcurrentHashMap<>();

    /** A tool past its limit starts asking. Answers its id; {@code started} is when the tool began (milliseconds). */
    static String open(String tool, long limit, long started) {
        String id = "st-" + Util.hex(6);
        OPEN.put(id, new Open(id, tool, limit, started, new java.util.concurrent.atomic.AtomicInteger()));
        return id;
    }

    /** "keep", "stop", or null while nobody has answered. */
    static String answered(String id) {
        Open o = OPEN.get(id);
        if (o == null) return null;
        return switch (o.answered.get()) { case 1 -> "keep"; case 2 -> "stop"; default -> null; };
    }

    /** The tool ended, or its question was answered: nothing left to ask about. */
    static void close(String id) { OPEN.remove(id); }

    /** What the page shows: each waiting tool, how long it has run and what its usual limit is (both in seconds). */
    public static List<Map<String, Object>> pending() {
        long now = System.currentTimeMillis();
        List<Map<String, Object>> out = new ArrayList<>();
        for (Open o : OPEN.values())
            out.add(Util.obj("id", o.id, "tool", o.tool, "seconds", (now - o.started) / 1000, "limit", o.limit));
        out.sort((a, b) -> String.valueOf(a.get("id")).compareTo(String.valueOf(b.get("id"))));
        return out;
    }

    /** The person's answer, "keep" or "stop". False when there's no such question (the tool ended meanwhile) or another word. */
    public static boolean answer(String id, String what) {
        Open o = OPEN.get(id);
        if (o == null || !(what.equals("keep") || what.equals("stop"))) return false;
        o.answered.set(what.equals("keep") ? 1 : 2);
        return true;
    }
}
