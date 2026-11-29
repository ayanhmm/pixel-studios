package pixelstudios;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How a video's Compile (Build) is going, for the page's progress bar: {@code GET /reels/<rid>/progress} →
 * {state: idle | running | done | failed, percent, now, steps: [{label, state: waiting | now | done | left out, detail}],
 * started, finished?, error?}. Kept in memory only (the last one per video), and answered outside the studio's lock,
 * because a build holds that lock while it runs.
 */
final class Progress {
    private Progress() {}

    private static final Map<String, Map<String, Object>> NOW = new ConcurrentHashMap<>();

    /** A build begins: its steps, in order (label, and "left out" for scenes that won't be in it). */
    static void start(String rid, List<Map<String, Object>> steps) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("state", "running");
        p.put("percent", 0L);
        p.put("now", "Starting…");
        p.put("steps", steps);
        p.put("started", U.stamp());
        NOW.put(rid, p);
    }

    static Map<String, Object> step(String label, String state, String detail) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put("label", label);
        s.put("state", state);
        if (detail != null) s.put("detail", detail);
        return s;
    }

    /** Step i is under way (the ones before it done), with what's happening and the build's percent. */
    static synchronized void at(String rid, int i, String now, double percent) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return;
        List<Map<String, Object>> steps = U.maps(p.get("steps"));
        for (int k = 0; k < steps.size(); k++) {
            String st = U.str(steps.get(k), "state");
            if (st.equals("left out")) continue;
            steps.get(k).put("state", k < i ? "done" : k == i ? "now" : "waiting");
        }
        p.put("now", now);
        p.put("percent", Math.max(U.num(p, "percent") > 0 ? (long) U.num(p, "percent") : 0L, Math.min(99L, Math.round(percent))));
    }

    static synchronized void finish(String rid, String error) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return;
        for (Map<String, Object> s : U.maps(p.get("steps")))
            if (!U.str(s, "state").equals("left out")) s.put("state", error == null ? "done" : U.str(s, "state").equals("done") ? "done" : U.str(s, "state").equals("now") ? "failed" : "waiting");
        p.put("state", error == null ? "done" : "failed");
        p.put("percent", error == null ? 100L : p.get("percent"));
        p.put("now", error == null ? "Done" : "Stopped: " + error);
        if (error != null) p.put("error", error);
        p.put("finished", U.stamp());
    }

    /** Getting ready to build (the page makes the missing or changed voices and scenes first): what it's doing. */
    static synchronized void preparing(String rid, String now, double percent, List<Object> steps) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("state", "preparing");
        p.put("percent", Math.max(0, Math.min(99, Math.round(percent))));
        p.put("now", now);
        List<Map<String, Object>> ss = new ArrayList<>();
        for (Object o : steps) if (o instanceof Map<?, ?> m) ss.add(step(U.str(U.map(m), "label"), U.str(U.map(m), "state"), U.str(U.map(m), "detail")));
        p.put("steps", ss);
        p.put("started", U.stamp());
        NOW.put(rid, p);
    }
    /** The videos getting ready to build. */
    static synchronized List<String> preparingIds() {
        List<String> out = new ArrayList<>();
        for (var e : NOW.entrySet()) if ("preparing".equals(e.getValue().get("state"))) out.add(e.getKey());
        return out;
    }

    /** Waiting in the build queue: its place in line. */
    static synchronized void queued(String rid, int position) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put("state", "queued");
        p.put("percent", 0L);
        p.put("position", (long) position);
        p.put("now", position <= 1 ? "Waiting in the build queue: next" : "Waiting in the build queue: " + ordinal(position) + " in line");
        p.put("steps", new ArrayList<Object>());
        p.put("started", U.stamp());
        NOW.put(rid, p);
    }
    static String ordinal(int n) { return n + (n % 100 >= 11 && n % 100 <= 13 ? "th" : switch (n % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; }); }

    /** Cancelled (taken out of line, or stopped while building): the old video stays. */
    /** The page's getting-ready stopped with an error: the steps it showed are kept (the one under way marked failed), so
     *  the Compiling page can say where it stopped. */
    static synchronized void failed(String rid, String error, List<Object> steps) {
        Map<String, Object> p = NOW.computeIfAbsent(rid, k -> new LinkedHashMap<>());
        List<Object> ss = new ArrayList<>();
        for (Map<String, Object> s : U.maps(steps.isEmpty() ? p.getOrDefault("steps", new ArrayList<Object>()) : steps)) ss.add(new LinkedHashMap<>(s));
        boolean marked = false;
        for (Object o : ss) if (U.str(U.map(o), "state").equals("failed")) marked = true;
        if (!marked) for (Object o : ss) if (U.str(U.map(o), "state").equals("now")) { U.map(o).put("state", "failed"); marked = true; }
        p.put("steps", ss);
        p.put("state", "failed");
        p.put("now", "Stopped: " + error);
        p.put("error", error);
        p.put("finished", U.stamp());
        p.putIfAbsent("started", U.stamp());
    }

    /** Every compile that stopped with an error (since the studio started), newest first: {video, title, at, error, step}. */
    static synchronized List<Object> failures() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (var e : NOW.entrySet()) {
            Map<String, Object> p = e.getValue();
            if (!"failed".equals(U.str(p, "state"))) continue;
            Map<String, Object> reel = Store.REELS.get(e.getKey());
            String step = "";
            for (Map<String, Object> s : U.maps(p.get("steps"))) if (U.str(s, "state").equals("failed")) step = U.str(s, "label");
            out.add(U.obj("video", e.getKey(), "title", reel == null ? "(deleted)" : U.str(reel, "title"), "project", reel == null ? "" : U.str(reel, "project"),
                    "at", U.str(p, "finished"), "error", U.str(p, "error"), "step", step, "steps", p.get("steps")));
        }
        out.sort((a, b) -> U.str(b, "at").compareTo(U.str(a, "at")));
        return new ArrayList<>(out);
    }

    /** Forget a failure (the Compiling page's ✕). */
    static synchronized void forget(String rid) { if ("failed".equals(U.str(NOW.get(rid), "state"))) NOW.remove(rid); }

    static synchronized void cancel(String rid) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) { p = new LinkedHashMap<>(); p.put("steps", new ArrayList<Object>()); NOW.put(rid, p); }
        for (Map<String, Object> s : U.maps(p.get("steps"))) if (U.str(s, "state").equals("now")) s.put("state", "waiting");
        p.put("state", "cancelled");
        p.put("now", "Cancelled: the video is as it was before");
        p.put("finished", U.stamp());
    }

    /** A note on a finished build (built, but edited meanwhile). */
    static synchronized void note(String rid, String text) {
        Map<String, Object> p = NOW.get(rid);
        if (p != null) { p.put("now", text); p.put("stale", true); }
    }

    /** A copy, safe to send. */
    static synchronized Map<String, Object> get(String rid) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return U.obj("state", "idle");
        Map<String, Object> out = new LinkedHashMap<>(p);
        List<Object> steps = new ArrayList<>();
        for (Map<String, Object> s : U.maps(p.get("steps"))) steps.add(new LinkedHashMap<>(s));
        out.put("steps", steps);
        return out;
    }
}
