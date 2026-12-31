package pixelstudios.addons.audiobridge.service;

import pixelstudios.addons.audiobridge.api.AudioBridgeKeys;
import pixelstudios.addons.audiobridge.cuts.BeatCuts;
import pixelstudios.addons.audiobridge.cuts.SceneTimes;
import pixelstudios.addons.audiobridge.dao.BeatStore;
import pixelstudios.http.Response;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Cutting a video's scenes to a song (/api/audio-bridge/videos/&lt;video&gt;). What it saves is ordinary: each scene's
 * Length, the song as one of the video's music tracks, and two named marks on each scene (the song's beats and strong
 * beats, from the scene's start). A studio without this add-on plays and builds the video the same. Every change
 * answers what was there before, so the page can undo it in one step.
 */
public final class VideoCuts {
    private VideoCuts() {}

    /** The video as the strip draws it: its setting, its scenes on the song, the song's beats in the part, and warnings. */
    public static Response status(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            Map<String, Object> s = reel.get(AudioBridgeKeys.VIDEO_FIELD) instanceof Map<?, ?> m ? Util.map(m) : null;
            Map<String, Object> out = Util.obj(AudioBridgeKeys.VIDEO_FIELD, s, "scenes", scenes(reel, s));
            if (s == null) return Response.ok(out);
            String song = Util.str(s, AudioBridgeKeys.AUDIO);
            Map<String, Object> kept = BeatStore.read(song);
            out.put("song", Store.AUDIO.containsKey(song) ? Util.obj(Keys.ID, song, Keys.NAME, Util.str(Store.AUDIO.get(song), Keys.NAME), Keys.DURATION, Util.num(Store.AUDIO.get(song), Keys.DURATION)) : null);
            if (kept != null) {
                out.put(AudioBridgeKeys.BEATS, list(part(kept, AudioBridgeKeys.BEATS, s)));
                out.put(AudioBridgeKeys.STRONG, list(part(kept, AudioBridgeKeys.STRONG, s)));
                out.put("changed", !Util.str(kept, AudioBridgeKeys.MADE).equals(Util.str(s, AudioBridgeKeys.BEATS_MADE)));
            } else out.put("no_beats", true);
            out.put("other_music", SongMusic.others(reel, song));
            return Response.ok(out);
        }
    }

    /**
     * Cuts the video to the song: {audio, from, to?, bar?, snap?, lengths?: {scene: seconds}, keep?: [scene], replace?}.
     * Without lengths, each scene's end moves to the nearest beat (strong beats with snap "strong"; none with "off") that
     * leaves room for its voice.
     */
    public static Response cut(String rid, Map<String, Object> body) {
        Map<String, Object> clean = body == null ? null : Util.map(body);
        String bad = clean == null ? "Send {audio, from}." : Setting.error(Util.obj(AudioBridgeKeys.AUDIO, clean.get(AudioBridgeKeys.AUDIO), AudioBridgeKeys.FROM, clean.getOrDefault(AudioBridgeKeys.FROM, 0.0),
                AudioBridgeKeys.TO, clean.get(AudioBridgeKeys.TO), AudioBridgeKeys.BAR, clean.get(AudioBridgeKeys.BAR), AudioBridgeKeys.SNAP, clean.get(AudioBridgeKeys.SNAP)));
        if (bad != null) return Response.err(400, bad);
        Map<String, Object> s = Setting.clean(clean);
        String song = Util.str(s, AudioBridgeKeys.AUDIO);
        Map<String, Object> kept = BeatStore.read(song);
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            if (!Store.AUDIO.containsKey(song)) return Response.err(404, "No such song.");
            if (kept == null) return Response.err(400, "Find the song's beats first.");
            List<String> others = SongMusic.others(reel, song);
            if (!others.isEmpty() && !Util.truthy(clean, "replace")) return Response.err(409, "This video already has music: " + String.join(", ", others) + ". Use the song in its place?");
            double total = Util.num(Store.AUDIO.get(song), Keys.DURATION);
            if (Util.num(s, AudioBridgeKeys.FROM) >= total - 1) return Response.err(400, "The part starts after the song ends.");
            String why = lengthsError(clean.get("lengths"));
            if (why != null) return Response.err(400, why);
            Map<String, Object> before = CutSnapshot.take(reel);
            s.put(AudioBridgeKeys.BEATS_MADE, Util.str(kept, AudioBridgeKeys.MADE));
            List<SceneTimes.Scene> list = SceneTimes.of(reel);
            PutBack.remember(reel, s);
            double[] lengths = SceneTimes.lengths(list);
            boolean[] keep = keepOf(list, clean.get("keep"));
            long[] frames;
            if (clean.get("lengths") instanceof Map<?, ?> given) {
                frames = new long[list.size()];
                for (int i = 0; i < list.size(); i++) {
                    Object v = Util.map(given).get(list.get(i).id());
                    frames[i] = keep[i] || !(v instanceof Number n) ? BeatCuts.frames(lengths[i]) : Math.max(BeatCuts.SHORTEST, BeatCuts.frames(n.doubleValue()));
                }
            } else {
                String snap = Util.str(s, AudioBridgeKeys.SNAP);
                double[] beats = part(kept, snap.equals(AudioBridgeKeys.SNAP_STRONG) ? AudioBridgeKeys.STRONG : AudioBridgeKeys.BEATS, s);
                frames = snap.equals(AudioBridgeKeys.SNAP_OFF) ? java.util.Arrays.stream(lengths).mapToLong(BeatCuts::frames).toArray() : BeatCuts.snap(lengths, keep, beats, SceneTimes.least(list));
            }
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i).fixed()) continue;
                Map<String, Object> c = pixelstudios.store.Records.findClip(reel, list.get(i).id());
                double secs = BeatCuts.seconds(frames[i]);
                if (c.get(Keys.LENGTH) instanceof Number n && Math.abs(n.doubleValue() - secs) < 1e-6) continue;
                c.put(Keys.LENGTH, secs);
                c.remove(Keys.LENGTH_AUTO);
                StoreSaves.saveClip(reel, c);
            }
            SongMusic.use(reel, song, Util.num(s, AudioBridgeKeys.FROM), Util.num(s, AudioBridgeKeys.TO));
            reel.put(AudioBridgeKeys.VIDEO_FIELD, s);
            if (Util.truthy(reel, Keys.FINAL)) reel.put(Keys.FINAL_STALE, true);
            writeMarks(reel, s, kept);
            StoreSaves.saveReel(reel);
            return Response.ok(Util.obj("before", before, "scenes", scenes(reel, s)));
        }
    }

    /**
     * Suggested lengths, saved nowhere: {every: 0 (each end to its nearest beat)|1|2|4|8 beats, shortest: seconds, keep:
     * [scene], and optionally audio, from, to, snap (2026-12-31): a song and part not used yet, to see before deciding}.
     * Every scene is left at least as long as its voice needs. Answers the lengths, and the beats they were worked out on.
     */
    public static Response suggest(String rid, Map<String, Object> body) {
        int every = (int) Util.num(body, "every");
        double shortest = body.get("shortest") == null ? 1.5 : Util.num(body, "shortest");
        if (!List.of(0, 1, 2, 4, 8).contains(every) || Util.num(body, "every") != every) return Response.err(400, "every is 0 (the nearest beat), 1, 2, 4 or 8 beats");
        if (shortest < 0.5 || shortest > 60) return Response.err(400, "shortest is 0.5 to 60 seconds");
        String bad = body.get(AudioBridgeKeys.AUDIO) == null ? null : Setting.error(body);
        if (bad != null) return Response.err(400, bad);
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            Map<String, Object> s = body.get(AudioBridgeKeys.AUDIO) != null ? Setting.clean(body) : reel.get(AudioBridgeKeys.VIDEO_FIELD) instanceof Map<?, ?> m ? Util.map(m) : null;
            Map<String, Object> kept = s == null ? null : BeatStore.read(Util.str(s, AudioBridgeKeys.AUDIO));
            if (kept == null) return Response.err(400, "Choose a song and use its beats first.");
            List<SceneTimes.Scene> list = SceneTimes.of(reel);
            double[] all = part(kept, AudioBridgeKeys.BEATS, s), strong = part(kept, AudioBridgeKeys.STRONG, s);
            boolean[] keep = keepOf(list, body.get("keep"));
            long[] frames = every == 0 ? BeatCuts.snap(SceneTimes.lengths(list), keep, Util.str(s, AudioBridgeKeys.SNAP).equals(AudioBridgeKeys.SNAP_STRONG) ? strong : all, SceneTimes.least(list))
                    : BeatCuts.suggest(SceneTimes.lengths(list), keep, all, every, shortest, SceneTimes.least(list));
            Map<String, Object> lengths = new LinkedHashMap<>();
            for (int i = 0; i < list.size(); i++) lengths.put(list.get(i).id(), BeatCuts.seconds(frames[i]));
            return Response.ok(Util.obj("lengths", lengths, AudioBridgeKeys.BEATS, list(all), AudioBridgeKeys.STRONG, list(strong)));
        }
    }

    /** Puts back what a change answered as before (Undo). */
    public static Response restore(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            String bad = CutSnapshot.error(reel, body.get("before"));
            if (bad != null) return Response.err(400, bad);
            Map<String, Object> before = CutSnapshot.take(reel);
            CutSnapshot.restore(reel, Util.map(body.get("before")));
            return Response.ok(Util.obj("before", before));
        }
    }

    /** Turns the strip off: the video keeps its music and marks, and the scenes their lengths; {put_back: true} puts back the lengths from before the song. */
    public static Response off(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            Map<String, Object> before = CutSnapshot.take(reel);
            if (body != null && Util.truthy(body, "put_back") && reel.get(AudioBridgeKeys.VIDEO_FIELD) instanceof Map<?, ?> m) {
                Map<String, Object> s = Util.map(m), kept = BeatStore.read(Util.str(s, AudioBridgeKeys.AUDIO));
                PutBack.lengths(reel, s);
                if (kept != null) writeMarks(reel, s, kept);
            }
            if (reel.remove(AudioBridgeKeys.VIDEO_FIELD) != null) StoreSaves.saveReel(reel);
            return Response.ok(Util.obj("before", before));
        }
    }

    /** Writes each scene's marks again from where it now starts (after a reorder or a length change); saves only what changed. */
    public static Response marks(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Response.err(404, "No such video.");
            Map<String, Object> s = reel.get(AudioBridgeKeys.VIDEO_FIELD) instanceof Map<?, ?> m ? Util.map(m) : null;
            Map<String, Object> kept = s == null ? null : BeatStore.read(Util.str(s, AudioBridgeKeys.AUDIO));
            return Response.ok(Util.obj("changed", kept != null && writeMarks(reel, s, kept)));
        }
    }

    // ------------------------------------------------------------ helpers (under the lock)

    /** Each scene's marks from its start; other named marks stay. True when any scene changed (and was saved). */
    static boolean writeMarks(Map<String, Object> reel, Map<String, Object> s, Map<String, Object> kept) {
        List<SceneTimes.Scene> list = SceneTimes.of(reel);
        double[] st = BeatCuts.starts(SceneTimes.lengths(list));
        double[] beats = part(kept, AudioBridgeKeys.BEATS, s), strong = part(kept, AudioBridgeKeys.STRONG, s);
        boolean any = false;
        for (int i = 0; i < list.size(); i++) {
            Map<String, Object> c = pixelstudios.store.Records.findClip(reel, list.get(i).id());
            Map<String, Object> was = c.get(Keys.TIME_MARKS) instanceof Map<?, ?> m ? Util.map(m) : Map.of();
            Map<String, Object> marks = new LinkedHashMap<>(was);
            double len = BeatCuts.seconds(BeatCuts.frames(list.get(i).length()));
            put(marks, AudioBridgeKeys.MARK_BEATS, AudioBridgeKeys.LABEL_BEATS, BeatCuts.inside(st[i], len, beats));
            put(marks, AudioBridgeKeys.MARK_STRONG, AudioBridgeKeys.LABEL_STRONG, BeatCuts.inside(st[i], len, strong));
            if (String.valueOf(marks).equals(String.valueOf(was))) continue;
            if (marks.isEmpty()) c.remove(Keys.TIME_MARKS); else c.put(Keys.TIME_MARKS, marks);
            StoreSaves.saveClip(reel, c);
            any = true;
        }
        return any;
    }

    static void put(Map<String, Object> marks, String name, String label, double[] times) {
        if (times.length == 0) { marks.remove(name); return; }
        marks.put(name, Util.obj(Keys.LABEL, label, Keys.TIMES, list(java.util.Arrays.copyOf(times, Math.min(times.length, pixelstudios.scenes.TimeMarks.MAX_TIMES)))));
    }

    /** The scenes as the strip draws them. */
    static List<Object> scenes(Map<String, Object> reel, Map<String, Object> s) {
        List<SceneTimes.Scene> list = SceneTimes.of(reel);
        double[] lengths = SceneTimes.lengths(list), st = BeatCuts.starts(lengths);
        Map<String, Object> kept = s == null ? null : BeatStore.read(Util.str(s, AudioBridgeKeys.AUDIO));
        List<Integer> off = kept == null ? List.of() : BeatCuts.offBeat(lengths, part(kept, AudioBridgeKeys.BEATS, s));
        List<Object> out = new ArrayList<>();
        for (int i = 0; i < list.size(); i++) {
            SceneTimes.Scene x = list.get(i);
            double len = BeatCuts.seconds(BeatCuts.frames(x.length()));
            Map<String, Object> m = Util.obj(Keys.ID, x.id(), Keys.NAME, x.name(), "start", Util.round3(st[i]), Keys.LENGTH, len, "voice", Util.round3(x.voice()), "least", Util.round3(x.least()));
            if (x.fixed()) { m.put("fixed", true); m.put("why", x.why()); }
            if (off.contains(i)) m.put("off_beat", true);
            if (x.least() > len + BeatCuts.ON_BEAT) m.put("voice_too_long", true);
            if (x.made() > 0 && Math.abs(x.made() - len) > BeatCuts.ON_BEAT) m.put("make_again", true);
            out.add(m);
        }
        return out;
    }

    /** The song's beats (or strong beats) in the video's part, as video times. */
    static double[] part(Map<String, Object> kept, String key, Map<String, Object> s) {
        double[] song = Util.list(kept.get(key)).stream().filter(Number.class::isInstance).mapToDouble((o) -> ((Number) o).doubleValue()).toArray();
        return BeatCuts.inPart(song, Util.num(s, AudioBridgeKeys.FROM), Util.num(s, AudioBridgeKeys.TO));
    }

    static boolean[] keepOf(List<SceneTimes.Scene> list, Object keep) {
        List<Object> ids = Util.list(keep);
        boolean[] out = new boolean[list.size()];
        for (int i = 0; i < out.length; i++) out[i] = list.get(i).fixed() || ids.contains(list.get(i).id());
        return out;
    }

    static String lengthsError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map<?, ?> m)) return "lengths is {scene: seconds}";
        for (Object v : m.values()) if (!(v instanceof Number n) || n.doubleValue() < 0.5 || n.doubleValue() > 600) return "a scene's length is 0.5 to 600 seconds";
        return null;
    }

    static List<Object> list(double[] a) { List<Object> out = new ArrayList<>(); for (double d : a) out.add(Util.round3(d)); return out; }
}
