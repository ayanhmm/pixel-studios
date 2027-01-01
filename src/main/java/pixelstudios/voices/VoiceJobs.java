package pixelstudios.voices;

import pixelstudios.ai.Limits;
import pixelstudios.config.Config;
import pixelstudios.http.Response;
import pixelstudios.ai.Models;
import pixelstudios.queues.api.QueueKeys;
import pixelstudios.queues.api.QueueService;
import pixelstudios.queues.api.QueueWork;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.util.Clock;
import pixelstudios.util.Keys;
import pixelstudios.util.MacTurn;
import pixelstudios.util.Util;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.BooleanSupplier;

/**
 * Make all voices (2027-01-01): a video's scene voices as jobs in the waiting lines, one line per voice connection.
 * Lines of different connections run side by side; voices made on this Mac take their turn with the rest of its work (first).
 * A line waits for its connection's limits ({@link Limits}); a daily limit stops the line until its reset, or pauses it. Each
 * job reads its scene when its turn comes, so changed words are spoken as they are then, and a deleted scene drops its job.
 * A voice's lines are kept as they are made ({@link VoicePieces}): work stopped by a limit, a quit or a sleep starts again
 * where it was.
 */
public final class VoiceJobs implements QueueWork {
    /** (2027-01-01) Told when a video's voices come or go, so the build line says again where each video is (set at start; the voices don't know the videos). */
    private static volatile Runnable changed = () -> {};
    public static void onChange(Runnable r) { changed = r == null ? () -> {} : r; }

    public static final String KIND = "scene-voice";
    /** The job's video and scene; how many voices its batch asked for. */
    public static final String REEL = "reel", CLIP = "clip", BATCH = "batch";
    /** Seconds a line takes on this Mac, roughly, for the plan. */
    private static final double MAC_S = 6;

    private final QueueService lines;

    public VoiceJobs(QueueService lines) { this.lines = lines; }

    @Override public String kind() { return KIND; }
    @Override public int macLevel() { return MacTurn.VOICES; }

    static String jobId(String rid, String cid) { return "voice-" + rid + "-" + cid; }

    /** Why a scene's voice should be made (no voice, Needs remake, its recording gone, its words changed), or null when it
     *  is up to date or the scene says nothing (under the lock). */
    static String due(Map<String, Object> reel, Map<String, Object> clip) {
        if (Util.truthy(reel, "scenes_silent")) return null;
        if (Util.str(clip, Keys.NARRATION).isBlank() && Util.list(clip.get(Keys.LINES)).isEmpty()) return null;
        Map<String, Object> vo = Util.map(clip.get(Keys.VOICE));
        if (vo.isEmpty()) return "no voice yet";
        if (List.of("upload", "recording").contains(Util.str(vo, Keys.SOURCE))) return null;   // his own recording is his
        if (Util.truthy(clip, Keys.VOICE_REMAKE)) return "marked Needs remake";
        Map<String, Object> a = Store.AUDIO.get(Util.str(vo, Keys.AUDIO));
        if (a == null || !Files.isRegularFile(Config.ud().resolve(Util.str(a, Keys.FILE)))) return "its recording is missing";
        if (Util.truthy(vo, Keys.SAID) && !Util.str(vo, Keys.SAID).equals(VoiceRetime.said(clip))) return "its words changed";
        return null;
    }

    /** The connection a scene's voice is made with (its project voice's model, or the video's), or null (under the lock). */
    static Map<String, Object> connection(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> pv = ProjectVoices.voiceOf(reel, clip);
        return ProjectVoices.modelFor(reel, pv == null ? "" : Util.str(pv, Keys.MODEL));
    }

