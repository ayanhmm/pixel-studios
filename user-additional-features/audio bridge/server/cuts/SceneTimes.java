package pixelstudios.addons.audiobridge.cuts;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.VideoBuild;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * A video's scenes as they will be in the finished video: in order, without the ones left out at Compile, each with its
 * length. A scene's length is its own Length (or, without one, as long as its voice or words, as the page counts it). A
 * scene trimmed or sped up in its clip edit is fixed: it keeps the length its file gives, and cutting to beats leaves it
 * alone. A scene already made at another length than its own (made before its Length changed, or by a site that makes
 * clips its own length) says so in `made`, so the page can ask for it to be made again.
 */
public final class SceneTimes {
    private SceneTimes() {}

    /** One scene: its id, name, length (s), whether it's fixed and why, how long its voice is (0 without one), and the
     *  length of the file it was made as (0: not made yet). */
    public record Scene(String id, String name, double length, boolean fixed, String why, double voice, double made) {
        /** The shortest it can be with its whole voice heard (the voice starts a moment into the scene); 0 without one. */
        public double least() { return voice > 0 ? voice + VOICE_AT : 0; }
    }

    /** How far into a scene its voice starts, in seconds. */
    public static final double VOICE_AT = 0.15;

    public static List<Scene> of(Map<String, Object> reel) {
        List<Scene> out = new ArrayList<>();
        int n = 0;
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            n++;
            Map<String, Object> edit = Util.map(c.get(Keys.EDIT));
            if (Util.truthy(edit, Keys.SKIP)) continue;
            String name = Util.truthy(c, Keys.NAME) ? Util.str(c, Keys.NAME) : "Scene " + n;
            double file = Util.num(c, Keys.DURATION), own = own(c);
            boolean ready = "ready".equals(Util.str(c, Keys.STATUS)) && file > 0;
            if (ready && !edit.isEmpty()) {
                double cut = new VideoBuild.Part(null, null, file, null, edit).length(file);
                if (Math.abs(cut - file) > BeatCuts.ON_BEAT) { out.add(new Scene(Util.str(c, Keys.ID), name, cut, true, "trimmed in its clip edit", heard(reel, c), cut)); continue; }
            }
            out.add(new Scene(Util.str(c, Keys.ID), name, own, false, "", heard(reel, c), ready ? file : 0));
        }
        return out;
    }

    /** Its Length, else as long as its voice (with a little after), else its words, else 5 s (the page's sceneSecs). */
    static double own(Map<String, Object> c) {
        if (c.get(Keys.LENGTH) instanceof Number l && l.doubleValue() > 0) return l.doubleValue();
        double v = Util.num(Util.map(c.get(Keys.VOICE)), Keys.DURATION), more = 0;
        for (Map<String, Object> x : Util.maps(c.get(Keys.VOICE_MORE))) more += Math.max(0, Util.num(x, Keys.OFFSET)) + Util.num(x, Keys.DURATION);
        if (v > 0 || more > 0) return Math.round(((v > 0 ? v + 0.15 : 0) + more + 0.65) * 10) / 10.0;
        String words = Util.str(c, Keys.NARRATION).isBlank() ? Util.str(c, "caption_text") : Util.str(c, Keys.NARRATION);
        long w = java.util.Arrays.stream(words.strip().split("\\s+")).filter((s) -> !s.isEmpty()).count();
        return w > 0 ? Math.min(60, Math.max(3, Math.round((w / 2.5 + 1.2) * 10) / 10.0)) : 5;
    }

    /** The voice a cut may not go into: none in a video whose scenes keep silent (2026-12-31). */
    private static double heard(Map<String, Object> reel, Map<String, Object> c) { return AudioMix.scenesSilent(reel) ? 0 : voice(c); }

    /** How long its voice lasts from the scene's start: the first voice and the pieces after it. */
    static double voice(Map<String, Object> c) {
        double v = Util.num(Util.map(c.get(Keys.VOICE)), Keys.DURATION), more = 0;
        for (Map<String, Object> x : Util.maps(c.get(Keys.VOICE_MORE))) more += Math.max(0, Util.num(x, Keys.OFFSET)) + Util.num(x, Keys.DURATION);
        return v + more;
    }

    public static double[] least(List<Scene> s) { return s.stream().mapToDouble(Scene::least).toArray(); }
    public static double[] lengths(List<Scene> s) { return s.stream().mapToDouble(Scene::length).toArray(); }
}
