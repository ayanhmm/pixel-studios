package pixelstudios.videos;

import pixelstudios.util.Computer;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.config.Config;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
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
 * <p>(2026-12-03, owner) One scene made on this Mac (its ▶, an agent's POST …/clips/&lt;cid&gt;/render, or Compile's
 * "making scenes") waits its turn in the same line: a job {@code <video id>--<clip id>.json} with {@code kind: "scene"},
 * so a scene is never rendered while a video builds (two heavy jobs at once on an 8 GB Mac). Waiting scenes go ahead
 * of waiting videos (2026-12-03, owner: they're short and someone is waiting on them); the job under way is never stopped. The request waits for the
 * builder to hand it the turn, renders, and gives the turn back; the line shows it ("making a scene") meanwhile. Its
 * file is only a place in line: a scene job left by a stopped studio is dropped on start (no one is waiting for it).
 */
public final class Builds {
    private Builds() {}

    static Path dir() { return VideoDao.buildsDir(); }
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
    /** (2026-12-08, owner: "cancel build" on a clip) scenes whose making was stopped while it ran: the renderer's request is broken off. */
    private static final java.util.Set<String> STOP_SCENE = java.util.concurrent.ConcurrentHashMap.newKeySet();
    public static boolean sceneStopped(String rid, String cid) { return STOP_SCENE.contains(sceneKey(rid, cid)); }

    // ------------------------------------------------------------ asking for a build (under the lock)

    /** Why this video can't be built now, or null (a scene still being made; no ready scene). */
    static String check(Map<String, Object> reel) {
        List<String> busy = new ArrayList<>();
        List<Map<String, Object>> clips = Util.maps(reel.get(Keys.CLIPS));
        int ready = 0;
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i);
            if (Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP)) continue;
            if (Util.truthy(c, VideoKeys.RENDERING)) busy.add("scene " + (i + 1) + " (being rendered)");
            else if (Util.str(c, Keys.STATUS).equals("processing")) busy.add("scene " + (i + 1) + " (its video is being read)");
            else if (Util.str(c, Keys.STATUS).equals("ready") && Util.truthy(c, Keys.ORIGINAL)) ready++;
        }
        if (!busy.isEmpty()) return "Not built: " + String.join(", ", busy) + " isn't ready yet, so it would be left out. Build again in a moment.";
        if (ready == 0) return "No ready clips to build (or every clip is left out).";
        // (2026-12-01) a scene whose voice recording is gone (in Recently deleted, or its file missing) would be built silent
        List<String> mute = new ArrayList<>(), mutePieces = new ArrayList<>();
        for (int i = 0; i < clips.size(); i++) {
            Map<String, Object> c = clips.get(i), v = Util.map(c.get(Keys.VOICE));
            if (AudioMix.scenesSilent(reel) || v.isEmpty() || Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP) || !Util.str(c, Keys.STATUS).equals("ready")) continue;
            Map<String, Object> a = Store.AUDIO.get(Util.str(v, Keys.AUDIO));
            // (2026-12-08) or one of its voice pieces after the first: named, since making the scene's voice again doesn't bring
            // it back (code review 2026-12-08 #22)
            int k = 1;
            for (Map<String, Object> pc : Util.maps(c.get(Keys.VOICE_MORE))) { k++; Map<String, Object> pa = Store.AUDIO.get(Util.str(pc, Keys.AUDIO)); if (pa == null || !java.nio.file.Files.isRegularFile(Config.ud().resolve(Util.str(pa, Keys.FILE)))) mutePieces.add("voice " + k + " of scene " + (i + 1)); }
            if (a == null || !java.nio.file.Files.isRegularFile(Config.ud().resolve(Util.str(a, Keys.FILE)))) mute.add("scene " + (i + 1));
        }
        List<String> gone = new ArrayList<>();   // a ready scene whose video file is gone
        for (int i = 0; i < clips.size(); i++) { Map<String, Object> c = clips.get(i);
            if (!Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP) && Util.str(c, Keys.STATUS).equals("ready") && Util.truthy(c, Keys.ORIGINAL) && !java.nio.file.Files.isRegularFile(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)))) gone.add("scene " + (i + 1)); }
        if (!gone.isEmpty()) return "Not built: the video file of " + String.join(", ", gone) + " is missing. Compile makes a scene from a template again; for one made on a site, add its video again (📎).";
        if (!mute.isEmpty()) return "Not built: the voice recording for " + String.join(", ", mute) + " is missing (moved to Recently deleted, or its file is gone), so it would be silent. Make its voice again (its Voice tab → 🎙 Make it again, or tick Needs remake and Compile), then build again.";
        if (!mutePieces.isEmpty()) return "Not built: the audio of " + String.join(", ", mutePieces) + " is missing (moved to Recently deleted, or its file is gone), so it would be silent. In that scene's Voice tab, give that piece another audio (pick one, or ✎ make, upload or record it) or take it off, then build again.";
        return null;
    }

    /** POST /reels/&lt;id&gt;/build: checked now (a refusal is said at once), then put in line. */
    static Response request(Map<String, Object> reel) { return request(reel, ""); }
    /** run: the page's Compile run (2026-12-01): one cancelled while it was getting ready can't join the line after. */
    public static Response request(Map<String, Object> reel, String run) {
        String rid = Util.str(reel, Keys.ID);
        if (!run.isEmpty() && Progress.wasCancelled(rid, run)) return Response.err(409, "Cancelled while getting ready: it isn't compiled.");
        String bad = check(reel);
        if (bad != null) {
            Progress.start(rid, BuildPlan.stepsFor(reel, null));
            Progress.finish(rid, bad);
            return Response.err(bad.startsWith("Not built") ? 409 : 400, bad);
        }
        boolean already;
        synchronized (Builds.class) {
            already = Files.exists(queued().resolve(rid + ".json"));   // building now: it's built again after (it may have changed)
            if (!already) {
                long now = System.currentTimeMillis();
                BuildPlan.writeJob(queued().resolve(rid + ".json"), Util.obj(Keys.VIDEO, rid, Keys.TITLE, Util.str(reel, Keys.TITLE), VideoKeys.REQUESTED, Util.stamp(), VideoKeys.REQUESTED_MS, now));
            }
        }
        positions();
        synchronized (WAKE) { WAKE.notifyAll(); }
        Map<String, Object> out = Util.obj(Keys.QUEUED, true, VideoKeys.ALREADY, already, Keys.POSITION, (long) position(rid), VideoKeys.BUILDING, current.equals(rid));
        return Response.ok(out);
    }

    // ------------------------------------------------------------ the line

    /** The jobs in line, oldest first: the one building, then the waiting ones. */
    static List<Map<String, Object>> jobs() {
        List<Map<String, Object>> out = new ArrayList<>();
        for (String rid : Progress.preparingIds()) {   // getting ready: its voices and scenes being made first (by the page)
            Map<String, Object> p = Progress.get(rid), r = Store.REELS.get(rid);   // preparing, or stalled (its page went away)
            out.add(Util.obj(Keys.VIDEO, rid, Keys.TITLE, r == null ? rid : Util.str(r, Keys.TITLE), VideoKeys.REQUESTED, p.get(VideoKeys.STARTED), VideoKeys.REQUESTED_MS, 0L, Keys.STATE, Util.str(p, Keys.STATE), Keys.PERCENT, p.get(Keys.PERCENT), Keys.NOW, p.get(Keys.NOW)));
        }
        synchronized (Builds.class) {
            for (Path d : List.of(building(), queued())) {
                List<Map<String, Object>> js = new ArrayList<>();
                for (Path f : BuildPlan.files(d)) { Map<String, Object> j = BuildPlan.readJob(f); if (j != null) { j.put(Keys.STATE, d.equals(building()) ? "building" : "queued"); js.add(j); } }
                js.sort(Builds::lineOrder);
                out.addAll(js);
            }
        }
        int n = 0;
        for (Map<String, Object> j : out) {
            if (j.get(Keys.STATE).equals("preparing") || j.get(Keys.STATE).equals("stalled")) continue;   // not in line yet
            j.put(Keys.POSITION, (long) ++n);
            if ("scene".equals(j.get(Keys.KIND))) {   // a scene: its renderer says nothing while it works, so the time it should take is the guide
                if (j.get(Keys.STATE).equals("building")) {
                    long took = System.currentTimeMillis() - (long) Util.num(j, VideoKeys.STARTED_MS), expect = Math.max(5_000, (long) Util.num(j, VideoKeys.EXPECT_MS));
                    j.put(Keys.PERCENT, Math.min(95L, 100 * took / expect));
                    j.put(Keys.NOW, "Making " + Util.str(j, Keys.SCENE) + " on " + Computer.THIS + " (" + Progress.mins(took) + " so far, about " + Progress.mins(expect) + " in all)");
                }
                continue;
            }
            Map<String, Object> p = Progress.get(Util.str(j, Keys.VIDEO));
            if (j.get(Keys.STATE).equals("building")) { j.put(Keys.PERCENT, p.get(Keys.PERCENT)); j.put(Keys.NOW, p.get(Keys.NOW)); }
        }
        return out;
    }

    /** The order of the line: scenes before videos (2026-12-03), then oldest first. */
    static int lineOrder(Map<String, Object> a, Map<String, Object> b) {
        int k = Boolean.compare(!"scene".equals(a.get(Keys.KIND)), !"scene".equals(b.get(Keys.KIND)));
        return k != 0 ? k : Long.compare((long) Util.num(a, VideoKeys.REQUESTED_MS), (long) Util.num(b, VideoKeys.REQUESTED_MS));
    }

    /** Its place in line (1 = building or next), or 0 when it isn't in line. */
    static int position(String rid) {
        for (Map<String, Object> j : jobs()) if (Util.str(j, Keys.VIDEO).equals(rid)) return (int) Util.num(j, Keys.POSITION);
        return 0;
    }

    /** (2027-01-01) How many of a video's voices still wait in their lines (Make all voices): it isn't built until they are made,
     *  and the videos after it go first. Set at start; 0 without the lines. */
    private static volatile java.util.function.ToIntFunction<String> voicesWaiting = rid -> 0;
    public static void voicesWaiting(java.util.function.ToIntFunction<String> f) { voicesWaiting = f == null ? rid -> 0 : f; }
    static int voicesWaiting(String rid) { return voicesWaiting.applyAsInt(rid); }

    /** Each waiting video's progress says where it is in line (or that its voices are still being made). */
    public static void positions() {
        for (Map<String, Object> j : jobs()) if (j.get(Keys.STATE).equals("queued") && !"scene".equals(j.get(Keys.KIND)) && !current.equals(Util.str(j, Keys.VIDEO))) {
            String rid = Util.str(j, Keys.VIDEO);
            int v = voicesWaiting(rid);
            Progress.queued(rid, (int) Util.num(j, Keys.POSITION), v);
        }
    }

    /** The line as the page is told about it: {jobs, building, failed}. */
    public static Map<String, Object> line() {
        return Util.obj(Keys.JOBS, new ArrayList<Object>(jobs()), VideoKeys.BUILDING, current, Keys.FAILED, Progress.failures());
    }

    /** Cancels one video's build (waiting: taken out of line; building: stopped, the old video kept). */
    public static Response cancel(String rid) {
        boolean was;
        synchronized (Builds.class) {
            if (current.equals(rid) && currentScene) { STOP_SCENE.add(rid); return Response.ok(Util.obj(Keys.OK, true, Keys.WAS, "scene-making")); }   // (2026-12-08) stopped midway: nothing is saved
            was = Util.deleteQuietly(queued().resolve(rid + ".json"));
            if (was && TURNS.containsKey(rid)) { positions(); return Response.ok(Util.obj(Keys.OK, true, Keys.WAS, "scene")); }   // its request sees it's gone
            if (current.equals(rid)) { cancelled = true; Process pr = process; if (pr != null) pr.destroy(); was = true; }   // (code review 2026-12-08 #48) building and queued again: both stop
        }
        if (!was && Progress.preparingIds().contains(rid)) { Progress.cancel(rid); return Response.ok(Util.obj(Keys.OK, true, Keys.WAS, "preparing")); }   // getting ready (or stalled): its page stops at its next word
        if (!was) return Response.err(404, "That video isn't in the build queue.");
        if (!current.equals(rid)) Progress.cancel(rid);
        positions();
        return Response.ok(Util.obj(Keys.OK, true));
    }

    /** Waits (outside the lock) until this video's build is no longer in line: POST …/build?wait=1. */
    public static void waitFor(String rid, long maxMs) {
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
    public static String sceneTurn(String rid, String cid, String title, String scene, double expectS, long maxMs) {
        String key = sceneKey(rid, cid);
        Path f = queued().resolve(key + ".json");
        Turn t = new Turn();
        synchronized (Builds.class) {
            if (TURNS.containsKey(key)) return "This scene is already waiting to be made, or being made: see Compiling.";
            BuildPlan.writeJob(f, Util.obj(Keys.VIDEO, rid, Keys.CLIP, cid, Keys.KIND, "scene", Keys.TITLE, title, Keys.SCENE, scene, VideoKeys.REQUESTED, Util.stamp(),
                    VideoKeys.REQUESTED_MS, System.currentTimeMillis(), VideoKeys.EXPECT_MS, (long) (expectS * 1000)));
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
                    if (System.currentTimeMillis() > until) { Util.deleteQuietly(f); TURNS.remove(key); positions(); return "Not made: it waited " + Progress.mins(maxMs) + " in the build queue. Try again when the line is shorter (Compiling)."; }
                }
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            synchronized (Builds.class) { if (t.go.getCount() > 0) { Util.deleteQuietly(f); TURNS.remove(key); return "Interrupted while waiting in the build queue."; } }
            return null;
        }
    }

    /** The scene has finished (made or not): the builder goes on to the next in line. */
    public static void sceneDone(String rid, String cid) {
        STOP_SCENE.remove(sceneKey(rid, cid));
        Turn t = TURNS.remove(sceneKey(rid, cid));
        if (t != null) t.done.countDown();
    }
}