    /** The plan before Start: each scene whose voice is missing or out of date, its lines, where it is made, a rough time, and
     *  what the services say they charge. Nothing is asked of any service. */
    public static Response plan(String rid) {
        List<Object> scenes = new ArrayList<>();
        Map<String, Map<String, Object>> conns = new LinkedHashMap<>();
        String title;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "Reel not found");
            title = Util.str(reel, Keys.TITLE);
            Map<String, Object> project = Records.project(reel);
            List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
            for (int i = 0; i < cs.size(); i++) {
                Map<String, Object> c = cs.get(i);
                String why = due(reel, c);
                if (why == null) continue;
                Map<String, Object> e = connection(reel, c);
                int n;
                long chars = 0;
                try {
                    List<VoiceLines.Piece> pcs = VoiceLines.pieces(c, Voice.withChosen(project, reel, c), false);
                    n = pcs.size();
                    for (VoiceLines.Piece p : pcs) chars += p.text().length();
                } catch (RuntimeException ex) { n = 1; }
                String conn = e == null ? "" : Util.str(e, Keys.ID);
                scenes.add(Util.obj(Keys.ID, Util.str(c, Keys.ID), Keys.NAME, "Scene " + (i + 1), "why", why, "lines", n, "chars", chars,
                        "connection", conn, Keys.ERROR, e == null ? "No voice model to speak it: choose one in the video's Setup → Voice." : null));
                if (e == null) continue;
                Map<String, Object> k = conns.computeIfAbsent(conn, x -> Util.obj(Keys.ID, x, Keys.NAME, Util.str(e, Keys.NAME),
                        "online", Util.truthy(e, "online"), "scenes", 0L, "lines", 0L, "chars", 0L));
                k.put("scenes", (long) Util.num(k, "scenes") + 1);
                k.put("lines", (long) Util.num(k, "lines") + n);
                k.put("chars", (long) Util.num(k, "chars") + chars);
            }
        }
        double seconds = 0;   // the lines of different connections go side by side: the slowest decides
        for (Map<String, Object> k : conns.values()) {
            String conn = Util.str(k, Keys.ID);
            Map<String, Object> e = Models.entry(conn);
            Map<String, Object> lim = Limits.effective(conn, e);
            double per = Limits.perMinute(lim), n = Util.num(k, "lines");
            double s = Util.truthy(k, "online") ? (per > 0 ? n * 60 / per : n * 3) : n * MAC_S;
            k.put("seconds", Math.round(s));
            k.put("per_minute", per);
            Map<String, Object> facts = e == null ? Map.of() : Util.map(e.get("facts"));
            if (!Util.str(facts, "price").isEmpty()) k.put("price", Util.str(facts, "price"));
            if (e != null && !Util.str(e, "money").isEmpty()) k.put("money", Util.str(e, "money"));
            if (!Util.str(facts, "free").isEmpty()) k.put("free", Util.str(facts, "free"));
            seconds = Math.max(seconds, s);
        }
        long lines = 0;
        for (Object o : scenes) lines += (long) Util.num(Util.map(o), "lines");
        return Response.ok(Util.obj(Keys.TITLE, title, "scenes", scenes, "connections", new ArrayList<Object>(conns.values()), "lines", lines, "seconds", Math.round(seconds)));
    }

    /** Start: each scene whose voice is missing or out of date goes in its connection's line (one already waiting stays as it is). */
    public Response queue(String rid) {
        List<Map<String, Object>> jobs = new ArrayList<>();
        List<Object> refused = new ArrayList<>();
        Map<String, String> names = new LinkedHashMap<>();
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "Reel not found");
            String project = Util.str(reel, Keys.PROJECT), title = Util.str(reel, Keys.TITLE);
            List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
            for (int i = 0; i < cs.size(); i++) {
                Map<String, Object> c = cs.get(i);
                if (due(reel, c) == null) continue;
                Map<String, Object> e = connection(reel, c);
                String cid = Util.str(c, Keys.ID), label = "Scene " + (i + 1);
                if (e == null) { refused.add(Util.obj(Keys.ID, cid, Keys.NAME, label, Keys.ERROR, "No voice model to speak it: choose one in the video's Setup → Voice.")); continue; }
                String conn = Util.str(e, Keys.ID);
                names.put(conn, Util.str(e, Keys.NAME));
                jobs.add(Util.obj(QueueKeys.ID, jobId(rid, cid), QueueKeys.QUEUE, conn, QueueKeys.KIND, KIND,
                        QueueKeys.WHERE, Util.truthy(e, "online") ? QueueKeys.ONLINE : QueueKeys.MAC, QueueKeys.NAME, label + " voice",
                        QueueKeys.TITLE, title, QueueKeys.LINK, "/" + project + "/" + rid, REEL, rid, CLIP, cid));
            }
        }
        long batch = jobs.size() + lines.jobsWhere(REEL, rid).stream().filter(j -> !jobs.stream().anyMatch(x -> Util.str(x, QueueKeys.ID).equals(Util.str(j, QueueKeys.ID)))).count();
        List<Object> added = new ArrayList<>();
        for (Map<String, Object> j : jobs) {
            j.put(BATCH, batch);
            Response r = lines.add(j, names.get(Util.str(j, QueueKeys.QUEUE)));
            if (r.status() == 200) added.add(Util.obj(Keys.ID, Util.str(j, CLIP), Keys.NAME, Util.str(j, QueueKeys.NAME)));
            else refused.add(Util.obj(Keys.ID, Util.str(j, CLIP), Keys.NAME, Util.str(j, QueueKeys.NAME), Keys.ERROR, Util.map(r.body()).get(Keys.ERROR)));
        }
        lines.holdWhere(REEL, rid, false);   // Start again after a Pause lets them go too
        changed.run();
        return Response.ok(Util.obj("queued", added, "refused", refused));
    }

    /** Pause or resume a video's voices (what is made is kept; a voice being made finishes). */
    public Response pause(String rid, boolean paused) {
        int n = lines.holdWhere(REEL, rid, paused);
        return Response.ok(Util.obj(Keys.OK, true, "jobs", n));
    }

    /** Cancel a video's voices still waiting (the ones made stay on their scenes). */
    public Response cancel(String rid) {
        int n = lines.skipWhere(REEL, rid);
        changed.run();
        return Response.ok(Util.obj(Keys.OK, true, "jobs", n));
    }

    /** How a video's voices go: done of asked, waiting, held, failed (with why), and each line's news (next at, daily limit). */
    public Response progress(String rid) {
        List<Map<String, Object>> js = lines.jobsWhere(REEL, rid);
        long batch = 0, waiting = 0, held = 0, failed = 0, working = 0;
        List<Object> fails = new ArrayList<>();
        Set<String> qs = new LinkedHashSet<>();
        for (Map<String, Object> j : js) {
            batch = Math.max(batch, (long) Util.num(j, BATCH));
            String st = Util.str(j, QueueKeys.STATE);
            if (st.equals(QueueKeys.FAILED)) { failed++; fails.add(Util.obj(Keys.ID, Util.str(j, QueueKeys.ID), Keys.NAME, Util.str(j, QueueKeys.NAME), QueueKeys.REASON, Util.str(j, QueueKeys.REASON))); continue; }
            qs.add(Util.str(j, QueueKeys.QUEUE));
            if (Util.truthy(j, QueueKeys.HELD)) held++;
            if (st.equals(QueueKeys.QUEUED)) waiting++; else working++;
        }
        List<Object> ls = new ArrayList<>();
        Map<String, Object> listing = Util.map(lines.list().body());
        for (Object o : Util.list(listing.get(QueueKeys.QUEUES))) {
            Map<String, Object> q = Util.map(o);
            if (!qs.contains(Util.str(q, QueueKeys.ID))) continue;
            ls.add(Util.obj(QueueKeys.ID, Util.str(q, QueueKeys.ID), QueueKeys.NAME, Util.str(q, QueueKeys.NAME), QueueKeys.PAUSED, Util.truthy(q, QueueKeys.PAUSED),
                    QueueKeys.REASON, Util.str(q, QueueKeys.REASON), QueueKeys.RESUME_MS, q.get(QueueKeys.RESUME_MS), "next_at_ms", q.get("next_at_ms")));
        }
        long left = js.size() - failed;
        long done = Math.max(0, batch - js.size());
        return Response.ok(Util.obj("asked", batch, "done", done, "left", left, "waiting", waiting, "working", working, "held", held,
                "failed", failed, "failures", fails, "queues", ls, "now_ms", Clock.now()));
    }

    /** How many of a video's voices still wait or are being made (for the build line). */
    public int waitingFor(String rid) {
        int n = 0;
        for (Map<String, Object> j : lines.jobsWhere(REEL, rid)) if (!Util.str(j, QueueKeys.STATE).equals(QueueKeys.FAILED)) n++;
        return n;
    }

    @SuppressWarnings("try")   // the turn is held while the voice is made: builds wait for it
    @Override public Outcome run(Map<String, Object> job, BooleanSupplier skipped) throws InterruptedException {
        String rid = Util.str(job, REEL), cid = Util.str(job, CLIP), conn = Util.str(job, QueueKeys.QUEUE);
        try {
            synchronized (Store.LOCK) {
                Map<String, Object> reel = Store.REELS.get(rid);
                Map<String, Object> clip = reel == null ? null : Records.findClip(reel, cid);
                if (clip == null) return Outcome.dropped("its scene was deleted");
                if (due(reel, clip) == null) return Outcome.dropped("its voice is already up to date");
            }
            Response r;
            try (MacTurn.Hold turn = MacTurn.queueStep(MacTurn.VOICES, skipped)) {
                r = VoiceMaker.make(rid, cid, Util.obj(VoiceMaker.QUEUED, true, VoiceMaker.FRESH_SINCE, (long) Util.num(job, QueueKeys.ASKED_MS)), skipped);
            }
            Map<String, Object> b = Util.map(r.body());
            String err = Util.str(b, Keys.ERROR);
            if (r.status() == 200) return Outcome.done();
            if (skipped.getAsBoolean()) return Outcome.dropped("skipped");
            if (r.status() == 404) return Outcome.dropped("its scene was deleted");
            if (r.status() == 429 && Util.truthy(b, VoiceMaker.DAILY))
                return Outcome.daily(err, Limits.atDaily(Limits.effective(conn, Models.entry(conn))).equals(Limits.STOP));
            if (r.status() == 400 && err.contains("no narration")) return Outcome.dropped("its scene has no words now");
            return Outcome.failed(err.isEmpty() ? "The voice wasn't made (" + r.status() + ")." : err);
        } finally {
            changed.run();
        }
    }

    @Override public long startAt(String queue) {
        Map<String, Object> e = Models.entry(queue);
        return e == null || !Util.truthy(e, "online") ? 0 : Limits.nextAt(queue, e);
    }

    @Override public long resumeAt(String queue, long since) { return Limits.dailyResume(queue, Models.entry(queue), since); }

    @Override public Map<String, Object> notes(String queue) {
        Map<String, Object> e = Models.entry(queue);
        if (e == null || !Util.truthy(e, "online")) return Map.of();
        long at = Limits.nextAt(queue, e);
        return at > Clock.now() ? Util.obj("next_at_ms", at) : Map.of();
    }
}
