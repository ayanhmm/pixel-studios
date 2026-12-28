package pixelstudios.videos;

import pixelstudios.config.Config;
import pixelstudios.store.Records;
import pixelstudios.store.Store;
import pixelstudios.templates.TemplateScene;
import pixelstudios.util.Keys;
import pixelstudios.util.Probe;
import pixelstudios.util.Util;
import pixelstudios.videos.api.VideoKeys;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The music of a video's Audio cards (2026-12-28): a card with a track plays it under its scenes, at the card's volume and
 * fades, quieter while a voice speaks if it says so. Never two musics at once: a video with music of its own (background music,
 * a music sound track, or its project's music) keeps that, and its cards stay silent. A card without a track plays nothing.
 */
public final class SceneMusic {
    /** How far the music goes down while a voice speaks (to 40 %, about 8 dB), and how fast it goes and comes back (seconds). */
    static final double DOWN = 0.6, DOWN_IN = 0.25, BACK_IN = 0.5;

    private record Piece(String id, double volume, boolean duck, double fade, double from, double to) {
        boolean same(Piece o) { return id.equals(o.id) && volume == o.volume && duck == o.duck && fade == o.fade; }
    }

    /** What music the video has besides its cards: "background", "tracks", "project" or "" (none: the cards are heard). */
    public static String other(Map<String, Object> reel) {
        if (Store.AUDIO.containsKey(Util.str(Util.map(reel.get(Keys.BACKGROUND_MUSIC)), Keys.ID))) return "background";
        Map<String, Object> audio = AudioMix.audioFor(Records.project(reel), reel);
        for (Map<String, Object> t : Util.maps(audio == null ? null : audio.get(Keys.TRACKS))) {
            Map<String, Object> a = Store.AUDIO.get(Util.str(t, Keys.ID));
            if (a != null && !List.of("effect", "voice").contains(Util.str(a, Keys.KIND))) return Util.truthy(audio, VideoKeys.FROM_PROJECT) ? "project" : "tracks";
        }
        return "";
    }

    /** A scene's card when it has a track that is still there, else null. */
    private static Piece piece(Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> eff, double from, double to) {
        Map<String, Object> card = TemplateScene.sound(reel, clip, eff), v = Util.map(card == null ? null : card.get(Keys.VALUES));
        String id = Util.str(v, Keys.TRACK);
        if (id.isEmpty() || !Store.AUDIO.containsKey(id)) return null;
        return new Piece(id, Util.num(v, Keys.VOLUME), !"no".equals(Util.str(v, "duck")), Util.num(v, "fade"), from, to);
    }

    /** What the cards add to the video, in words two of which can be compared; "" when they add nothing. */
    public static String said(Map<String, Object> reel) {
        if (!other(reel).isEmpty()) return "";
        Map<String, Object> eff = Records.effective(Records.project(reel), reel);
        StringBuilder b = new StringBuilder();
        boolean any = false;
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS))) {
            Piece p = piece(reel, c, eff, 0, 0);
            any |= p != null;
            b.append(Util.str(c, Keys.ID)).append('=').append(p == null ? "" : p.id + "," + p.volume + "," + p.duck + "," + p.fade).append(';');
        }
        return any ? b.toString() : "";
    }

    /** True when the finished video should be compiled again: it changed, or its cards' music did (a card, a template or a
     *  setting above it may be what changed, so this is worked out when asked). */
    public static boolean outOfDate(Map<String, Object> reel) {
        return Util.truthy(reel, Keys.FINAL_STALE) || Util.truthy(reel, Keys.FINAL) && !said(reel).equals(Util.str(reel, VideoKeys.FINAL_MUSIC));
    }

    /** The video's sound with its cards' music, at the scenes as they are joined (their order, trims and speed). Scenes in a row
     *  with the same card settings are one piece; across: other pieces that touch fade into each other (else each ends at the cut). */
    public static Map<String, Object> withCards(Map<String, Object> audio, Map<String, Object> reel, List<Map<String, Object>> clips, List<VideoBuild.Part> parts, boolean across) {
        if (!other(reel).isEmpty()) return audio;
        Map<String, Object> eff = Records.effective(Records.project(reel), reel);
        List<Piece> runs = new ArrayList<>();
        double at = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            VideoBuild.Part part = parts.get(i);
            double to = at + part.length(part.duration() > 0 ? part.duration() : Math.max(0.1, Probe.duration(part.src())));
            Piece p = piece(reel, clips.get(i), eff, at, to), last = runs.isEmpty() ? null : runs.get(runs.size() - 1);
            if (p != null && last != null && last.to == p.from && last.same(p)) runs.set(runs.size() - 1, new Piece(p.id, p.volume, p.duck, p.fade, last.from, to));
            else if (p != null) runs.add(p);
            at = to;
        }
        if (runs.isEmpty()) return audio;
        List<Map<String, Object>> tracks = new ArrayList<>(Util.maps(audio == null ? null : audio.get(Keys.TRACKS)));
        List<double[]> spoken = spoken(tracks);
        double offset = 0, startWas = 0;
        for (int i = 0; i < runs.size(); i++) {
            Piece p = runs.get(i), before = i > 0 && runs.get(i - 1).to == p.from ? runs.get(i - 1) : null, after = i + 1 < runs.size() && runs.get(i + 1).from == p.to ? runs.get(i + 1) : null;
            double in = before == null || !across ? 0 : shared(before, p), out = after == null || !across ? 0 : shared(p, after);
            double start = p.from - in / 2, end = p.to + out / 2;
            // the same track at other settings goes on from where it was
            offset = before != null && before.id.equals(p.id) ? (offset + start - startWas) % length(p.id) : 0;
            startWas = start;
            boolean goesOn = after != null && after.id.equals(p.id) && !across, wentOn = before != null && before.id.equals(p.id) && !across;
            Map<String, Object> t = Util.obj(Keys.ID, p.id, Keys.VOLUME, p.volume, Keys.START, start, Keys.END, end, Keys.OFFSET, offset, Keys.LOOP, true,
                    Keys.FADE_IN, wentOn ? 0.0 : in > 0 ? in : p.fade, Keys.FADE_OUT, goesOn ? 0.0 : out > 0 ? out : p.fade, VideoKeys.CARD, true, VideoKeys.CARD_DUCK, p.duck);
            List<Object> quiet = new ArrayList<>();
            if (p.duck) for (double[] s : spoken) if (s[1] > start && s[0] < end) quiet.add(List.of(Util.round3(s[0] - start), Util.round3(s[1] - start)));
            if (!quiet.isEmpty()) t.put(VideoKeys.QUIET_AT, quiet);
            tracks.add(t);
        }
        Map<String, Object> out = new LinkedHashMap<>(audio == null ? Util.obj(Keys.CLIP_VOLUME, 100.0) : audio);
        out.put(Keys.TRACKS, tracks);
        return out;
    }

    /** How long two pieces that touch are heard together: the shorter of their fades, at most half of either. */
    private static double shared(Piece a, Piece b) { return Math.min(Math.min(a.fade, b.fade), Math.min(a.to - a.from, b.to - b.from) / 2); }

    private static double length(String id) {
        Map<String, Object> a = Store.AUDIO.get(id);
        return Util.num(a, Keys.DURATION) > 0 ? Util.num(a, Keys.DURATION) : Math.max(0.1, Probe.duration(Config.ud().resolve(Util.str(a, Keys.FILE))));
    }

    /** When a voice is heard in the finished video, short pauses included. */
    private static List<double[]> spoken(List<Map<String, Object>> tracks) {
        List<double[]> all = new ArrayList<>(), out = new ArrayList<>();
        for (Map<String, Object> t : tracks) {
            String id = Util.str(t, Keys.ID);
            if (!Store.AUDIO.containsKey(id) || !(Util.truthy(t, Keys.VOICE) || "voice".equals(Util.str(Store.AUDIO.get(id), Keys.KIND)))) continue;
            double start = Util.num(t, Keys.START), end = start + Math.max(0.1, length(id) - Util.num(t, Keys.OFFSET));
            all.add(new double[]{start, Util.num(t, Keys.END) > start ? Math.min(end, Util.num(t, Keys.END)) : end});
        }
        all.sort((a, b) -> Double.compare(a[0], b[0]));
        for (double[] s : all) {
            double[] last = out.isEmpty() ? null : out.get(out.size() - 1);
            if (last != null && s[0] - last[1] < DOWN_IN + BACK_IN + 0.05) last[1] = Math.max(last[1], s[1]); else out.add(s);
        }
        return out;
    }

    /** The filter that lowers a card's music while a voice speaks (",volume=…"), or "". */
    static String quieter(Map<String, Object> track) {
        StringBuilder b = new StringBuilder();
        for (Object o : Util.list(track.get(VideoKeys.QUIET_AT))) {
            List<Object> s = Util.list(o);
            if (s.size() == 2 && s.get(0) instanceof Number from && s.get(1) instanceof Number to)
                b.append(String.format(Locale.ROOT, "%sclip(min((t-%.3f)/%.2f+1,(%.3f-t)/%.2f+1),0,1)", b.isEmpty() ? "" : "+", from.doubleValue(), DOWN_IN, to.doubleValue(), BACK_IN));
        }
        return b.isEmpty() ? "" : String.format(Locale.ROOT, ",volume='1-%.2f*(%s)':eval=frame", DOWN, b);
    }
}
