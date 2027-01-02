package pixelstudios.videos;

import pixelstudios.catalog.WarningList;
import pixelstudios.scenes.Scenes;
import pixelstudios.store.StoreSaves;
import pixelstudios.templates.SeenMovements;
import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.api.VideoKeys;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * (2027-01-02, the owner: warn when a scene goes on too long after its last words while nothing new happens, and let it
 * be trimmed in one click) The Dragging scene alert and its fix, trim-end. A scene drags when, after its last words,
 * nothing new happens for longer than the alert's limit (1.5 s; Site Settings can change it) before its ending (someone
 * going out, or its transition out). Something new is anything the page timed (SceneBeats: an action, a way in, a path,
 * a sound, a camera move, a variant change) and the title text until it has been read. A movement a viewer sees that
 * goes on all the time, or a path that goes round, is something happening to the end, so such a scene never drags.
 * Blinking, breathing and a gentle bob don't count (SeenMovements). Skipped: a scene left out, with no words, on a
 * background video, made on a video site (VideoWarnings leaves those earlier), with its voice missing, out of date or
 * to be made again, and one the page hasn't measured since it changed. The trim keeps every word, movement, sound and
 * transition: the scene ends the pad (0.5 s) after the later of its last words and its last event, with its ending after that.
 */
public final class DraggingScenes {
    private DraggingScenes() {}

    public static final String ALERT = "dragging-scene", FIX = "trim-end";

    /** What was measured: how long nothing happens (gap), the scene's length (from) and what a trim makes it (to);
     *  why (reason) it can't be trimmed, or "" when it can; still: seconds into the scene where nothing new happens from. */
    public record Drag(double gap, double from, double to, String reason, double still) {
        public boolean trims() { return reason.isEmpty(); }
    }

    /** Whether the scene drags, and by how much; null when it doesn't or can't be known. c: Model.clipOut of the scene. */
    public static Drag of(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> c) {
        if (WarningList.def(ALERT) == null) return null;   // (a configs folder of the owner's that leaves it out)
        if (Util.truthy(Util.map(clip.get(Keys.EDIT)), Keys.SKIP) || Util.truthy(Util.map(clip.get(Keys.BG)), Keys.VIDEO)) return null;
        if (AudioMix.scenesSilent(reel) || Util.truthy(c, VideoKeys.VOICE_MISSING) || Util.truthy(c, VideoKeys.VOICE_STALE) || Util.truthy(clip, Keys.VOICE_REMAKE)) return null;
        double words = wordsEnd(clip);
        if (words <= 0 || movesToTheEnd(clip)) return null;
        Map<String, Object> b = SceneBeats.fresh(reel, clip);
        if (b == null) return null;
        double length = Util.num(b, "length"), hold = Math.min(length, Util.num(b, "hold")), tail = length - hold;
        double read = Util.num(b, "text_words") > 0 ? Util.num(b, "text_at") + Util.num(b, "text_words") / Math.max(0.5, WarningList.limit(ALERT, "read_words", 3)) : 0;
        double end = Math.max(words, Math.max(Util.num(b, "last"), read)), gap = hold - end;
        if (gap <= WarningList.limit(ALERT, "seconds", 1.5)) return null;
        double to = Math.max(0.5, Math.ceil((end + WarningList.limit(ALERT, "pad", 0.5) + tail) * 10 - 1e-6) / 10);
        String why = to >= length - 0.05 ? "the time it keeps after its last words and its ending fill that stretch" : "";
        return new Drag(Math.round(gap * 10) / 10.0, Math.round(length * 10) / 10.0, to, why, end);
    }

    /** The warning as the alerts lists have it, with its fix when it can be trimmed. */
    public static Map<String, Object> warning(Drag d) {
        Map<String, Object> w = d.trims() ? WarningList.warn(ALERT, "trim", "gap", d.gap(), "from", d.from(), "to", d.to())
                : WarningList.warn(ALERT, "no_trim", "gap", d.gap(), "reason", d.reason());
        if (d.trims()) w.put("fix", Util.obj(Keys.ID, FIX, "from", d.from(), "to", d.to()));
        return w;
    }

