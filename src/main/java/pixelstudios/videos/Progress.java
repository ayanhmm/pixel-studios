package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * How a video's Compile (Build) is going, for the page's progress bar: {@code GET /reels/<rid>/progress} →
 * {state: idle | running | done | failed, percent, now, steps: [{label, state: waiting | now | done | left out, detail}],
 * started, finished?, error?, warning?}. Kept in memory only (the last one per video), and answered outside the studio's lock,
 * because a build holds that lock while it runs.
 */
public final class Progress {
    private Progress() {}

    private static final Map<String, Map<String, Object>> NOW = new ConcurrentHashMap<>();

    /** A build begins: its steps, in order (label, and "left out" for scenes that won't be in it). */
    static void start(String rid, List<Map<String, Object>> steps) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put(Keys.STATE, "running");
        p.put(Keys.PERCENT, 0L);
        p.put(Keys.NOW, "Starting…");
        p.put(Keys.STEPS, steps);
        p.put(VideoKeys.STARTED, Util.stamp());
        p.put(VideoKeys.MOVED_MS, System.currentTimeMillis());
        NOW.put(rid, p);
    }

    static Map<String, Object> step(String label, String state, String detail) {
        Map<String, Object> s = new LinkedHashMap<>();
        s.put(Keys.LABEL, label);
        s.put(Keys.STATE, state);
        if (detail != null) s.put(Keys.DETAIL, detail);
        return s;
    }

    /** Step i is under way (the ones before it done), with what's happening and the build's percent. */
    static synchronized void at(String rid, int i, String now, double percent) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return;
        List<Map<String, Object>> steps = Util.maps(p.get(Keys.STEPS));
        for (int k = 0; k < steps.size(); k++) {
            String st = Util.str(steps.get(k), Keys.STATE);
            if (st.equals("left out")) continue;
            steps.get(k).put(Keys.STATE, k < i ? "done" : k == i ? "now" : "waiting");
        }
        long pc = Math.max(Util.num(p, Keys.PERCENT) > 0 ? (long) Util.num(p, Keys.PERCENT) : 0L, Math.min(99L, Math.round(percent)));
        if (!now.equals(Util.str(p, Keys.NOW)) || pc != (long) Util.num(p, Keys.PERCENT)) p.put(VideoKeys.MOVED_MS, System.currentTimeMillis());   // it's getting somewhere
        p.put(Keys.NOW, now);
        p.put(Keys.PERCENT, pc);
    }

    static synchronized void finish(String rid, String error) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return;
        for (Map<String, Object> s : Util.maps(p.get(Keys.STEPS)))
            if (!Util.str(s, Keys.STATE).equals("left out")) s.put(Keys.STATE, error == null ? "done" : Util.str(s, Keys.STATE).equals("done") ? "done" : Util.str(s, Keys.STATE).equals("now") ? "failed" : "waiting");
        p.put(Keys.STATE, error == null ? "done" : "failed");
        p.put(Keys.PERCENT, error == null ? 100L : p.get(Keys.PERCENT));
        p.put(Keys.NOW, error == null ? "Done" : "Stopped: " + error);
        if (error != null) p.put(Keys.ERROR, error); else p.remove(VideoKeys.STUCK);
        p.put(Keys.FINISHED, Util.stamp());
    }
    /** A failed build was stopped as stuck (the Compiling page says so). */
    static synchronized void markStuck(String rid) { Map<String, Object> p = NOW.get(rid); if (p != null && "failed".equals(p.get(Keys.STATE))) p.put(VideoKeys.STUCK, true); }

    /** A page getting a video ready says so every few seconds (2026-12-01); after this long without a word its job is
     *  stalled (the page was closed, reloaded or stopped): the Compiling page and the editor offer Resume or Cancel. */
    static final long STALL_MS = Long.parseLong(System.getenv().getOrDefault(VideoKeys.PIXEL_STUDIOS_STALL_MS, "60000"));   // tests: shorter

    /** Getting ready to build (the page makes the missing or changed voices and scenes first): what it's doing. run: the
     *  Compile it belongs to (each press of Compile has its own), so a run that was cancelled can't come back; false then. */
    public static synchronized boolean preparing(String rid, String now, double percent, List<Object> steps, String run) {
        Map<String, Object> was = NOW.get(rid);
        if (was != null && !run.isEmpty() && run.equals(Util.str(was, VideoKeys.CANCELLED_RUN))) return false;
        Map<String, Object> p = new LinkedHashMap<>();
        p.put(Keys.STATE, "preparing");
        p.put(VideoKeys.RUN, run);
        p.put(VideoKeys.BEAT_MS, System.currentTimeMillis());
        p.put(Keys.PERCENT, Math.max(0, Math.min(99, Math.round(percent))));
        p.put(Keys.NOW, now);
        List<Map<String, Object>> ss = new ArrayList<>();
        for (Object o : steps) if (o instanceof Map<?, ?> m) ss.add(step(Util.str(Util.map(m), Keys.LABEL), Util.str(Util.map(m), Keys.STATE), Util.str(Util.map(m), Keys.DETAIL)));
        p.put(Keys.STEPS, ss);
        boolean same = was != null && "preparing".equals(was.get(Keys.STATE)) && run.equals(Util.str(was, VideoKeys.RUN));
        p.put(VideoKeys.STARTED, same && Util.truthy(was, VideoKeys.STARTED) ? was.get(VideoKeys.STARTED) : Util.stamp());
        boolean moved = !same || !now.equals(Util.str(was, Keys.NOW)) || Util.num(was, Keys.PERCENT) != Util.num(p, Keys.PERCENT) || !String.valueOf(ss).equals(String.valueOf(was.get(Keys.STEPS)));
        p.put(VideoKeys.MOVED_MS, moved ? System.currentTimeMillis() : (long) Util.num(was, VideoKeys.MOVED_MS));   // a word that says the same as the last isn't progress
        NOW.put(rid, p);
        return true;
    }
    /** Whether another run has this video now (code review 2026-12-02 #17): it's in the build queue or building, or another
     *  page getting it ready is still there (a stalled one may be taken over by Resume). */
    public static synchronized boolean takenByOther(String rid, String run) {
        Map<String, Object> was = NOW.get(rid);
        if (was == null || run.equals(Util.str(was, VideoKeys.RUN))) return false;
        if (List.of("queued", "running").contains(Util.str(was, Keys.STATE))) return true;
        return "preparing".equals(was.get(Keys.STATE)) && System.currentTimeMillis() - (long) Util.num(was, VideoKeys.BEAT_MS) <= STALL_MS;
    }
    /** The page that's getting it ready is still there (its heartbeat): false when that run isn't the one getting ready. */
    public static synchronized boolean beat(String rid, String run) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null || !"preparing".equals(p.get(Keys.STATE)) || !Util.str(p, VideoKeys.RUN).equals(run)) return false;
        p.put(VideoKeys.BEAT_MS, System.currentTimeMillis());
        return true;
    }
    /** That run was cancelled (from any page, or the Compiling page). */
    static synchronized boolean wasCancelled(String rid, String run) { return run.equals(Util.str(NOW.get(rid), VideoKeys.CANCELLED_RUN)) && List.of("cancelled", "failed").contains(Util.str(NOW.get(rid), Keys.STATE)); }

    // ---- Stuck compiles fail by themselves (2026-12-01): checked every few seconds by Builds' watcher. Each limit can be
    // set shorter for tests.
    /** Getting ready: its page still says it's there, but nothing has moved (no step, words or percent) for this long. */
    static final long PREP_STUCK_MS = Long.parseLong(System.getenv().getOrDefault(VideoKeys.PIXEL_STUDIOS_PREP_STUCK_MS, String.valueOf(15 * 60_000)));
    /** Stalled (its page went away) and nobody resumed it for this long. */
    static final long STALLED_FAIL_MS = Long.parseLong(System.getenv().getOrDefault(VideoKeys.PIXEL_STUDIOS_STALLED_FAIL_MS, String.valueOf(15 * 60_000)));
    /** Building: ffmpeg made nothing (no step, words or percent) for this long. */
    static final long BUILD_STUCK_MS = Long.parseLong(System.getenv().getOrDefault(VideoKeys.PIXEL_STUDIOS_BUILD_STUCK_MS, String.valueOf(5 * 60_000)));

    static String mins(long ms) { return ms >= 60_000 ? (ms / 60_000) + " min" : (ms / 1000) + " s"; }

    /** The ones getting ready that are stuck or were left stalled too long: failed now, with why (its run can't come back). */
    static synchronized void watch() {
        long t = System.currentTimeMillis();
        for (var e : new ArrayList<>(NOW.entrySet())) {
            Map<String, Object> p = e.getValue();
            if (!"preparing".equals(p.get(Keys.STATE)) || Util.num(p, VideoKeys.BEAT_MS) <= 0) continue;
            long quiet = t - (long) Util.num(p, VideoKeys.BEAT_MS), still = t - (long) Util.num(p, VideoKeys.MOVED_MS);
            String at = Util.str(p, Keys.NOW).replaceAll("…$", "");
            if (quiet > STALL_MS && quiet > STALLED_FAIL_MS)
                stuck(e.getKey(), "Stuck: the page getting it ready was closed or reloaded at “" + at + "”, and nobody resumed it for " + mins(quiet) + ". Compile again to retry (the scenes and voices made so far are kept).");
            else if (quiet <= STALL_MS && Util.num(p, VideoKeys.MOVED_MS) > 0 && still > PREP_STUCK_MS)
                stuck(e.getKey(), "Stuck: no progress for " + mins(still) + " at “" + at + "”. Compile again to retry (the scenes and voices made so far are kept); if it sticks at the same step again, that step is the problem.");
        }
    }
    /** A compile that's stuck: failed, marked stuck, and its run stopped (the page stops at its next word). */
    static synchronized void stuck(String rid, String why) {
        Map<String, Object> p = NOW.get(rid);
        if (p != null && Util.truthy(p, VideoKeys.RUN)) p.put(VideoKeys.CANCELLED_RUN, p.get(VideoKeys.RUN));
        failed(rid, why, new ArrayList<>());
        NOW.get(rid).put(VideoKeys.STUCK, true);
    }
    /** When a build last got somewhere (0: not building). */
    static synchronized long movedMs(String rid) { Map<String, Object> p = NOW.get(rid); return p != null && "running".equals(p.get(Keys.STATE)) ? (long) Util.num(p, VideoKeys.MOVED_MS) : 0; }
    /** The videos getting ready to build. */
    static synchronized List<String> preparingIds() {
        List<String> out = new ArrayList<>();
        for (var e : NOW.entrySet()) if ("preparing".equals(e.getValue().get(Keys.STATE))) out.add(e.getKey());
        return out;
    }

    /** Waiting in the build queue: its place in line. */
    static synchronized void queued(String rid, int position) { queued(rid, position, 0); }

    /** The same, with its voices still waiting in their lines (2027-01-01): the videos after it compile first. */
    static synchronized void queued(String rid, int position, int voices) {
        Map<String, Object> p = new LinkedHashMap<>();
        p.put(Keys.STATE, "queued");
        p.put(Keys.PERCENT, 0L);
        p.put(Keys.POSITION, (long) position);
        p.put(Keys.NOW, voices > 0 ? "Waiting for " + voices + (voices == 1 ? " voice" : " voices") + " (other videos compile first)"
                : position <= 1 ? "Waiting in the build queue: next" : "Waiting in the build queue: " + ordinal(position) + " in line");
        if (voices > 0) p.put("voices_waiting", (long) voices);
        p.put(Keys.STEPS, new ArrayList<Object>());
        p.put(VideoKeys.STARTED, Util.stamp());
        NOW.put(rid, p);
    }
    static String ordinal(int n) { return n + (n % 100 >= 11 && n % 100 <= 13 ? "th" : switch (n % 10) { case 1 -> "st"; case 2 -> "nd"; case 3 -> "rd"; default -> "th"; }); }

    /** The page's getting-ready stopped with an error: the steps it showed are kept (the one under way marked failed), so
     *  the Compiling page can say where it stopped. */
    public static synchronized void failed(String rid, String error, List<Object> steps) {
        Map<String, Object> p = NOW.computeIfAbsent(rid, k -> new LinkedHashMap<>());
        if (Util.truthy(p, VideoKeys.STUCK) && "failed".equals(p.get(Keys.STATE))) return;   // already failed as stuck: that says why
        List<Object> ss = new ArrayList<>();
        for (Map<String, Object> s : Util.maps(steps.isEmpty() ? p.getOrDefault(Keys.STEPS, new ArrayList<Object>()) : steps)) ss.add(new LinkedHashMap<>(s));
        boolean marked = false;
        for (Object o : ss) if (Util.str(Util.map(o), Keys.STATE).equals("failed")) marked = true;
        if (!marked) for (Object o : ss) if (Util.str(Util.map(o), Keys.STATE).equals("now")) { Util.map(o).put(Keys.STATE, "failed"); marked = true; }
        p.put(Keys.STEPS, ss);
        p.put(Keys.STATE, "failed");
        p.put(Keys.NOW, "Stopped: " + error);
        p.put(Keys.ERROR, error);
        p.put(Keys.FINISHED, Util.stamp());
        p.putIfAbsent(VideoKeys.STARTED, Util.stamp());
        p.remove(VideoKeys.STUCK);
    }

    /** Every compile that stopped with an error (since the studio started), newest first: {video, title, at, error, step}. */
    static synchronized List<Object> failures() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (var e : NOW.entrySet()) {
            Map<String, Object> p = e.getValue();
            if (!"failed".equals(Util.str(p, Keys.STATE))) continue;
            Map<String, Object> reel = Store.REELS.get(e.getKey());
            String step = "";
            for (Map<String, Object> s : Util.maps(p.get(Keys.STEPS))) if (Util.str(s, Keys.STATE).equals("failed")) step = Util.str(s, Keys.LABEL);
            out.add(Util.obj(Keys.VIDEO, e.getKey(), Keys.TITLE, reel == null ? "(deleted)" : Util.str(reel, Keys.TITLE), Keys.PROJECT, reel == null ? "" : Util.str(reel, Keys.PROJECT),
                    Keys.AT, Util.str(p, Keys.FINISHED), Keys.ERROR, Util.str(p, Keys.ERROR), VideoKeys.STEP, step, Keys.STEPS, p.get(Keys.STEPS), VideoKeys.STUCK, Util.truthy(p, VideoKeys.STUCK)));
        }
        out.sort((a, b) -> Util.str(b, Keys.AT).compareTo(Util.str(a, Keys.AT)));
        return new ArrayList<>(out);
    }

    /** Forget a failure (the Compiling page's ✕). */
    public static synchronized void forget(String rid) { if ("failed".equals(Util.str(NOW.get(rid), Keys.STATE))) NOW.remove(rid); }

    /** Cancelled (taken out of line, or stopped while building): the old video stays. */
    public static synchronized void cancel(String rid) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) { p = new LinkedHashMap<>(); p.put(Keys.STEPS, new ArrayList<Object>()); NOW.put(rid, p); }
        if (Util.truthy(p, VideoKeys.RUN)) p.put(VideoKeys.CANCELLED_RUN, p.get(VideoKeys.RUN));   // that run's page stops at its next word, and can't start it again
        for (Map<String, Object> s : Util.maps(p.get(Keys.STEPS))) if (Util.str(s, Keys.STATE).equals("now")) s.put(Keys.STATE, "waiting");
        p.put(Keys.STATE, "cancelled");
        p.put(Keys.NOW, "Cancelled: the video is as it was before");
        p.put(Keys.FINISHED, Util.stamp());
    }

    /** What a finished build should be warned about (made without its watermarks). */
    static synchronized void warn(String rid, String text) {
        Map<String, Object> p = NOW.get(rid);
        if (p != null) p.put(Keys.WARNING, text);
    }

    /** A note on a finished build (built, but edited meanwhile). */
    static synchronized void note(String rid, String text) {
        Map<String, Object> p = NOW.get(rid);
        if (p != null) { p.put(Keys.NOW, text); p.put(Keys.STALE, true); }
    }

    /** A copy, safe to send. */
    public static synchronized Map<String, Object> get(String rid) {
        Map<String, Object> p = NOW.get(rid);
        if (p == null) return Util.obj(Keys.STATE, "idle");
        Map<String, Object> out = new LinkedHashMap<>(p);
        List<Object> steps = new ArrayList<>();
        for (Map<String, Object> s : Util.maps(p.get(Keys.STEPS))) steps.add(new LinkedHashMap<>(s));
        out.put(Keys.STEPS, steps);
        long quiet = System.currentTimeMillis() - (long) Util.num(p, VideoKeys.BEAT_MS);
        if ("preparing".equals(p.get(Keys.STATE)) && Util.num(p, VideoKeys.BEAT_MS) > 0 && quiet > STALL_MS) {   // nobody is getting it ready any more
            out.put(Keys.STATE, "stalled");
            out.put(Keys.WAS, Util.str(p, Keys.NOW));
            out.put(Keys.NOW, "Stalled " + (quiet / 60_000 >= 1 ? (quiet / 60_000) + " min" : (quiet / 1000) + " s") + " ago at “" + Util.str(p, Keys.NOW).replaceAll("…$", "") + "”: the page that pressed Compile was closed or reloaded. Resume it (what's made is kept) or cancel it.");
        }
        out.remove(VideoKeys.BEAT_MS); out.remove(VideoKeys.CANCELLED_RUN); out.remove(VideoKeys.MOVED_MS);
        return out;
    }
}
