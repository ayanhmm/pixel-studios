package pixelstudios.addons.filmeditor.reel;

import pixelstudios.videos.VideoBuild;
import pixelstudios.videos.Media;
import pixelstudios.util.U;
import pixelstudios.util.Probe;
import pixelstudios.store.Store;
import pixelstudios.store.Records;
import pixelstudios.config.Config;
import pixelstudios.catalog.Brand;
import pixelstudios.addons.filmeditor.export.FilmExportJob;
import java.util.Set;
import java.util.Map;
import java.util.Locale;
import java.util.List;
import java.util.HashSet;
import java.util.ArrayList;

/** The voices of a video as pieces on the editor's tracks. */
public final class FilmReelVoices {
    private FilmReelVoices() {}

    /** One voice of a scene: its key (scene, which voice, its audio), its audio, where it starts (seconds into the scene's
     *  piece, as Compile mixes it) and how long it plays. fits is false for a piece that starts outside its scene's
     *  piece (after its end, or in a part trimmed off): Compile leaves it out, so it's only in the bin's 🎙 Voices. */
    record Voc(String key, String cid, String audio, double t, double len, boolean fits) {
        Voc(String key, String cid, String audio, double t, double len) { this(key, cid, audio, t, len, true); }
    }
    /** (2026-12-08) Every voice of each ready scene: its own voice, and its voice pieces after it (where the page timed
     *  them, voice_times; a scene the page hasn't timed yet has them one after another, as the page counts a scene that
     *  isn't drawn from a template). As Library.withVoices places them, except a voice used again is kept too. */
    static List<Voc> voices(List<Map<String, Object>> ready, List<VideoBuild.Part> parts) {
        List<Voc> out = new ArrayList<>();
        for (int i = 0; i < ready.size() && i < parts.size(); i++) {
            Map<String, Object> c = ready.get(i);
            VideoBuild.Part p = parts.get(i);
            String cid = U.str(c, "id");
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Probe.duration(p.src())), len = p.length(full);
            Map<String, Object> v = U.map(c.get("voice")), a = Store.AUDIO.get(U.str(v, "audio"));
            if (a != null) { double t = Math.min(0.15, len / 4); out.add(new Voc(cid + ":v:" + U.str(a, "id"), cid, U.str(a, "id"), t, Math.min(FilmReelDocument.audioLen(a), len - t))); }
            List<Map<String, Object>> times = U.maps(c.get("voice_times"));
            if (times.isEmpty() && !U.maps(c.get("voice_more")).isEmpty()) {   // not timed by the page yet: one after another
                times = new ArrayList<>();
                double end = U.num(v, "duration") > 0 ? U.num(v, "duration") + 0.15 : 0;
                for (Map<String, Object> x : U.maps(c.get("voice_more"))) {
                    double off = U.num(x, "offset"), st = "start".equals(U.str(x, "start")) ? Math.max(0, off) : end + Math.max(0, off);
                    end = st + U.num(x, "duration");
                    times.add(U.obj("audio", U.str(x, "audio"), "at", st));
                }
            }
            int k = 0;
            for (Map<String, Object> x : times) {
                Map<String, Object> pa = Store.AUDIO.get(U.str(x, "audio"));
                k++;
                if (pa == null) continue;
                double t = (U.num(x, "at") - p.start()) / p.speed();
                if (t < 0 || t > len - 0.05) { out.add(new Voc(cid + ":m" + k + ":" + U.str(pa, "id"), cid, U.str(pa, "id"), t, FilmReelDocument.audioLen(pa), false)); continue; }   // (Ayan: show all the voices) listed, not placed
                out.add(new Voc(cid + ":m" + k + ":" + U.str(pa, "id"), cid, U.str(pa, "id"), t, Math.min(FilmReelDocument.audioLen(pa), len - t)));
            }
        }
        return out;
    }
    static Map<String, Object> voiceItem(Voc v, double at, String track, double vol) {
        Map<String, Object> a = Store.AUDIO.get(v.audio());
        return U.obj("id", "it-" + U.hex(4), "track", track, "src", U.obj("audio", v.audio()), "name", U.str(a, "name"), "at", U.round3(at), "in", 0.0,
                "len", U.round3(Math.max(0.05, v.len())), "speed", 1.0, "volume", vol, "fade_in", 0.0, "fade_out", 0.05, "loop", false, "role", "voice", "src_len", U.round3(FilmReelDocument.audioLen(a)));
    }
    /** (2026-12-08) The voices the video has now that were never in this edit (made, uploaded or added after it was
     *  opened): put in once, where Compile puts them next to their scene's piece, on a voice track free there. An edit
     *  from before voices_seen counts a voice as in it when its audio is anywhere on the timeline. Under the lock. */
    static void addVoices(Map<String, Object> doc, Map<String, Object> reel, List<Object> notes) {
        Map<String, Object> project = Records.project(reel);
        List<Map<String, Object>> ready = FilmReelDocument.ready(reel);
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready) parts.add(new VideoBuild.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit"))));
        List<Voc> vs = voices(ready, parts);
        boolean known = doc.get("voices_seen") instanceof List;
        Set<String> seen = new HashSet<>(), onIt = new HashSet<>();
        for (Object o : U.list(doc.get("voices_seen"))) seen.add(String.valueOf(o));
        for (Map<String, Object> it : U.maps(doc.get("items"))) onIt.add(U.str(U.map(it.get("src")), "audio"));
        double vol = Records.effective(project, reel).get("voice_volume") instanceof Number n ? n.doubleValue() : 100;
        int added = 0;
        for (Voc v : vs) {
            if (!v.fits() || (known ? seen.contains(v.key()) : onIt.contains(v.audio()))) continue;
            Map<String, Object> scene = null;   // its scene's piece on a video track
            for (Map<String, Object> it : U.maps(doc.get("items")))
                if (v.cid().equals(U.str(U.map(it.get("src")), "scene")) && !U.truthy(it, "missing") && "video".equals(FilmReelDocument.kindOf(doc, U.str(it, "track")))) { scene = it; break; }
            if (scene == null) continue;
            double at = U.num(scene, "at") + (v.t() - U.num(scene, "in")) / FilmExportJob.speed(scene);
            if (at < U.num(scene, "at") - 0.01 || at > U.num(scene, "at") + U.num(scene, "len") - 0.05) continue;   // in a part of the scene that's trimmed off
            U.list(doc.get("items")).add(voiceItem(v, at, voiceTrack(doc), vol));
            added++;
        }
        List<Object> all = new ArrayList<>();
        for (Voc v : vs) if (v.fits()) all.add(v.key());   // one outside its scene isn't seen yet: put in once it's inside
        doc.put("voices_seen", all);
        if (added > 0) { FilmReelDocument.untangle(doc); notes.add((added == 1 ? "A voice" : added + " voices") + " the video has now " + (added == 1 ? "wasn't" : "weren't") + " in your edit: put in next to " + (added == 1 ? "its scene" : "their scenes") + " on a voice track."); }
    }
    /** The first sound track that holds voices (else named Voices…), else the first sound track. */
    static String voiceTrack(Map<String, Object> doc) {
        String first = null;
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) {
            if (!"audio".equals(U.str(t, "kind"))) continue;
            if (first == null) first = U.str(t, "id");
            for (Map<String, Object> it : U.maps(doc.get("items"))) if (U.str(it, "track").equals(U.str(t, "id")) && "voice".equals(U.str(it, "role"))) return U.str(t, "id");
            if (U.str(t, "name").toLowerCase(Locale.ROOT).startsWith("voice")) return U.str(t, "id");
        }
        if (first != null) return first;
        Map<String, Object> t = FilmReelDocument.track(FilmReelDocument.newTrackId(doc, "audio"), "audio", "Voices");
        U.list(doc.get("tracks")).add(t);
        return U.str(t, "id");
    }
}
