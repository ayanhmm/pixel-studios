package pixelstudios.videos;

import pixelstudios.catalog.WarningList;
import pixelstudios.util.Log;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Json;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Checks of the compiled video that need no model (2026-12-14, the owner: "we can have the issues raised in the 'warnings about
 * this video' tab only on the clips editor"). After a Compile, when the video's setting video_checks is "on", the studio
 * measures final.mp4 with ffmpeg: how loud it is as a whole and its loudest moments, the voice against the music in each
 * scene (the voices and the music mixed apart, as the build mixed them), silence (dead air), black picture and a picture
 * that doesn't move. What it finds is kept next to final.mp4 (final-checks.json), each finding with its scene, and is shown
 * only in the video editor's ⚠ Warnings about this video; Auto-pilot reads the same list. The scenes' times and the sound
 * of the build are kept at Build (final-plan.json), so a check run later measures the video as it was compiled.
 */
public final class FinishedChecks {
    private FinishedChecks() {}

    static final String PLAN = "final-plan.json", RESULT = "final-checks.json";
    /** The kinds of finding, as the Warnings box names them. */
    static final String LOUDNESS = "Loudness", VOICE_MUSIC = "Voice and music", DEAD_AIR = "Dead air", BLACK = "Black picture", FROZEN = "Picture not moving";
    private static final Set<String> RUNNING = ConcurrentHashMap.newKeySet();

    /** The video's own setting, else its project's, else off: big features are opt-in. */
    public static boolean on(Map<String, Object> reel) {
        return "on".equals(Util.str(Records.effective(Records.project(reel), reel), Keys.VIDEO_CHECKS));
    }

    /** Builder, as a compiled video takes the old one's place (under the lock): keeps each scene's time in it and the sound
     *  the build mixed, and starts the checks when the video asks for them. */
    static void afterBuild(Map<String, Object> reel, Builder.Plan plan, double[] ends) {
        List<Object> scenes = new ArrayList<>();
        for (int k = 0; k < ends.length && k < plan.clips().size(); k++)
            scenes.add(Util.obj(Keys.ID, plan.clips().get(k), Keys.START, k == 0 ? 0.0 : ends[k - 1], Keys.END, ends[k]));
        Path dir = VideoDao.dir(reel);
        try {
            StoreFiles.writeFileNow(dir.resolve(PLAN), Json.pretty(Util.obj(Keys.BUILT, Util.str(reel, Keys.FINAL_BUILT), Keys.SCENES, scenes, Keys.AUDIO, plan.sound())));
            Files.deleteIfExists(dir.resolve(RESULT));   // the last video's findings go with it
        } catch (IOException e) { Log.warn("Finished-video checks: " + e.getMessage()); }
        if (on(reel)) { String rid = Util.str(reel, Keys.ID); Util.daemon(() -> run(rid)); }
    }

    /** What was found for the compiled video now: {state: none | running | done | failed, built, stale, findings, measured}. Under the lock. */
    public static Map<String, Object> get(Map<String, Object> reel) {
        String rid = Util.str(reel, Keys.ID), built = Util.str(reel, Keys.FINAL_BUILT);
        if (RUNNING.contains(rid)) return Util.obj(Keys.STATE, "running", Keys.BUILT, built);
        Map<String, Object> r = Util.truthy(reel, Keys.FINAL) ? StoreFiles.readJson(VideoDao.dir(reel).resolve(RESULT)) : null;
        if (r == null) return Util.obj(Keys.STATE, "none", Keys.BUILT, built, Keys.ON, on(reel));
        Map<String, Object> out = new LinkedHashMap<>(r);
        out.put(Keys.STALE, !Util.str(r, Keys.BUILT).equals(built) || SceneMusic.outOfDate(reel));
        out.put(Keys.ON, on(reel));
        Map<String, Object> plan = StoreFiles.readJson(VideoDao.dir(reel).resolve(PLAN));   // each scene's time, for pictures of it (Auto-pilot)
        if (plan != null && Util.str(plan, Keys.BUILT).equals(built)) out.put(Keys.SCENES, plan.get(Keys.SCENES));
        if (out.containsKey(Keys.SCENES) && !Util.truthy(out, Keys.STALE)) out.put(VideoKeys.FINDINGS, notDragging(reel, Util.maps(out.get(Keys.SCENES)), Util.maps(out.get(VideoKeys.FINDINGS))));
        return out;
    }

    /** (2027-01-02) Dead air or a still picture inside a scene's Dragging scene stretch is the same thing said twice: the
     *  scene's alert says it, with its Trim, so those findings are left out. */
    static List<Object> notDragging(Map<String, Object> reel, List<Map<String, Object>> scenes, List<Map<String, Object>> found) {
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> f : found) {
            Map<String, Object> clip = List.of("dead-air", "picture-not-moving").contains(Util.str(f, "alert")) ? Records.findClip(reel, Util.str(f, Keys.CLIP)) : null;
            DraggingScenes.Drag d = clip == null ? null : DraggingScenes.of(reel, clip, Model.clipOut(reel, clip));
            Map<String, Object> at = null;
            for (Map<String, Object> s : scenes) if (Util.str(s, Keys.ID).equals(Util.str(f, Keys.CLIP))) at = s;
            if (d != null && at != null && Util.num(f, Keys.FROM) - Util.num(at, Keys.START) >= d.still() - 0.3) continue;
            out.add(f);
        }
        return out;
    }

    /** Why the compiled video can't be checked now, or null. Under the lock. */
    public static String why(Map<String, Object> reel) {
        if (!Util.truthy(reel, Keys.FINAL)) return "The video isn't compiled yet: Compile it first.";
        if (RUNNING.contains(Util.str(reel, Keys.ID))) return null;
        return Builds.current.equals(Util.str(reel, Keys.ID)) ? "It's being compiled: the checks run when it's done." : null;
    }

    /** Measures the compiled video and keeps what it found (outside the lock: ffmpeg reads the whole video). Returns the result. */
    public static Map<String, Object> run(String rid) {
        if (!RUNNING.add(rid)) { waitFor(rid); synchronized (Store.LOCK) { Map<String, Object> reel = Store.REELS.get(rid); return reel == null ? null : get(reel); } }
        try {
            for (int tries = 0; ; tries++) {   // a Compile that lands while it measures is measured again, not left for the old result
                Path dir, fin;
                String built;
                synchronized (Store.LOCK) {
                    Map<String, Object> reel = Store.REELS.get(rid);
                    if (reel == null || !Util.truthy(reel, Keys.FINAL)) return null;
                    dir = VideoDao.dir(reel); fin = dir.resolve("final.mp4"); built = Util.str(reel, Keys.FINAL_BUILT);
                }
                Map<String, Object> plan = StoreFiles.readJson(dir.resolve(PLAN)), result;
                if (plan == null || !Util.str(plan, Keys.BUILT).equals(built)) plan = Util.obj(Keys.SCENES, List.of());   // compiled before the studio kept its plan: whole-video checks only
                try {
                    List<Map<String, Object>> found = new ArrayList<>();
                    Map<String, Object> measured = FinishedMeasure.measure(fin, plan, found);
                    result = Util.obj(Keys.STATE, "done", Keys.BUILT, built, VideoKeys.CHECKED, Util.stamp(), VideoKeys.FINDINGS, found, VideoKeys.MEASURED, measured);
                } catch (RuntimeException e) {
                    result = Util.obj(Keys.STATE, "failed", Keys.BUILT, built, VideoKeys.CHECKED, Util.stamp(), Keys.ERROR, "The compiled video couldn't be measured: " + e.getMessage());
                }
                synchronized (Store.LOCK) {
                    Map<String, Object> reel = Store.REELS.get(rid);
                    if (reel != null && !Util.str(reel, Keys.FINAL_BUILT).equals(built) && tries < 2) continue;
                }
                try { StoreFiles.writeFileNow(dir.resolve(RESULT), Json.pretty(result)); } catch (IOException e) { Log.warn("Finished-video checks: " + e.getMessage()); }
                return result;
            }
        } finally { RUNNING.remove(rid); }
    }

    /** Pictures from the compiled video at these moments (seconds), side by side in one JPEG h pixels high: {mime, b64, at}.
     *  What Auto-pilot shows a model that sees, a strip per scene. Outside the lock. */
    public static Map<String, Object> frames(Path fin, List<Double> at, int h) throws IOException {
        double total = length(fin);
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-hide_banner", "-loglevel", "error"));
        List<Object> used = new ArrayList<>();
        StringBuilder f = new StringBuilder();
        for (int i = 0; i < at.size(); i++) {
            double t = Math.max(0, Math.min(at.get(i), total - 0.05));
            used.add(round(t));
            cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", t), "-i", fin.toString()));
            f.append(String.format(Locale.ROOT, "[%d:v]scale=-2:%d,setsar=1[v%d];", i, h, i));
        }
        for (int i = 0; i < at.size(); i++) f.append("[v").append(i).append(']');
        f.append(at.size() == 1 ? "null[o]" : "hstack=inputs=" + at.size() + "[o]");
        Path out = Files.createTempFile("ps-frames-", ".jpg");
        try {
            cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[o]", "-frames:v", "1", "-q:v", "4", "-y", out.toString()));
            Util.Run r = Util.run(cmd, null);
            if (r.code() != 0 || Files.size(out) == 0) throw new IOException("ffmpeg couldn't take the pictures: " + r.lastErr());
            return Util.obj(Keys.MIME, "image/jpeg", VideoKeys.B64, java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(out)), Keys.AT, used);
        } finally { Files.deleteIfExists(out); }
    }

    /** The compiled video's file, or null when it isn't compiled. Under the lock. */
    public static Path finalFile(Map<String, Object> reel) { return Util.truthy(reel, Keys.FINAL) ? VideoDao.dir(reel).resolve("final.mp4") : null; }

    private static void waitFor(String rid) {
        for (int i = 0; i < 1200 && RUNNING.contains(rid); i++) try { Thread.sleep(250); } catch (InterruptedException e) { Thread.currentThread().interrupt(); return; }
    }

    // ------------------------------------------------------------ findings, each with its scene

    /** The scene a moment of the video is in: its id and where it starts, or null (before the plan was kept). */
    static Map<String, Object> sceneAt(Map<String, Object> plan, double t) {
        List<Map<String, Object>> ss = Util.maps(plan.get(Keys.SCENES));
        for (Map<String, Object> s : ss) if (t >= Util.num(s, Keys.START) - 1e-6 && t < Util.num(s, Keys.END)) return s;
        return ss.isEmpty() ? null : ss.get(ss.size() - 1);
    }

    /** A finding from a stretch of the video (from–to seconds), told in the video's and in its scene's time. */
    /** A stretch of the compiled video that a warning of the list (alert: its id; words "… ({where}). …") is about. */
    static Map<String, Object> stretch(Map<String, Object> plan, String alert, double from, double to) {
        Map<String, Object> s = sceneAt(plan, from);
        double in = s == null ? from : from - Util.num(s, Keys.START);
        String where = String.format(Locale.ROOT, "%s s at %s–%s s into the video", one(to - from), one(from), one(to))
                + (s == null ? "" : String.format(Locale.ROOT, ", %s s into this scene", one(in)))
                + (s != null && to > Util.num(s, Keys.END) + 0.05 && hasNext(plan, s, to) ? ", running into the next scene" : "");
        return finding(s, alert, Map.of("where", where), from, to);
    }

    /** Whether a scene after s starts before `to` (the last scene's stretch can run a few frames past its planned end,
     *  to the end of the file: that isn't the next scene; 2026-12-21 Mac run). */
    static boolean hasNext(Map<String, Object> plan, Map<String, Object> s, double to) {
        double end = Util.num(s, Keys.END);
        for (Map<String, Object> o : Util.maps(plan.get(Keys.SCENES)))
            if (o != s && Util.num(o, Keys.START) >= end - 1e-6 && Util.num(o, Keys.START) < to) return true;
        return false;
    }

    /** (2027-01-01) One finding, as the warning of the list with this id says it (WarningList: its name and words). */
    static Map<String, Object> finding(Map<String, Object> scene, String alert, Map<String, ?> vars, double from, double to) {
        return Util.clean(Util.obj(Keys.CLIP, scene == null ? "" : Util.str(scene, Keys.ID), Keys.KIND, WarningList.name(alert), Keys.TEXT, WarningList.text(alert, vars),
                "alert", alert, Keys.FROM, round(from), Keys.TO, round(to)));
    }

    static String one(double s) { return String.format(Locale.ROOT, "%.1f", s); }
    static double round(double s) { return Math.round(s * 100) / 100.0; }

    /** The compiled video's length (for a stretch that runs to its end). */
    static double length(Path fin) { return Math.max(0.1, Probe.duration(fin)); }
}
