package pixelstudios;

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

    private static volatile String current = "";
    private static volatile boolean cancelled;
    /** Why the build under way was stopped as stuck (2026-12-01), or null. */
    private static volatile String stuck;
    private static volatile Thread builder;
    private static volatile Process process;
    private static final Object WAKE = new Object();
    /** Whether the job under way is a scene (2026-12-03): it can't be stopped midway. */
    private static volatile boolean currentScene;

    /** A scene waiting for, or holding, its turn: the builder opens go, the request opens done when it has finished. */
    private static final class Turn {
        final java.util.concurrent.CountDownLatch go = new java.util.concurrent.CountDownLatch(1), done = new java.util.concurrent.CountDownLatch(1);
    }
    private static final Map<String, Turn> TURNS = new java.util.concurrent.ConcurrentHashMap<>();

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
            Progress.start(rid, stepsFor(reel, null));
            Progress.finish(rid, bad);
            return Api.Resp.err(bad.startsWith("Not built") ? 409 : 400, bad);
        }
        boolean already;
        synchronized (Builds.class) {
            already = Files.exists(queued().resolve(rid + ".json"));   // building now: it's built again after (it may have changed)
            if (!already) {
                long now = System.currentTimeMillis();
                writeJob(queued().resolve(rid + ".json"), U.obj("video", rid, "title", U.str(reel, "title"), "requested", U.stamp(), "requested_ms", now));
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
                for (Path f : files(d)) { Map<String, Object> j = readJob(f); if (j != null) { j.put("state", d.equals(building()) ? "building" : "queued"); js.add(j); } }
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
    private static int lineOrder(Map<String, Object> a, Map<String, Object> b) {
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
            writeJob(f, U.obj("video", rid, "clip", cid, "kind", "scene", "title", title, "scene", scene, "requested", U.stamp(),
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

    // ------------------------------------------------------------ the builder

    /** On start: a build that was under way when the studio stopped goes back first in line; then the builder runs. */
    static void start() {
        try {
            Files.createDirectories(queued());
            Files.createDirectories(building());
            for (Path d : List.of(building(), queued()))   // a scene's place in line: its request ended with the last run
                for (Path f : files(d)) if ("scene".equals(U.map(readJob(f)).get("kind"))) U.deleteQuietly(f);
            for (Path f : files(building())) Files.move(f, queued().resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { System.err.println("Build queue: " + e.getMessage()); }
        positions();
        Thread t = new Thread(Builds::loop, "builder");
        t.setDaemon(true);
        builder = t;
        t.start();
        Thread w = new Thread(Builds::watch, "build-watch");
        w.setDaemon(true);
        w.start();
    }

    /** Every few seconds (2026-12-01): a compile that's stuck fails by itself, saying why: getting ready with nothing
     *  moving, stalled and not resumed, or a build whose ffmpeg made nothing for Progress.BUILD_STUCK_MS (stopped). */
    private static void watch() {
        long every = Math.max(500, Math.min(10_000, Math.min(Progress.BUILD_STUCK_MS, Progress.PREP_STUCK_MS) / 4));
        while (true) {
            try { Thread.sleep(every); } catch (InterruptedException e) { return; }
            try {
                Progress.watch();
                String rid = current;
                long moved = rid.isEmpty() ? 0 : Progress.movedMs(rid), still = System.currentTimeMillis() - moved;
                if (moved > 0 && still > Progress.BUILD_STUCK_MS && stuck == null) {
                    String why = "Stuck: the build made no progress for " + Progress.mins(still) + ", so it was stopped. The video is as it was before; Compile again to retry.";
                    synchronized (Builds.class) {
                        if (!current.equals(rid)) continue;
                        stuck = why;
                        Process pr = process;
                        if (pr != null) pr.destroyForcibly();
                        Thread b = builder;
                        if (b != null) b.interrupt();
                    }
                    Progress.finish(rid, why);
                    Progress.markStuck(rid);
                }
            } catch (RuntimeException e) { System.err.println("Build watch: " + e.getMessage()); }
        }
    }

    private static void loop() {
        U.ON_START.set((pr) -> { process = pr; if (cancelled) pr.destroy(); });   // ffmpeg's process, so a running build can be stopped (at once, if Cancel came first)
        while (true) {
            Path job = next();
            if (job == null) {
                synchronized (WAKE) { try { WAKE.wait(1000); } catch (InterruptedException e) { return; } }
                continue;
            }
            String rid = job.getFileName().toString().replaceFirst("\\.json$", "");
            Map<String, Object> jb = readJob(job);
            try {
                if (jb != null && "scene".equals(jb.get("kind"))) giveTurn(job, rid, jb);
                else build(rid);
            }
            catch (RuntimeException e) { Progress.finish(rid, stuck != null ? stuck : String.valueOf(e.getMessage())); }
            catch (Error e) { Progress.finish(rid, "The builder hit an error: " + e); }   // keep the builder going for the next ones
            finally {
                Thread.interrupted();   // a stuck stop's interrupt doesn't carry over to the next build
                synchronized (Builds.class) { U.deleteQuietly(job); current = ""; currentScene = false; cancelled = false; stuck = null; process = null; }
                positions();
            }
        }
    }

    /** A scene's turn: its request is told to go, and the line waits until it has finished (or is no longer waiting). */
    private static void giveTurn(Path job, String key, Map<String, Object> jb) {
        Turn t = TURNS.get(key);
        if (t == null) return;   // no one waits for it any more
        jb.put("started_ms", System.currentTimeMillis());
        writeJob(job, jb);
        currentScene = true;
        t.go.countDown();
        try {
            while (!t.done.await(1, java.util.concurrent.TimeUnit.SECONDS)) if (TURNS.get(key) != t) return;
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** The next waiting job (a scene first, else the oldest video), moved to building/ (it stays there until its build has finished); null when none. */
    private static Path next() {
        synchronized (Builds.class) {
            Path best = null;
            Map<String, Object> bestJob = null;
            for (Path f : files(queued())) {   // scenes first, then the oldest
                Map<String, Object> j = readJob(f);
                if (j == null) j = U.obj("requested_ms", 0L);
                if (bestJob == null || lineOrder(j, bestJob) < 0) { bestJob = j; best = f; }
            }
            if (best == null) return null;
            Path to = building().resolve(best.getFileName());
            try { Files.move(best, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { try { Files.move(best, to, StandardCopyOption.REPLACE_EXISTING); } catch (IOException e2) { U.deleteQuietly(best); return null; } }
            current = to.getFileName().toString().replaceFirst("\\.json$", "");
            cancelled = false;
            return to;
        }
    }

    /** What a build needs, copied under the lock. */
    record Plan(String rid, Path dir, String fmt, List<Media.Part> parts, Map<String, Object> sound, List<Map<String, Object>> versions,
                List<Integer> stepOf, int finishStep, String signature) {
        /** Set to carry watermarks that can't be stamped on (no watermarks add-on). */
        boolean unmarked() { return AddOns.watermarks() == null && parts.stream().anyMatch(p -> !p.brand().isEmpty()); }
    }

    private static void build(String rid) {
        Plan plan;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return;   // deleted while it waited
            String bad = check(reel);
            if (bad != null) { Progress.start(rid, stepsFor(reel, null)); Progress.finish(rid, bad); return; }
            plan = plan(reel);
        }
        if (cancelled) { Progress.cancel(rid); return; }   // cancelled before it began
        Path out = plan.dir().resolve("final.building.mp4");
        List<Path> made = new ArrayList<>(List.of(out));
        Map<String, Object> fv = new LinkedHashMap<>();
        try {
            double[] ends = new double[plan.parts().size()];
            double total = 0;
            for (int k = 0; k < plan.parts().size(); k++) { Media.Part pt = plan.parts().get(k); total += pt.length(pt.duration() > 0 ? pt.duration() : 1); ends[k] = total; }
            final double whole = total, share = 100.0 / (1 + plan.versions().size());
            Progress.at(rid, plan.stepOf().get(0), "Scene 1 of " + plan.parts().size() + ": starting", 0);
            Media.build(plan.parts(), Model.SIZES.get(plan.fmt()), out, plan.sound(), (t) -> {
                int k = 0;
                while (k < ends.length - 1 && t >= ends[k]) k++;
                if (t >= whole - 0.05) Progress.at(rid, plan.finishStep(), "Sound and finishing", share * 0.99);
                else Progress.at(rid, plan.stepOf().get(k), String.format(java.util.Locale.ROOT, "Scene %d of %d: trimming, cropping%s and sound (%.1f of %.1f s made)", k + 1, ends.length, AddOns.watermarks() == null ? "" : ", watermark", t, whole), share * t / whole);
            });
            check(rid);
            for (int vi = 0; vi < plan.versions().size(); vi++) {   // the same video in each of the project's other formats
                Map<String, Object> v = plan.versions().get(vi);
                String vid = U.str(v, "id");
                List<Media.Part> vp = new ArrayList<>();
                for (Media.Part pt : plan.parts()) vp.add(new Media.Part(pt.src(), v, pt.duration(), pt.brand(), pt.edit()));
                Path vo = plan.dir().resolve("final--" + vid + ".building.mp4");
                made.add(vo);
                final int at = plan.finishStep() + 1 + vi, n = vi + 1;
                Progress.at(rid, at, U.str(v, "name") + " version: starting", share * n);
                try {
                    Media.build(vp, Model.sizeOf(v), vo, plan.sound(), (t) -> Progress.at(rid, at, String.format(java.util.Locale.ROOT, "%s version: %.0f%%", U.str(v, "name"), Math.min(100, 100 * t / whole)), share * (n + t / whole)));
                } catch (RuntimeException e) { throw new IllegalStateException(U.str(v, "name") + ": " + e.getMessage()); }
                check(rid);
                fv.put(vid, vo);
            }
        } catch (RuntimeException e) {
            for (Path f : made) U.deleteQuietly(f);   // the old video stays as it was
            if (stuck != null) { Progress.finish(rid, stuck); Progress.markStuck(rid); }
            else if (cancelled) Progress.cancel(rid); else Progress.finish(rid, String.valueOf(e.getMessage()));
            return;
        }
        synchronized (Store.LOCK) {   // the new files take the old ones' place
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null || !Store.reelDir(reel).equals(plan.dir())) { for (Path f : made) U.deleteQuietly(f); Progress.finish(rid, "The video was deleted while it was being built."); return; }
            boolean changed = !signature(reel).equals(plan.signature());
            try {
                Path fin = plan.dir().resolve("final.mp4");
                Files.move(out, fin, StandardCopyOption.REPLACE_EXISTING);
                Map<String, Object> versions = new LinkedHashMap<>();
                for (var e : fv.entrySet()) {
                    Path dst = plan.dir().resolve("final--" + e.getKey() + ".mp4");
                    Files.move((Path) e.getValue(), dst, StandardCopyOption.REPLACE_EXISTING);
                    versions.put(e.getKey(), U.obj("file", Store.udRel(dst), "built", U.stamp(), "duration", Media.duration(dst)));
                }
                for (String old : U.map(reel.get("final_versions")).keySet())   // formats removed from the project: their files go
                    if (!versions.containsKey(old)) Files.deleteIfExists(plan.dir().resolve("final--" + old + ".mp4"));
                reel.put("final", Store.udRel(fin));
                reel.put("final_duration", Media.duration(fin));
                reel.put("final_built", U.stamp());
                reel.put("final_stale", changed);   // edited while it built: this build is out of date
                if (plan.unmarked()) reel.put("final_unmarked", true); else reel.remove("final_unmarked");
                reel.put("final_format", plan.fmt());
                reel.put("final_versions", versions);
                // (2026-12-08) a newly compiled video is the Final video again; an edit made in the film editor is kept
                // (its edit list and its last export), out of date until it's exported again
                reel.remove("final_compiled");
                Map<String, Object> post = U.map(reel.get("post"));
                if (U.truthy(post, "file")) { post.put("use", false); post.put("stale", true); reel.put("post", post); }
                Map<String, Object> cap = U.map(reel.get("captioned"));   // a captioned version made from the old build is out of date
                if (U.truthy(cap, "file")) { cap.put("stale", true); reel.put("captioned", cap); }
                Store.saveReel(reel);
            } catch (IOException e) {
                for (Path f : made) U.deleteQuietly(f);
                Progress.finish(rid, "Couldn't save the new video: " + e.getMessage());
                return;
            }
            Progress.finish(rid, null);
            if (Brand.unmarked(reel)) Progress.warn(rid, Brand.warning());
            if (changed) Progress.note(rid, "Built, but the video was changed while it was building: compile again for the changes.");
        }
    }

    private static void check(String rid) { if (stuck != null) throw new IllegalStateException(stuck); if (cancelled) throw new IllegalStateException("Cancelled"); }

    /** What a build of this video needs, and its steps (shown as it goes). Under the lock. */
    static Plan plan(Map<String, Object> reel) {
        String rid = U.str(reel, "id");
        Map<String, Object> project = Model.project(reel);
        String fmt = Model.projectFormat(project);
        List<Integer> stepOf = new ArrayList<>();
        List<Map<String, Object>> steps = stepsFor(reel, stepOf);
        List<Map<String, Object>> ready = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            if (U.str(c, "status").equals("ready") && U.truthy(c, "original") && !U.truthy(U.map(c.get("edit")), "skip")) ready.add(c);
        List<Media.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready)   // the clip's own crop and watermark win over the video's, which win over the project's
            parts.add(new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c),
                    U.map(c.get("edit"))));
        Map<String, Object> eff = Scenes.effective(project, reel);
        double voiceVol = eff.get("voice_volume") instanceof Number n ? n.doubleValue() : 100;   // (2026-12-02) the video's voice volume
        Map<String, Object> sound = Library.withBackground(Library.withSfx(Library.withVoices(Library.audioFor(project, reel), ready, parts, voiceVol), ready, parts), reel);
        if ("normal".equals(U.str(eff, "loudness"))) { sound = new LinkedHashMap<>(sound == null ? U.obj("clip_volume", 100.0) : sound); sound.put("loudness", "normal"); }   // music etc., each scene's voice and sound effects at its scene, and the background music
        List<Map<String, Object>> versions = new ArrayList<>(Model.versions(project));
        int finishStep = steps.size() - 1 - versions.size();
        Progress.start(rid, steps);
        return new Plan(rid, Store.reelDir(reel), fmt, parts, Json.copy(sound), versions, stepOf, finishStep, signature(reel));
    }

    /** The steps a build of this video shows: each scene (or left out, and why), the sound and finishing, each other format. */
    static List<Map<String, Object>> stepsFor(Map<String, Object> reel, List<Integer> stepOf) {
        List<Map<String, Object>> steps = new ArrayList<>();
        Map<String, Object> project = Model.project(reel);
        String fmt = Model.projectFormat(project);
        List<Map<String, Object>> clips = U.maps(reel.get("clips"));
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            String label = "Scene " + (i + 1) + (U.truthy(c, "name") ? ": " + U.str(c, "name") : "");
            if (U.truthy(U.map(c.get("edit")), "skip")) steps.add(Progress.step(label, "left out", "left out in the editor"));
            else if (!(U.str(c, "status").equals("ready") && U.truthy(c, "original"))) steps.add(Progress.step(label, "left out", "it has no video yet"));
            else {
                if (stepOf != null) stepOf.add(steps.size());
                String stamped = AddOns.watermarks() != null ? ", its watermark" : Brand.effective(project, reel, c).isEmpty() ? "" : ", without its watermark";
                steps.add(Progress.step(label, "waiting", "trimmed, cropped to " + fmt + stamped));
            }
        }
        steps.add(Progress.step("Sound and finishing", "waiting", "the clips' sound, the voices, music and background music mixed in; the file made ready to post"));
        for (Map<String, Object> v : Model.versions(project)) steps.add(Progress.step(U.str(v, "name") + " version", "waiting", "the same video in that shape, from the originals"));
        return steps;
    }

    /** Everything a build of this video uses: when it differs after the build, the video was edited while it built. */
    static String signature(Map<String, Object> reel) {
        Map<String, Object> project = Model.project(reel);
        List<Object> clips = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            clips.add(U.obj("id", c.get("id"), "status", c.get("status"), "original", c.get("original"), "duration", c.get("duration"), "edit", c.get("edit"),
                    "crop", c.get("crop"), "brand", c.get("brand"), "voice", U.map(c.get("voice")).get("file"), "sfx", c.get("sfx_times")));
        Map<String, Object> s = U.obj("clips", clips, "crop", reel.get("crop"), "brand", reel.get("brand"), "audio", reel.get("audio"), "background_music", reel.get("background_music"),
                "p_crop", project.get("crop"), "p_crops", project.get("crops"), "p_brand", project.get("brand"), "p_format", project.get("format"), "p_audio", project.get("audio"),
                "voice_volume", Scenes.effective(project, reel).get("voice_volume"), "loudness", Scenes.effective(project, reel).get("loudness"));   // (2026-12-02)
        return Json.write(s);
    }

    // ------------------------------------------------------------ files

    private static List<Path> files(Path d) {
        List<Path> out = new ArrayList<>();
        if (!Files.isDirectory(d)) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(d, "*.json")) { for (Path f : ds) out.add(f); } catch (IOException ignored) { /* none */ }
        return out;
    }
    private static Map<String, Object> readJob(Path f) {
        return Store.readJson(f);
    }
    private static void writeJob(Path f, Map<String, Object> j) {
        try {
            Store.writeFileNow(f, Json.pretty(j));
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }
}
