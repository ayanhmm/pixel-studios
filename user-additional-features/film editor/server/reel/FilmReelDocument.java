package pixelstudios;

import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/** A studio video's scenes and voices laid out as a timeline. */
final class FilmReelDocument {
    // ------------------------------------------------------------ a studio video
    /** One scene's piece, as Compile would put it in: its file (made now if needed), its length, its name. */
    record Scene(String cid, String name, Path file, double len, boolean sound) {}

    /** Every scene Compile would use, each made ready as a piece of its own (cached by what it's made from). */
    static List<Scene> scenes(String rid) throws IOException {
        List<Map<String, Object>> clips;
        List<Media.Part> parts = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        int[] wh;
        Path dir;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) throw new IllegalArgumentException("That video isn't there any more.");
            Map<String, Object> project = Model.project(reel);
            wh = Model.SIZES.get(Model.projectFormat(project));
            dir = FilmEditor.reelPieces(reel);
            clips = new ArrayList<>();
            for (Map<String, Object> c : ready(reel)) {
                clips.add(Json.copy(c));
                Media.Part pt = new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit")));
                parts.add(pt);
                keys.add(hash(Json.write(U.obj("o", c.get("original"), "d", c.get("duration"), "c", pt.crop(), "b", pt.brand(), "e", pt.edit(), "wh", wh[0] + "x" + wh[1], "wm", AddOns.watermarks() != null))));
            }
        }
        Files.createDirectories(dir);
        List<Scene> out = new ArrayList<>();
        String pk = "reel:" + rid;
        boolean mine = false;   // its progress is shown only when nothing else (an export) is showing one, and only its own is removed
        try {
            for (int i = 0; i < clips.size(); i++) {
                Map<String, Object> c = clips.get(i);
                String cid = U.str(c, "id");
                Path f = dir.resolve("scene-" + cid + "-" + keys.get(i) + ".mp4");
                if (!Files.isRegularFile(f)) {
                    Map<String, Object> pr = U.obj("state", "working", "now", "Getting scene " + (i + 1) + " of " + clips.size() + " ready", "percent", 100.0 * i / clips.size());
                    if (mine) FilmEditor.PROGRESS.put(pk, pr); else mine = FilmEditor.PROGRESS.putIfAbsent(pk, pr) == null;
                    Path tmp = dir.resolve(".scene-" + cid + "-" + U.hex(3) + ".making.mp4");   // its own name: two at once don't share a file
                    Media.build(List.of(parts.get(i)), wh, tmp);
                    Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
                    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "scene-" + cid + "-*.mp4")) {   // its older pieces
                        for (Path o : ds) if (!o.equals(f)) U.deleteQuietly(o);
                    }
                }
                Media.Part pt = parts.get(i);
                double full = pt.duration() > 0 ? pt.duration() : Math.max(0.1, Media.duration(pt.src()));
                out.add(new Scene(cid, U.truthy(c, "name") ? U.str(c, "name") : "Scene " + (i + 1), f, pt.length(full), Media.hasAudio(f)));
            }
        } finally { if (mine) FilmEditor.PROGRESS.remove(pk); }
        return out;
    }

    static List<Map<String, Object>> ready(Map<String, Object> reel) {   // as Builds.plan picks them
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get("clips")))
            if (U.str(c, "status").equals("ready") && U.truthy(c, "original") && !U.truthy(U.map(c.get("edit")), "skip")) out.add(c);
        return out;
    }

    static String hash(String s) {
        try {
            byte[] d = MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8));
            StringBuilder b = new StringBuilder();
            for (int i = 0; i < 5; i++) b.append(String.format("%02x", d[i]));
            return b.toString();
        } catch (java.security.NoSuchAlgorithmException e) { throw new IllegalStateException(e); }
    }

    /** The edit list as Compile lays the video out: the scenes one after another on Video, then voices, sound effects
     *  and music where Compile mixes them. Under the lock. */
    static Map<String, Object> laidOut(Map<String, Object> reel, List<Scene> scenes) {
        Map<String, Object> project = Model.project(reel);
        int[] wh = Model.SIZES.get(Model.projectFormat(project));
        List<Map<String, Object>> ready = new ArrayList<>();
        List<Media.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready(reel))
            for (Scene s : scenes) if (s.cid().equals(U.str(c, "id"))) {
                ready.add(c);
                parts.add(new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit"))));
            }
        Map<String, Object> eff = Scenes.effective(project, reel);
        double voiceVol = eff.get("voice_volume") instanceof Number n ? n.doubleValue() : 100;
        // (2026-12-08, Ayan: "film editor should show all the voices") the voices are put in here, every one (a voice
        // used twice is shown twice), with the pieces after a scene's own voice; the sound effects and music as Compile mixes them
        Map<String, Object> sound = AudioMix.withBackground(AudioMix.withSfx(AudioMix.audioFor(project, reel), ready, parts), reel);
        double clipVol = sound == null || sound.get("clip_volume") == null ? 100 : U.num(sound, "clip_volume");
        List<Object> tracks = new ArrayList<>(List.of(track("v2", "video", "Overlay"), track("v1", "video", "Video"),
                track("a1", "audio", "Voices"), track("a2", "audio", "Sound effects"), track("a3", "audio", "Music")));
        List<Object> items = new ArrayList<>();
        double at = 0;
        Map<String, Double> starts = new HashMap<>();
        for (Scene s : scenes) {
            items.add(U.obj("id", "it-" + U.hex(4), "track", "v1", "src", U.obj("scene", s.cid()), "name", s.name(), "at", U.round3(at), "in", 0.0, "len", U.round3(s.len()),
                    "speed", 1.0, "volume", clipVol, "fade_in", 0.0, "fade_out", 0.0, "role", "scene", "src_len", U.round3(s.len())));
            starts.put(s.cid(), at);
            at += s.len();
        }
        double total = at;
        List<Object> vseen = new ArrayList<>();
        for (Voc v : voices(ready, parts)) {
            if (!v.fits()) continue;   // not seen yet: put in once it falls inside its scene
            vseen.add(v.key());
            Double s0 = starts.get(v.cid());
            if (s0 == null) continue;
            items.add(voiceItem(v, s0 + v.t(), "a1", voiceVol));
        }
        for (Map<String, Object> t : U.maps(sound == null ? null : sound.get("tracks"))) {
            Map<String, Object> a = Store.AUDIO.get(U.str(t, "id"));
            if (a == null) continue;
            double dur = audioLen(a), start = U.num(t, "start"), off = U.num(t, "offset");
            boolean loop = U.truthy(t, "loop");
            double len = U.num(t, "end") > start ? U.num(t, "end") - start : total - start;
            if (!loop) len = Math.min(len, Math.max(0.1, dur - off));
            if (len < 0.05 || start >= total) continue;
            String tr = U.truthy(t, "voice") ? "a1" : U.truthy(t, "sfx") ? "a2" : "a3";
            items.add(U.obj("id", "it-" + U.hex(4), "track", tr, "src", U.obj("audio", U.str(t, "id")), "name", U.str(a, "name"), "at", U.round3(start), "in", U.round3(off),
                    "len", U.round3(len), "speed", 1.0, "volume", t.get("volume") == null ? 100.0 : U.num(t, "volume"), "fade_in", U.round3(U.num(t, "fade_in")),
                    "fade_out", U.round3(U.num(t, "fade_out")), "loop", loop, "role", tr.equals("a1") ? "voice" : tr.equals("a2") ? "sfx" : "music", "src_len", U.round3(dur)));
        }
        Map<String, Object> doc = U.obj("name", U.str(reel, "title"), "w", wh[0], "h", wh[1], "end_fade", 1.0, "tracks", tracks, "items", items, "media", new ArrayList<>());
        if (sound != null && "normal".equals(U.str(sound, "loudness"))) doc.put("loudness", "normal");
        List<Object> seen = new ArrayList<>();
        for (Scene s : scenes) seen.add(s.cid());
        doc.put("scenes_seen", seen);   // (2026-12-08) so a scene added later is pointed out once
        doc.put("voices_seen", vseen);   // … and a voice added later is put in once
        untangle(doc);   // (2026-12-08) never two pieces at once on one track: voices that overlap go on another voice track
        return doc;
    }

    /** One voice of a scene: its key (scene, which voice, its audio), its audio, where it starts (seconds into the scene's
     *  piece, as Compile mixes it) and how long it plays. fits is false for a piece that starts outside its scene's
     *  piece (after its end, or in a part trimmed off): Compile leaves it out, so it's only in the bin's 🎙 Voices. */
    record Voc(String key, String cid, String audio, double t, double len, boolean fits) {
        Voc(String key, String cid, String audio, double t, double len) { this(key, cid, audio, t, len, true); }
    }

    /** (2026-12-08) Every voice of each ready scene: its own voice, and its voice pieces after it (where the page timed
     *  them, voice_times; a scene the page hasn't timed yet has them one after another, as the page counts a scene that
     *  isn't drawn from a template). As Library.withVoices places them, except a voice used again is kept too. */
    static List<Voc> voices(List<Map<String, Object>> ready, List<Media.Part> parts) {
        List<Voc> out = new ArrayList<>();
        for (int i = 0; i < ready.size() && i < parts.size(); i++) {
            Map<String, Object> c = ready.get(i);
            Media.Part p = parts.get(i);
            String cid = U.str(c, "id");
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Media.duration(p.src())), len = p.length(full);
            Map<String, Object> v = U.map(c.get("voice")), a = Store.AUDIO.get(U.str(v, "audio"));
            if (a != null) { double t = Math.min(0.15, len / 4); out.add(new Voc(cid + ":v:" + U.str(a, "id"), cid, U.str(a, "id"), t, Math.min(audioLen(a), len - t))); }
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
                if (t < 0 || t > len - 0.05) { out.add(new Voc(cid + ":m" + k + ":" + U.str(pa, "id"), cid, U.str(pa, "id"), t, audioLen(pa), false)); continue; }   // (Ayan: show all the voices) listed, not placed
                out.add(new Voc(cid + ":m" + k + ":" + U.str(pa, "id"), cid, U.str(pa, "id"), t, Math.min(audioLen(pa), len - t)));
            }
        }
        return out;
    }

    static Map<String, Object> voiceItem(Voc v, double at, String track, double vol) {
        Map<String, Object> a = Store.AUDIO.get(v.audio());
        return U.obj("id", "it-" + U.hex(4), "track", track, "src", U.obj("audio", v.audio()), "name", U.str(a, "name"), "at", U.round3(at), "in", 0.0,
                "len", U.round3(Math.max(0.05, v.len())), "speed", 1.0, "volume", vol, "fade_in", 0.0, "fade_out", 0.05, "loop", false, "role", "voice", "src_len", U.round3(audioLen(a)));
    }

    /** (2026-12-08) The voices the video has now that were never in this edit (made, uploaded or added after it was
     *  opened): put in once, where Compile puts them next to their scene's piece, on a voice track free there. An edit
     *  from before voices_seen counts a voice as in it when its audio is anywhere on the timeline. Under the lock. */
    static void addVoices(Map<String, Object> doc, Map<String, Object> reel, List<Object> notes) {
        Map<String, Object> project = Model.project(reel);
        List<Map<String, Object>> ready = ready(reel);
        List<Media.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready) parts.add(new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit"))));
        List<Voc> vs = voices(ready, parts);
        boolean known = doc.get("voices_seen") instanceof List;
        Set<String> seen = new HashSet<>(), onIt = new HashSet<>();
        for (Object o : U.list(doc.get("voices_seen"))) seen.add(String.valueOf(o));
        for (Map<String, Object> it : U.maps(doc.get("items"))) onIt.add(U.str(U.map(it.get("src")), "audio"));
        double vol = Scenes.effective(project, reel).get("voice_volume") instanceof Number n ? n.doubleValue() : 100;
        int added = 0;
        for (Voc v : vs) {
            if (!v.fits() || (known ? seen.contains(v.key()) : onIt.contains(v.audio()))) continue;
            Map<String, Object> scene = null;   // its scene's piece on a video track
            for (Map<String, Object> it : U.maps(doc.get("items")))
                if (v.cid().equals(U.str(U.map(it.get("src")), "scene")) && !U.truthy(it, "missing") && "video".equals(kindOf(doc, U.str(it, "track")))) { scene = it; break; }
            if (scene == null) continue;
            double at = U.num(scene, "at") + (v.t() - U.num(scene, "in")) / FilmExportJob.speed(scene);
            if (at < U.num(scene, "at") - 0.01 || at > U.num(scene, "at") + U.num(scene, "len") - 0.05) continue;   // in a part of the scene that's trimmed off
            U.list(doc.get("items")).add(voiceItem(v, at, voiceTrack(doc), vol));
            added++;
        }
        List<Object> all = new ArrayList<>();
        for (Voc v : vs) if (v.fits()) all.add(v.key());   // one outside its scene isn't seen yet: put in once it's inside
        doc.put("voices_seen", all);
        if (added > 0) { untangle(doc); notes.add((added == 1 ? "A voice" : added + " voices") + " the video has now " + (added == 1 ? "wasn't" : "weren't") + " in your edit: put in next to " + (added == 1 ? "its scene" : "their scenes") + " on a voice track."); }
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
        Map<String, Object> t = track(newTrackId(doc, "audio"), "audio", "Voices");
        U.list(doc.get("tracks")).add(t);
        return U.str(t, "id");
    }

    static String kindOf(Map<String, Object> doc, String track) {
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) if (U.str(t, "id").equals(track)) return U.str(t, "kind");
        return "";
    }

    static String newTrackId(Map<String, Object> doc, String kind) {
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) ids.add(U.str(t, "id"));
        int n = 1;
        while (ids.contains(kind.charAt(0) + "" + n)) n++;
        return kind.charAt(0) + "" + n;
    }

    /** (2026-12-08, Ayan: "placing one video on another in the same track … should not be the case") Never two pieces at
     *  once on one track: a piece that overlaps one before it on its track moves to the next track of its kind that's
     *  free there (a new one is added under a sound track, or above a video track, named after it). It plays the same:
     *  sounds mix as before, and on video the later piece is drawn over the earlier one either way. Returns whether
     *  anything moved. */
    static boolean untangle(Map<String, Object> doc) {
        List<Object> tracks = new ArrayList<>(U.list(doc.get("tracks")));
        List<Map<String, Object>> items = U.maps(doc.get("items"));
        boolean moved = false;
        for (int ti = 0; ti < tracks.size(); ti++) {
            Map<String, Object> t = U.map(tracks.get(ti));
            String id = U.str(t, "id"), kind = U.str(t, "kind");
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (U.str(it, "track").equals(id)) on.add(it);
            on.sort((x, y) -> Double.compare(U.num(x, "at"), U.num(y, "at")));
            List<Map<String, Object>> kept = new ArrayList<>();
            for (Map<String, Object> it : on) {
                if (!overlaps(kept, it)) { kept.add(it); continue; }
                Map<String, Object> to = null;   // the nearest other track of its kind (below a sound track, above a video track) free there
                int step = "video".equals(kind) ? -1 : 1;
                for (int j = ti + step; j >= 0 && j < tracks.size(); j += step) {
                    Map<String, Object> u = U.map(tracks.get(j));
                    if (!kind.equals(U.str(u, "kind")) || U.truthy(u, "lock") || U.truthy(u, "duck") != U.truthy(t, "duck")) continue;   // never quieter or louder than where it was
                    List<Map<String, Object>> there = new ArrayList<>();
                    for (Map<String, Object> y : items) if (U.str(y, "track").equals(U.str(u, "id"))) there.add(y);
                    if ("voice".equals(U.str(it, "role"))) {   // a voice goes on a voice track (not Sound effects or Music)
                        boolean allVoices = there.stream().allMatch(y -> "voice".equals(U.str(y, "role")));
                        if (!allVoices || (there.isEmpty() && !U.str(u, "name").toLowerCase(Locale.ROOT).contains("voice"))) continue;
                    }
                    if (!overlaps(there, it)) { to = u; break; }
                }
                if (to == null) {
                    if (tracks.size() >= FilmEditor.MAX_TRACKS) { kept.add(it); continue; }   // no room for another track: left as it is
                    doc.put("tracks", tracks);
                    to = track(newTrackId(doc, kind), kind, U.cut(U.str(t, "name"), 34) + " 2");
                    tracks.add("video".equals(kind) ? ti : ti + 1, to);
                    if ("video".equals(kind)) ti++;   // this track moved down one
                }
                it.put("track", U.str(to, "id"));
                moved = true;
            }
        }
        doc.put("tracks", tracks);
        return moved;
    }

    static boolean overlaps(List<Map<String, Object>> on, Map<String, Object> it) {
        double a = U.num(it, "at"), b = a + U.num(it, "len");
        for (Map<String, Object> y : on) if (y != it && U.num(y, "at") < b - 0.01 && U.num(y, "at") + U.num(y, "len") > a + 0.01) return true;
        return false;
    }

    static Map<String, Object> track(String id, String kind, String name) { return U.obj("id", id, "kind", kind, "name", name); }

    static double audioLen(Map<String, Object> a) {
        return U.num(a, "duration") > 0 ? U.num(a, "duration") : Math.max(0.1, Media.duration(Config.UD.resolve(U.str(a, "file"))));
    }
}
