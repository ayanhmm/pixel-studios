package pixelstudios.videos;

import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.util.Probe;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Util;
import pixelstudios.util.MacTurn;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The builder in the background. */
public final class Builder {
    // ------------------------------------------------------------ the builder

    /** On start: a build that was under way when the studio stopped goes back first in line; then the builder runs. */
    public static void start() {
        try {
            Files.createDirectories(Builds.queued());
            Files.createDirectories(Builds.building());
            for (Path d : List.of(Builds.building(), Builds.queued()))   // a scene's place in line: its request ended with the last run
                for (Path f : BuildPlan.files(d)) if ("scene".equals(Util.map(BuildPlan.readJob(f)).get(Keys.KIND))) Util.deleteQuietly(f);
            for (Path f : BuildPlan.files(Builds.building())) Files.move(f, Builds.queued().resolve(f.getFileName()), StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) { Log.warn("Build queue: " + e.getMessage()); }
        Builds.positions();
        Thread t = new Thread(Builder::loop, "builder");
        t.setDaemon(true);
        Builds.builder = t;
        t.start();
        Thread w = new Thread(Builder::watch, "build-watch");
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
                String rid = Builds.current;
                long moved = rid.isEmpty() ? 0 : Progress.movedMs(rid), still = System.currentTimeMillis() - moved;
                if (moved > 0 && still > Progress.BUILD_STUCK_MS && Builds.stuck == null) {
                    String why = "Stuck: the build made no progress for " + Progress.mins(still) + ", so it was stopped. The video is as it was before; Compile again to retry.";
                    synchronized (Builds.class) {
                        if (!Builds.current.equals(rid)) continue;
                        Builds.stuck = why;
                        Process pr = Builds.process;
                        if (pr != null) pr.destroyForcibly();
                        Thread b = Builds.builder;
                        if (b != null) b.interrupt();
                    }
                    Progress.finish(rid, why);
                    Progress.markStuck(rid);
                }
            } catch (RuntimeException e) { Log.warn("Build watch: " + e.getMessage()); }
        }
    }

    @SuppressWarnings("try")   // the turn is held for the whole build
    private static void loop() {
        Util.onStart((pr) -> { Builds.process = pr; if (Builds.cancelled) pr.destroy(); });   // ffmpeg's process, so a running build can be stopped (at once, if Cancel came first)
        while (true) {
            Path job = next();
            if (job == null) {
                // (review 2026-12-11 #1) an interrupt here is a late stop from watch() for the build that just ended: clear it and
                // keep waiting; returning would end the builder and leave every later Compile queued until a restart
                synchronized (Builds.WAKE) { try { Builds.WAKE.wait(1000); } catch (InterruptedException e) { Thread.interrupted(); } }
                continue;
            }
            String rid = job.getFileName().toString().replaceFirst("\\.json$", "");
            Map<String, Object> jb = BuildPlan.readJob(job);
            // (2026-12-29) the one turn on this Mac: a picture a queue is painting is finished first, and waiting queue work lets this go first
            try (MacTurn.Hold turn = MacTurn.take(MacTurn.SCENES)) {
                if (jb != null && "scene".equals(jb.get(Keys.KIND))) giveTurn(job, rid, jb);
                else build(rid);
            }
            catch (InterruptedException e) { Thread.interrupted(); Progress.finish(rid, "Stopped while waiting for its turn."); }
            catch (RuntimeException e) { Progress.finish(rid, Builds.stuck != null ? Builds.stuck : String.valueOf(e.getMessage())); }
            catch (Error e) { Progress.finish(rid, "The builder hit an error: " + e); }   // keep the builder going for the next ones
            finally {
                // a stuck stop's interrupt doesn't carry over to the next build. (review 2026-12-11 #1) Cleared inside the lock,
                // after current is reset: watch() interrupts only while holding it and seeing this build as current, so no
                // interrupt can land after this point any more.
                synchronized (Builds.class) { Util.deleteQuietly(job); Builds.current = ""; Builds.currentScene = false; Builds.cancelled = false; Builds.stuck = null; Builds.process = null; Thread.interrupted(); }
                Builds.positions();
            }
        }
    }

    /** A scene's turn: its request is told to go, and the line waits until it has finished (or is no longer waiting). */
    private static void giveTurn(Path job, String key, Map<String, Object> jb) {
        Builds.Turn t = Builds.TURNS.get(key);
        if (t == null) return;   // no one waits for it any more
        jb.put(VideoKeys.STARTED_MS, System.currentTimeMillis());
        BuildPlan.writeJob(job, jb);
        Builds.currentScene = true;
        t.go.countDown();
        try {
            while (!t.done.await(1, java.util.concurrent.TimeUnit.SECONDS)) if (Builds.TURNS.get(key) != t) return;
        } catch (InterruptedException e) { Thread.currentThread().interrupt(); }
    }

    /** The next waiting job (a scene first, else the oldest video), moved to building/ (it stays there until its build has finished); null when none. */
    private static Path next() {
        synchronized (Builds.class) {
            Path best = null;
            Map<String, Object> bestJob = null;
            for (Path f : BuildPlan.files(Builds.queued())) {   // scenes first, then the oldest
                Map<String, Object> j = BuildPlan.readJob(f);
                if (j == null) j = Util.obj(VideoKeys.REQUESTED_MS, 0L);
                if (!"scene".equals(j.get(Keys.KIND)) && Builds.voicesWaiting(f.getFileName().toString().replaceFirst("\\.json$", "")) > 0) continue;   // (2027-01-01) its voices are still in their lines: others go first
                if (bestJob == null || Builds.lineOrder(j, bestJob) < 0) { bestJob = j; best = f; }
            }
            if (best == null) return null;
            Path to = Builds.building().resolve(best.getFileName());
            try { Files.move(best, to, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE); }
            catch (IOException e) { try { Files.move(best, to, StandardCopyOption.REPLACE_EXISTING); } catch (IOException e2) { Util.deleteQuietly(best); return null; } }
            Builds.current = to.getFileName().toString().replaceFirst("\\.json$", "");
            Builds.cancelled = false;
            return to;
        }
    }

    /** What a build needs, copied under the lock. */
    record Plan(String rid, Path dir, String fmt, List<VideoBuild.Part> parts, Map<String, Object> sound, List<Map<String, Object>> versions,
                List<Integer> stepOf, int finishStep, String signature, String music, List<String> clips) {
        /** Set to carry watermarks that can't be stamped on (no watermarks add-on). */
        boolean unmarked() { return AddOns.watermarks() == null && parts.stream().anyMatch(p -> !p.brand().isEmpty()); }
    }

    private static void build(String rid) {
        Plan plan;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return;   // deleted while it waited
            String bad = Builds.check(reel);
            if (bad != null) { Progress.start(rid, BuildPlan.stepsFor(reel, null)); Progress.finish(rid, bad); return; }
            plan = BuildPlan.plan(reel);
        }
        if (Builds.cancelled) { Progress.cancel(rid); return; }   // cancelled before it began
        Path out = plan.dir().resolve("final.building.mp4");
        List<Path> made = new ArrayList<>(List.of(out));
        Map<String, Object> fv = new LinkedHashMap<>();
        double[] ends = new double[plan.parts().size()];   // where each scene ends in the video (kept for the finished-video checks)
        try {
            double total = 0;
            for (int k = 0; k < plan.parts().size(); k++) { VideoBuild.Part pt = plan.parts().get(k); total += pt.length(VideoBuild.fullLength(pt)); ends[k] = total; }
            final double whole = total, share = 100.0 / (1 + plan.versions().size());
            Progress.at(rid, plan.stepOf().get(0), "Scene 1 of " + plan.parts().size() + ": starting", 0);
            VideoBuild.build(plan.parts(), Model.SIZES.get(plan.fmt()), out, plan.sound(), (t) -> {
                int k = 0;
                while (k < ends.length - 1 && t >= ends[k]) k++;
                if (t >= whole - 0.05) Progress.at(rid, plan.finishStep(), "Sound and finishing", share * 0.99);
                else Progress.at(rid, plan.stepOf().get(k), String.format(java.util.Locale.ROOT, "Scene %d of %d: trimming, cropping%s and sound (%.1f of %.1f s made)", k + 1, ends.length, AddOns.watermarks() == null ? "" : ", watermark", t, whole), share * t / whole);
            });
            BuildPlan.check(rid);
            for (int vi = 0; vi < plan.versions().size(); vi++) {   // the same video in each of the project's other formats
                Map<String, Object> v = plan.versions().get(vi);
                String vid = Util.str(v, Keys.ID);
                List<VideoBuild.Part> vp = new ArrayList<>();
                for (VideoBuild.Part pt : plan.parts()) vp.add(new VideoBuild.Part(pt.src(), v, pt.duration(), pt.brand(), pt.edit()));
                Path vo = plan.dir().resolve("final--" + vid + ".building.mp4");
                made.add(vo);
                final int at = plan.finishStep() + 1 + vi, n = vi + 1;
                Progress.at(rid, at, Util.str(v, Keys.NAME) + " version: starting", share * n);
                try {
                    VideoBuild.build(vp, Model.sizeOf(v), vo, plan.sound(), (t) -> Progress.at(rid, at, String.format(java.util.Locale.ROOT, "%s version: %.0f%%", Util.str(v, Keys.NAME), Math.min(100, 100 * t / whole)), share * (n + t / whole)));
                } catch (RuntimeException e) { throw new IllegalStateException(Util.str(v, Keys.NAME) + ": " + e.getMessage()); }
                BuildPlan.check(rid);
                fv.put(vid, vo);
            }
        } catch (RuntimeException e) {
            for (Path f : made) Util.deleteQuietly(f);   // the old video stays as it was
            if (Builds.stuck != null) { Progress.finish(rid, Builds.stuck); Progress.markStuck(rid); }
            else if (Builds.cancelled) Progress.cancel(rid); else Progress.finish(rid, String.valueOf(e.getMessage()));
            return;
        }
        synchronized (Store.LOCK) {   // the new files take the old ones' place
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null || !VideoDao.dir(reel).equals(plan.dir())) { for (Path f : made) Util.deleteQuietly(f); Progress.finish(rid, "The video was deleted while it was being built."); return; }
            boolean changed = !BuildPlan.signature(reel).equals(plan.signature());
            try {
                Path fin = plan.dir().resolve("final.mp4");
                Files.move(out, fin, StandardCopyOption.REPLACE_EXISTING);
                Map<String, Object> versions = new LinkedHashMap<>();
                for (var e : fv.entrySet()) {
                    Path dst = plan.dir().resolve("final--" + e.getKey() + ".mp4");
                    Files.move((Path) e.getValue(), dst, StandardCopyOption.REPLACE_EXISTING);
                    versions.put(e.getKey(), Util.obj(Keys.FILE, UserData.relative(dst), Keys.BUILT, Util.stamp(), Keys.DURATION, Probe.duration(dst)));
                }
                for (String old : Util.map(reel.get(VideoKeys.FINAL_VERSIONS)).keySet())   // formats removed from the project: their files go
                    if (!versions.containsKey(old)) Files.deleteIfExists(plan.dir().resolve("final--" + old + ".mp4"));
                reel.put(Keys.FINAL, UserData.relative(fin));
                reel.put(Keys.FINAL_DURATION, Probe.duration(fin));
                reel.put(Keys.FINAL_BUILT, Util.stamp());
                reel.put(Keys.FINAL_STALE, changed);   // edited while it built: this build is out of date
                if (plan.music().isEmpty()) reel.remove(VideoKeys.FINAL_MUSIC); else reel.put(VideoKeys.FINAL_MUSIC, plan.music());   // (2026-12-28)
                if (plan.unmarked()) reel.put(Keys.FINAL_UNMARKED, true); else reel.remove(Keys.FINAL_UNMARKED);
                reel.put(Keys.FINAL_FORMAT, plan.fmt());
                reel.put(VideoKeys.FINAL_VERSIONS, versions);
                // (2026-12-08) a newly compiled video is the Final video again; an edit made in the film editor is kept
                // (its edit list and its last export), out of date until it's exported again
                reel.remove(Keys.FINAL_COMPILED);
                Map<String, Object> post = Util.map(reel.get(Keys.POST));
                if (Util.truthy(post, Keys.FILE)) { post.put(Keys.USE, false); post.put(Keys.STALE, true); reel.put(Keys.POST, post); }
                Map<String, Object> cap = Util.map(reel.get(Keys.CAPTIONED));   // a captioned version made from the old build is out of date
                if (Util.truthy(cap, Keys.FILE)) { cap.put(Keys.STALE, true); reel.put(Keys.CAPTIONED, cap); }
                StoreSaves.saveReel(reel);
                FinishedChecks.afterBuild(reel, plan, ends);
            } catch (IOException e) {
                for (Path f : made) Util.deleteQuietly(f);
                Progress.finish(rid, "Couldn't save the new video: " + e.getMessage());
                return;
            }
            Progress.finish(rid, null);
            if (Brand.unmarked(reel)) Progress.warn(rid, Brand.warning());
            if (changed) Progress.note(rid, "Built, but the video was changed while it was building: compile again for the changes.");
        }
    }
}
