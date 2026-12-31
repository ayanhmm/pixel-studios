package pixelstudios.addons.filmeditor.reel;

import pixelstudios.util.Keys;
import pixelstudios.util.Util;
import pixelstudios.util.Probe;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.store.Records;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Media;
import pixelstudios.videos.VideoBuild;
import pixelstudios.config.Config;
import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** The voices of a video as pieces on the editor's tracks. */
public final class FilmReelVoices {
    private FilmReelVoices() {}

    /** One voice of a scene: its key (scene, which voice, its audio), its audio, where it starts (seconds into the scene's
     *  piece, as Compile mixes it) and how long it plays. fits is false for a piece that starts outside its scene's
     *  piece (after its end, or in a part trimmed off): Compile leaves it out, so it's only in the bin's 🎙 Voices. */
    public record Voc(String key, String cid, String audio, double t, double len, boolean fits) {
        Voc(String key, String cid, String audio, double t, double len) { this(key, cid, audio, t, len, true); }
    }
    /** (2026-12-08) Every voice of each ready scene: its own voice, and its voice pieces after it (where the page timed
     *  them, voice_times; a scene the page hasn't timed yet has them one after another, as the page counts a scene that
     *  isn't drawn from a template). As Library.withVoices places them, except a voice used again is kept too. */
    public static List<Voc> voices(List<Map<String, Object>> ready, List<VideoBuild.Part> parts) {
        List<Voc> out = new ArrayList<>();
        for (int i = 0; i < ready.size() && i < parts.size(); i++) {
            Map<String, Object> c = ready.get(i);
            VideoBuild.Part p = parts.get(i);
            String cid = Util.str(c, Keys.ID);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            Map<String, Object> v = Util.map(c.get(Keys.VOICE)), a = Store.AUDIO.get(Util.str(v, Keys.AUDIO));
            if (a != null) { double t = Math.min(0.15, len / 4); out.add(new Voc(cid + ":v:" + Util.str(a, Keys.ID), cid, Util.str(a, Keys.ID), t, Math.min(FilmReelDocument.audioLen(a), len - t))); }
            List<Map<String, Object>> times = Util.maps(c.get(Keys.VOICE_TIMES));
            if (times.isEmpty() && !Util.maps(c.get(Keys.VOICE_MORE)).isEmpty()) {   // not timed by the page yet: one after another
                times = new ArrayList<>();
                double end = Util.num(v, Keys.DURATION) > 0 ? Util.num(v, Keys.DURATION) + 0.15 : 0;
                for (Map<String, Object> x : Util.maps(c.get(Keys.VOICE_MORE))) {
                    double off = Util.num(x, Keys.OFFSET), st = "start".equals(Util.str(x, Keys.START)) ? Math.max(0, off) : end + Math.max(0, off);
                    end = st + Util.num(x, Keys.DURATION);
                    times.add(Util.obj(Keys.AUDIO, Util.str(x, Keys.AUDIO), Keys.AT, st));
                }
            }
            int k = 0;
            for (Map<String, Object> x : times) {
                Map<String, Object> pa = Store.AUDIO.get(Util.str(x, Keys.AUDIO));
                k++;
                if (pa == null) continue;
                double t = (Util.num(x, Keys.AT) - p.start()) / p.speed();
                if (t < 0 || t > len - 0.05) { out.add(new Voc(cid + ":m" + k + ":" + Util.str(pa, Keys.ID), cid, Util.str(pa, Keys.ID), t, FilmReelDocument.audioLen(pa), false)); continue; }   // (owner: show all the voices) listed, not placed
                out.add(new Voc(cid + ":m" + k + ":" + Util.str(pa, Keys.ID), cid, Util.str(pa, Keys.ID), t, Math.min(FilmReelDocument.audioLen(pa), len - t)));
            }
        }
        return out;
    }
    static Map<String, Object> voiceItem(Voc v, double at, String track, double vol) {
        Map<String, Object> a = Store.AUDIO.get(v.audio());
        return Util.obj(Keys.ID, "it-" + Util.hex(4), Keys.TRACK, track, Keys.SRC, Util.obj(Keys.AUDIO, v.audio()), Keys.NAME, Util.str(a, Keys.NAME), Keys.AT, Util.round3(at), FilmEditorKeys.IN, 0.0,
                FilmEditorKeys.LEN, Util.round3(Math.max(0.05, v.len())), Keys.SPEED, 1.0, Keys.VOLUME, vol, Keys.FADE_IN, 0.0, Keys.FADE_OUT, 0.05, Keys.LOOP, false, Keys.ROLE, "voice", FilmEditorKeys.SRC_LEN, Util.round3(FilmReelDocument.audioLen(a)));
    }
    /** (2026-12-08) The voices the video has now that were never in this edit (made, uploaded or added after it was
     *  opened): put in once, where Compile puts them next to their scene's piece, on a voice track free there. An edit
     *  from before voices_seen counts a voice as in it when its audio is anywhere on the timeline. Under the lock. */
    public static void addVoices(Map<String, Object> doc, Map<String, Object> reel, List<Object> notes) {
        if (AudioMix.scenesSilent(reel)) return;   // (2026-12-31) not heard in this video: put in once that is switched off
        Map<String, Object> project = Records.project(reel);
        List<Map<String, Object>> ready = FilmReelDocument.ready(reel);
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready) parts.add(new VideoBuild.Part(Config.ud().resolve(Util.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), Util.num(c, Keys.DURATION), Brand.effective(project, reel, c), Util.map(c.get(Keys.EDIT))));
        List<Voc> vs = voices(ready, parts);
        boolean known = doc.get(FilmEditorKeys.VOICES_SEEN) instanceof List;
        Set<String> seen = new HashSet<>(), onIt = new HashSet<>();
        for (Object o : Util.list(doc.get(FilmEditorKeys.VOICES_SEEN))) seen.add(String.valueOf(o));
        for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) onIt.add(Util.str(Util.map(it.get(Keys.SRC)), Keys.AUDIO));
        double vol = Records.effective(project, reel).get(Keys.VOICE_VOLUME) instanceof Number n ? n.doubleValue() : 100;
        int added = 0;
        for (Voc v : vs) {
            if (!v.fits() || (known ? seen.contains(v.key()) : onIt.contains(v.audio()))) continue;
            Map<String, Object> scene = null;   // its scene's piece on a video track
            for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS)))
                if (v.cid().equals(Util.str(Util.map(it.get(Keys.SRC)), Keys.SCENE)) && !Util.truthy(it, Keys.MISSING) && "video".equals(FilmTracks.kindOf(doc, Util.str(it, Keys.TRACK)))) { scene = it; break; }
            if (scene == null) continue;
            double at = Util.num(scene, Keys.AT) + (v.t() - Util.num(scene, FilmEditorKeys.IN)) / FilmExportJob.speed(scene);
            if (at < Util.num(scene, Keys.AT) - 0.01 || at > Util.num(scene, Keys.AT) + Util.num(scene, FilmEditorKeys.LEN) - 0.05) continue;   // in a part of the scene that's trimmed off
            Util.list(doc.get(Keys.ITEMS)).add(voiceItem(v, at, voiceTrack(doc), vol));
            added++;
        }
        List<Object> all = new ArrayList<>();
        for (Voc v : vs) if (v.fits()) all.add(v.key());   // one outside its scene isn't seen yet: put in once it's inside
        doc.put(FilmEditorKeys.VOICES_SEEN, all);
        if (added > 0) { FilmTracks.untangle(doc); notes.add((added == 1 ? "A voice" : added + " voices") + " the video has now " + (added == 1 ? "wasn't" : "weren't") + " in your edit: put in next to " + (added == 1 ? "its scene" : "their scenes") + " on a voice track."); }
    }
    /** The first sound track that holds voices (else named Voices…), else the first sound track. */
    static String voiceTrack(Map<String, Object> doc) {
        String first = null;
        for (Map<String, Object> t : Util.maps(doc.get(Keys.TRACKS))) {
            if (!"audio".equals(Util.str(t, Keys.KIND))) continue;
            if (first == null) first = Util.str(t, Keys.ID);
            for (Map<String, Object> it : Util.maps(doc.get(Keys.ITEMS))) if (Util.str(it, Keys.TRACK).equals(Util.str(t, Keys.ID)) && "voice".equals(Util.str(it, Keys.ROLE))) return Util.str(t, Keys.ID);
            if (Util.str(t, Keys.NAME).toLowerCase(Locale.ROOT).startsWith("voice")) return Util.str(t, Keys.ID);
        }
        if (first != null) return first;
        Map<String, Object> t = FilmTracks.track(FilmTracks.newTrackId(doc, "audio"), "audio", "Voices");
        Util.list(doc.get(Keys.TRACKS)).add(t);
        return Util.str(t, Keys.ID);
    }
}
