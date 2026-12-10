package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The build queue: pressing Compile (POST /reels/&lt;id&gt;/build) only puts the video in line, and one builder in the
 * background builds the videos one at a time, in the order asked, <b>outside the studio's lock</b>, so the studio keeps
 * working while it builds.
 *
 * <p>The line is a folder, one small file per video: {@code user-data/work/builds/queued/<video id>.json}
 * ({video, title, requested, requested_ms}). The builder takes the oldest, <b>moves</b> its file to {@code building/},
 * builds, and deletes the file only when the build has finished (done, failed or cancelled), so a build the studio was
 * stopped in the middle of is found on the next start and put back first in line. A video is in line once at most
 * (its file is named after it).
 *
 * <p>A build: what it needs is copied under the lock (a moment); ffmpeg makes the files beside the old ones
 * ({@code final.building.mp4}…) without the lock (minutes); then, under the lock again, they take the old ones' place.
 * The old video stays until then, and stays when the build fails or is cancelled. A video edited while it built is still
 * given the new build, marked out of date; a video deleted meanwhile has the new files thrown away.
 *
 * <p>(2026-12-03, Ayan) One scene made on this Mac (its ▶, an agent's POST …/clips/&lt;cid&gt;/render, or Compile's
 * "making scenes") waits its turn in the same line: a job {@code <video id>--<clip id>.json} with {@code kind: "scene"},
 * so a scene is never rendered while a video builds (two heavy jobs at once on an 8 GB Mac). Waiting scenes go ahead
 * of waiting videos (2026-12-03, Ayan: they're short and someone is waiting on them); the job under way is never stopped. The request waits for the
 * builder to hand it the turn, renders, and gives the turn back; the line shows it ("making a scene") meanwhile. Its
 * file is only a place in line: a scene job left by a stopped studio is dropped on start (no one is waiting for it).
 */
final class Builds {
    private Builds() {}

    static Path dir() { return Layout.dir("builds"); }
    static Path queued() { return dir().resolve("queued"); }
    static Path building() { return dir().resolve("building"); }

    static volatile String current = "";
    static volatile boolean cancelled;
    /** Why the build under way was stopped as stuck (2026-12-01), or null. */
    static volatile String stuck;
    static volatile Thread builder;
    static volatile Process process;
    static final Object WAKE = new Object();
    /** Whether the job under way is a scene (2026-12-03): it can't be stopped midway. */
    static volatile boolean currentScene;

    /** A scene waiting for, or holding, its turn: the builder opens go, the request opens done when it has finished. */
    static final class Turn {
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1), done = new java.util.concurrent.CountDownLatch(1);
    }
    static final Map<String, Turn> TURNS = new java.util.concurrent.ConcurrentHashMap<>();

    /** The line's name for one scene's job. */
    static String sceneKey(String rid, String cid) { return rid + "--" + cid; }
    /** (2026-12-08, Ayan: "cancel build" on a clip) scenes whose making was stopped while it ran: the renderer's request is broken off. */
    private static final java.util.Set<String> STOP_SCENE = java.util.concurrent.ConcurrentHashMap.newKeySet();
    static boolean sceneStopped(String rid, String cid) { return STOP_SCENE.contains(sceneKey(rid, cid)); }

    // ------------------------------------------------------------ asking for a build (under the lock)

    /** Why this video can't be built now, or null (a scene still being made; no ready scene). */
    static String check(Map<String, Object> reel) {
        List<String> busy = new ArrayList<>();
        List<Map<String, Object>> clips = U.maps(reel.get("clips"));
        int ready = 0;
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            if (U.truthy(U.map(c.get("edit")), "skip")) continue;
            if (U.truthy(c, "rendering")) busy.add("scene " + (i + 1) + " (being rendered)");
            else if (U.str(c, "status").equals("processing")) busy.add("scene " + (i + 1) + " (its video is being read)");
            else if (U.str(c, "status").equals("ready") && U.truthy(c, "original")) ready++;
        }
        if (!busy.isEmpty()) return "Not built: " + String.join(", ", busy) + " isn't ready yet, so it would be left out. Build again in a moment.";
        if (ready == 0) return "No ready clips to build (or every clip is left out).";
        // (2026-12-01) a scene whose voice recording is gone (in Recently deleted, or its file missing) would be built silent
        List<String> mute = new ArrayList<>(), mutePieces = new ArrayList<>();
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i), v = U.map(c.get("voice"));
            if (v.isEmpty() || U.truthy(U.map(c.get("edit")), "skip") || !U.str(c, "status").equals("ready")) continue;
            Map<String, Object> a = Store.AUDIO.get(U.str(v, "audio"));
            // (2026-12-08) or one of its voice pieces after the first: named, since making the scene's voice again doesn't bring
            // it back (code review 2026-12-08 #22)
            int k = 1;
            for (Map<String, Object> pc : U.maps(c.get("voice_more"))) { k++; Map<String, Object> pa = Store.AUDIO.get(U.str(pc, "audio")); if (pa == null || !java.nio.file.Files.isRegularFile(Config.UD.resolve(U.str(pa, "file")))) mutePieces.add("voice " + k + " of scene " + (i + 1)); }
            if (a == null || !java.nio.file.Files.isRegularFile(Config.UD.resolve(U.str(a, "file")))) mute.add("scene " + (i + 1));
        }
        List<String> gone = new ArrayList<>();   // a ready scene whose video file is gone
        for (int i = 0; i < clips.size(); i++) { Map<String, Object> c = clips.get(i);
            if (!U.truthy(U.map(c.get("edit")), "skip") && U.str(c, "status").equals("ready") && U.truthy(c, "original") && !java.nio.file.Files.isRegularFile(Config.UD.resolve(U.str(c, "original")))) gone.add("scene " + (i + 1)); }
        if (!gone.isEmpty()) return "Not built: the video file of " + String.join(", ", gone) + " is missing. Compile makes a scene from a template again; for one made on a site, add its video again (📎).";
        if (!mute.isEmpty()) return "Not built: the voice recording for " + String.join(", ", mute) + " is missing (moved to Recently deleted, or its file is gone), so it would be silent. Make its voice again (its Voice tab → 🎙 Make it again, or tick Needs remake and Compile), then build again.";
        if (!mutePieces.isEmpty()) return "Not built: the audio of " + String.join(", ", mutePieces) + " is missing (moved to Recently deleted, or its file is gone), so it would be silent. In that scene's Voice tab, give that piece another audio (pick one, or ✎ make, upload or record it) or take it off, then build again.";
        return null;
    }

    /** POST /reels/&lt;id&gt;/build: checked now (a refusal is said at once), then put in line. */
    static Api.Resp request(Map<String, Object> reel) { return request(reel, ""); }
    /** run: the page's Compile run (2026-12-01): one cancelled while it was getting ready can't join the line after. */
    static Api.Resp request(Map<String, Object> reel, String run) {
        String rid = U.str(reel, "id");
        if (!run.isEmpty() && Progress.wasCancelled(rid, run)) return Api.Resp.err(409, "Cancelled while getting ready: it isn't compiled.");
        String bad = check(reel);
        if (bad != null) {
            Progress.start(rid, BuildPlan.stepsFor(reel, null));
            Progress.finish(rid, bad);
            return Api.Resp.err(bad.startsWith("Not built") ? 409 : 400, bad);
        }
        boolean already;
        synchronized (Builds.class) {
            already = Files.exists(queued().resolve(rid + ".json"));   // building now: it's built again after (it may have changed)
            if (!already) {
                long now = System.currentTimeMillis();
                BuildPlan.writeJob(queued().resolve(rid + ".json"), U.obj("video", rid, "title", U.str(reel, "title"), "requested", U.stamp(), "requested_ms", now));
            }
        }
        positions();
        synchronized (WAKE) { WAKE.notifyAll(); }
        Map<String, Object> out = U.obj("queued", true, "already", already, "position", (long) position(rid), "building", current.equals(rid));
        return Api.Resp.ok(out);
    }

    // ------------------------------------------------------------ the line

    /** The jobs in line, oldest first: the one building, then the waiting ones. */
    static List<Map<String, Object>> jobs() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String rid : Progress.preparingIds()) {   // getting ready: its voices and scenes being made first (by the page)
            Map<String, Object> p = Progress.get(rid), r = Store.REELS.get(rid);   // preparing, or stalled (its page went away)
            out.add(U.obj("video", rid, "title", r == null ? rid : U.str(r, "title"), "requested", p.get("started"), "requested_ms", 0L, "state", U.str(p, "state"), "percent", p.get("percent"), "now", p.get("now")));
        }
        synchronized (Builds.class) {
            for (Path d : List.of(building(), queued())) {
                List<Map<String, Object>> js = new ArrayList<>();
                for (Path f : BuildPlan.files(d)) { Map<String, Object> j = BuildPlan.readJob(f); if (j != null) { j.put("state", d.equals(building()) ? "building" : "queued"); js.add(j); } }
                js.sort(Builds::lineOrder);
                out.addAll(js);
            }
        }
        int n = 0;
        for (Map<String, Object> j : out) {
            if (j.get("state").equals("preparing") || j.get("state").equals("stalled")) continue;   // not in line yet
            j.put("position", (long) ++n);
            if ("scene".equals(j.get("kind"))) {   // a scene: its renderer says nothing while it works, so the time it should take is the guide
                if (j.get("state").equals("building")) {
                    long took = System.currentTimeMillis() - (long) U.num(j, "started_ms"), expect = Math.max(5_000, (long) U.num(j, "expect_ms"));
                    j.put("percent", Math.min(95L, 100 * took / expect));
                    j.put("now", "Making " + U.str(j, "scene") + " on this Mac (" + Progress.mins(took) + " so far, about " + Progress.mins(expect) + " in all)");
                }
                continue;
            }
            Map<String, Object> p = Progress.get(U.str(j, "video"));
            if (j.get("state").equals("building")) { j.put("percent", p.get("percent")); j.put("now", p.get("now")); }
        }
        return out;
    }

    /** The order of the line: scenes before videos (2026-12-03), then oldest first. */
    static int lineOrder(Map<String, Object> a, Map<String, Object> b) {
        int k = Boolean.compare(!"scene".equals(a.get("kind")), !"scene".equals(b.get("kind")));
        return k != 0 ? k : Long.compare((long) U.num(a, "requested_ms"), (long) U.num(b, "requested_ms"));
    }

    /** Its place in line (1 = building or next), or 0 when it isn't in line. */
    static int position(String rid) {
        for (Map<String, Object> j : jobs()) if (U.str(j, "video").equals(rid)) return (int) U.num(j, "position");
        return 0;
    }

    /** Each waiting video's progress says where it is in line. */
    static void positions() {
        for (Map<String, Object> j : jobs()) if (j.get("state").equals("queued") && !"scene".equals(j.get("kind")) && !current.equals(U.str(j, "video"))) Progress.queued(U.str(j, "video"), (int) U.num(j, "position"));
    }

    /** GET /builds → {jobs}; DELETE /builds/&lt;id&gt; cancels one (waiting: taken out of line; building: stopped, the old video kept). */
    static Api.Resp route(Api.Req q) {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("builds")) return null;
        if (p.size() == 1 && q.method().equals("GET")) return Api.Resp.ok(U.obj("jobs", new ArrayList<Object>(jobs()), "building", current, "failed", Progress.failures()));
        if (p.size() == 3 && p.get(1).equals("failed") && q.method().equals("DELETE")) { Progress.forget(p.get(2)); return Api.Resp.ok(U.obj("ok", true)); }   // forget a failure
        if (p.size() == 2 && q.method().equals("DELETE")) {
            String rid = p.get(1);
            boolean was;
            synchronized (Builds.class) {
                if (current.equals(rid) && currentScene) { STOP_SCENE.add(rid); return Api.Resp.ok(U.obj("ok", true, "was", "scene-making")); }   // (2026-12-08) stopped midway: nothing is saved
                was = U.deleteQuietly(queued().resolve(rid + ".json"));
                if (was && TURNS.containsKey(rid)) { positions(); return Api.Resp.ok(U.obj("ok", true, "was", "scene")); }   // its request sees it's gone
                if (current.equals(rid)) { cancelled = true; Process pr = process; if (pr != null) pr.destroy(); was = true; }   // (code review 2026-12-08 #48) building and queued again: both stop
            }
            if (!was && Progress.preparingIds().contains(rid)) { Progress.cancel(rid); return Api.Resp.ok(U.obj("ok", true, "was", "preparing")); }   // getting ready (or stalled): its page stops at its next word
            if (!was) return Api.Resp.err(404, "That video isn't in the build queue.");
            if (!current.equals(rid)) Progress.cancel(rid);
            positions();
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    /** Waits (outside the lock) until this video's build is no longer in line: POST …/build?wait=1. */
    static void waitFor(String rid, long maxMs) {
        long until = System.currentTimeMillis() + maxMs;
        while (System.currentTimeMillis() < until) {
            boolean in;
            synchronized (Builds.class) { in = current.equals(rid) || Files.exists(queued().resolve(rid + ".json")); }
            if (!in) return;
            try { Thread.sleep(150); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
        }
    }

    /** (2026-12-03) A scene made on this Mac waits its turn in the line (outside the lock): null when it's its turn
     *  (then {@link #sceneDone} must follow, whatever happens), else why not (taken out of line, waited too long, or
     *  this scene already waiting or being made). expectS: about how long it takes, for the line's progress bar. */
    static String sceneTurn(String rid, String cid, String title, String scene, double expectS, long maxMs) {
        String key = sceneKey(rid, cid);
        Path f = queued().resolve(key + ".json");
        Turn t = new Turn();
        synchronized (Builds.class) {
            if (TURNS.containsKey(key)) return "This scene is already waiting to be made, or being made: see Compiling.";
            BuildPlan.writeJob(f, U.obj("video", rid, "clip", cid, "kind", "scene", "title", title, "scene", scene, "requested", U.stamp(),
                    "requested_ms", System.currentTimeMillis(), "expect_ms", (long) (expectS * 1000)));
            TURNS.put(key, t);
        }
        positions();
        synchronized (WAKE) { WAKE.notifyAll(); }
        long until = System.currentTimeMillis() + maxMs;
        try {
            while (true) {
                if (t.go.await(250, java.util.concurrent.TimeUnit.MILLISECONDS)) return null;
                synchronized (Builds.class) {
                    if (t.go.getCount() == 0) return null;
                    if (!Files.exists(f) && !current.equals(key)) { TURNS.remove(key); return "Cancelled: taken out of the build queue, so it wasn't made."; }
                    if (System.currentTimeMillis() > until) { U.deleteQuietly(f); TURNS.remove(key); positions(); return "Not made: it waited " + Progress.mins(maxMs) + " in the build queue. Try again when the line is shorter (Compiling)."; }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            synchronized (Builds.class) { if (t.go.getCount() > 0) { U.deleteQuietly(f); TURNS.remove(key); return "Interrupted while waiting in the build queue."; } }
            return null;
        }
    }

    /** The scene has finished (made or not): the builder goes on to the next in line. */
    static void sceneDone(String rid, String cid) {
        STOP_SCENE.remove(sceneKey(rid, cid));
        Turn t = TURNS.remove(sceneKey(rid, cid));
        if (t != null) t.done.countDown();
    }
}