    /** Where its last words end, seconds into the scene: its voice's last word (or the voice's end when its words aren't
     *  timed), then each voice piece after it where the page placed it (voice_times), else one after another. 0: no words. */
    static double wordsEnd(Map<String, Object> clip) {
        Map<String, Object> v = Util.map(clip.get(Keys.VOICE));
        double end = said(v, 0), chain = Util.num(v, Keys.DURATION) > 0 ? Util.num(v, Keys.DURATION) + 0.15 : 0;
        Map<String, Double> at = new LinkedHashMap<>();
        for (Map<String, Object> x : Util.maps(clip.get(Keys.VOICE_TIMES))) at.put(Util.str(x, Keys.AUDIO), Util.num(x, Keys.AT));
        for (Map<String, Object> p : Util.maps(clip.get(Keys.VOICE_MORE))) {
            double start = at.containsKey(Util.str(p, Keys.AUDIO)) ? at.get(Util.str(p, Keys.AUDIO)) : chain + Math.max(0, Util.num(p, Keys.OFFSET));
            end = Math.max(end, said(p, start));
            chain = start + Util.num(p, Keys.DURATION);
        }
        return end;
    }

    /** Where a voice's words end (its timed words, else its length), from start. */
    private static double said(Map<String, Object> voice, double start) {
        List<Map<String, Object>> w = Util.maps(voice.get(Keys.WORDS));
        double last = w.isEmpty() ? Util.num(voice, Keys.DURATION) : Util.num(w.get(w.size() - 1), Keys.END);
        return last > 0 ? start + last : 0;
    }

    /** Someone in it keeps doing something a viewer sees all the time, or goes round a path. */
    static boolean movesToTheEnd(Map<String, Object> clip) {
        Map<String, Object> cast = Util.map(clip.get(Keys.CAST));
        List<Map<String, Object>> people = Util.maps(cast.get(Keys.CHARACTERS));
        int shown = Math.min(people.size(), Util.list(Util.map(clip.get(Keys.IMAGES)).get(Keys.CHARACTERS)).size());   // only those on screen
        List<Map<String, Object>> all = new java.util.ArrayList<>(people.subList(0, shown));
        all.addAll(Util.maps(Util.map(cast.get(Keys.THINGS)).get(Keys.ITEMS)));
        for (Map<String, Object> m : all) {
            for (Object mv : Util.list(m.get(Keys.MOVES))) if (SeenMovements.seen(String.valueOf(mv))) return true;
            String mode = Util.str(Util.map(m.get(Keys.PATH)), Keys.MODE);
            if ((mode.equals("loop") || mode.equals("pingpong")) && SeenMovements.travels(m)) return true;
        }
        return false;
    }

    /** Trims it when it still drags (checked again now): {id, from, to, was (its length as saved), auto (it was automatic)}, else {id, reason}. */
    public static Map<String, Object> trim(Map<String, Object> reel, Map<String, Object> clip) {
        String id = Util.str(clip, Keys.ID);
        Drag d = of(reel, clip, Model.clipOut(reel, clip));
        if (d == null) return Util.obj(Keys.ID, id, "reason", "it doesn't drag now (or it changed since it was measured: open its video again)");
        if (!d.trims()) return Util.obj(Keys.ID, id, "reason", d.reason());
        boolean auto = Util.truthy(clip, Keys.LENGTH_AUTO);
        double was = clip.get(Keys.LENGTH) instanceof Number n ? n.doubleValue() : d.from();
        set(reel, clip, d.to(), false);
        return Util.obj(Keys.ID, id, "from", d.from(), "to", d.to(), "was", was, "auto", auto);
    }

    /** Sets a scene's length the way a change of its length does (Scenes.applyScene: it is made again at the next build,
     *  and it no longer follows its voice), or puts it back (the undo of a trim: auto, it follows its voice again). */
    public static void set(Map<String, Object> reel, Map<String, Object> clip, double length, boolean auto) {
        Scenes.applyScene(clip, Util.obj(Keys.LENGTH, length));
        if (auto) clip.put(Keys.LENGTH_AUTO, true);
        StoreSaves.saveClip(reel, clip);
    }
}
