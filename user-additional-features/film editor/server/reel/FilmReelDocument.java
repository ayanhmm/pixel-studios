package pixelstudios.addons.filmeditor.reel;

import pixelstudios.addons.filmeditor.api.FilmEditorKeys;
import pixelstudios.util.Keys;
import pixelstudios.videos.VideoBuild;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.addons.filmeditor.FilmEditor;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Brand;
import pixelstudios.store.Store;
import pixelstudios.videos.AudioMix;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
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
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** A studio video's scenes and voices laid out as a timeline. */
public final class FilmReelDocument {
    // ------------------------------------------------------------ a studio video
    /** One scene's piece, as Compile would put it in: its file (made now if needed), its length, its name. */
    public record Scene(String cid, String name, Path file, double len, boolean sound) {}

    /** Every scene Compile would use, each made ready as a piece of its own (cached by what it's made from). */
    public static List<Scene> scenes(String rid) throws IOException {
        List<Map<String, Object>> clips;
        List<VideoBuild.Part> parts = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        int[] wh;
        Path dir;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) throw new IllegalArgumentException("That video isn't there any more.");
            Map<String, Object> project = Records.project(reel);
            wh = Model.SIZES.get(Records.projectFormat(project));
            dir = FilmEditor.reelPieces(reel);
            clips = new ArrayList<>();
            for (Map<String, Object> c : ready(reel)) {
                clips.add(Json.copy(c));
                VideoBuild.Part pt = new VideoBuild.Part(Config.UD.resolve(U.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), U.num(c, Keys.DURATION), Brand.effective(project, reel, c), U.map(c.get(Keys.EDIT)));
                parts.add(pt);
                keys.add(hash(Json.write(U.obj(FilmEditorKeys.O, c.get(Keys.ORIGINAL), FilmEditorKeys.D, c.get(Keys.DURATION), FilmEditorKeys.C, pt.crop(), Keys.B, pt.brand(), FilmEditorKeys.E, pt.edit(), FilmEditorKeys.WH, wh[0] + "x" + wh[1], FilmEditorKeys.WM, AddOns.watermarks() != null))));
            }
        }
        Files.createDirectories(dir);
        List<Scene> out = new ArrayList<>();
        String pk = "reel:" + rid;
        boolean mine = false;   // its progress is shown only when nothing else (an export) is showing one, and only its own is removed
        try {
            for (int i = 0; i < clips.size(); i++) {
                Map<String, Object> c = clips.get(i);
                String cid = U.str(c, Keys.ID);
                Path f = dir.resolve("scene-" + cid + "-" + keys.get(i) + ".mp4");
                if (!Files.isRegularFile(f)) {
                    Map<String, Object> pr = U.obj(Keys.STATE, "working", Keys.NOW, "Getting scene " + (i + 1) + " of " + clips.size() + " ready", Keys.PERCENT, 100.0 * i / clips.size());
                    if (mine) FilmEditor.PROGRESS.put(pk, pr); else mine = FilmEditor.PROGRESS.putIfAbsent(pk, pr) == null;
                    Path tmp = dir.resolve(".scene-" + cid + "-" + U.hex(3) + ".making.mp4");   // its own name: two at once don't share a file
                    VideoBuild.build(List.of(parts.get(i)), wh, tmp);
                    Files.move(tmp, f, StandardCopyOption.REPLACE_EXISTING);
                    try (DirectoryStream<Path> ds = Files.newDirectoryStream(dir, "scene-" + cid + "-*.mp4")) {   // its older pieces
                        for (Path o : ds) if (!o.equals(f)) U.deleteQuietly(o);
                    }
                }
                VideoBuild.Part pt = parts.get(i);
                double full = pt.duration() > 0 ? pt.duration() : Math.max(0.1, Probe.duration(pt.src()));
                out.add(new Scene(cid, U.truthy(c, Keys.NAME) ? U.str(c, Keys.NAME) : "Scene " + (i + 1), f, pt.length(full), Media.hasAudio(f)));
            }
        } finally { if (mine) FilmEditor.PROGRESS.remove(pk); }
        return out;
    }

    static List<Map<String, Object>> ready(Map<String, Object> reel) {   // as Builds.plan picks them
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> c : U.maps(reel.get(Keys.CLIPS)))
            if (U.str(c, Keys.STATUS).equals("ready") && U.truthy(c, Keys.ORIGINAL) && !U.truthy(U.map(c.get(Keys.EDIT)), Keys.SKIP)) out.add(c);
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
    public static Map<String, Object> laidOut(Map<String, Object> reel, List<Scene> scenes) {
        Map<String, Object> project = Records.project(reel);
        int[] wh = Model.SIZES.get(Records.projectFormat(project));
        List<Map<String, Object>> ready = new ArrayList<>();
        List<VideoBuild.Part> parts = new ArrayList<>();
        for (Map<String, Object> c : ready(reel))
            for (Scene s : scenes) if (s.cid().equals(U.str(c, Keys.ID))) {
                ready.add(c);
                parts.add(new VideoBuild.Part(Config.UD.resolve(U.str(c, Keys.ORIGINAL)), Media.crop(project, reel, c), U.num(c, Keys.DURATION), Brand.effective(project, reel, c), U.map(c.get(Keys.EDIT))));
            }
        Map<String, Object> eff = Records.effective(project, reel);
        double voiceVol = eff.get(Keys.VOICE_VOLUME) instanceof Number n ? n.doubleValue() : 100;
        // (2026-12-08, Ayan: "film editor should show all the voices") the voices are put in here, every one (a voice
        // used twice is shown twice), with the pieces after a scene's own voice; the sound effects and music as Compile mixes them
        Map<String, Object> sound = AudioMix.withBackground(AudioMix.withSfx(AudioMix.audioFor(project, reel), ready, parts), reel);
        double clipVol = sound == null || sound.get(Keys.CLIP_VOLUME) == null ? 100 : U.num(sound, Keys.CLIP_VOLUME);
        List<Object> tracks = new ArrayList<>(List.of(track("v2", "video", "Overlay"), track("v1", "video", "Video"),
                track("a1", "audio", "Voices"), track("a2", "audio", "Sound effects"), track("a3", "audio", "Music")));
        List<Object> items = new ArrayList<>();
        double at = 0;
        Map<String, Double> starts = new HashMap<>();
        for (Scene s : scenes) {
            items.add(U.obj(Keys.ID, "it-" + U.hex(4), Keys.TRACK, "v1", Keys.SRC, U.obj(Keys.SCENE, s.cid()), Keys.NAME, s.name(), Keys.AT, U.round3(at), FilmEditorKeys.IN, 0.0, FilmEditorKeys.LEN, U.round3(s.len()),
                    Keys.SPEED, 1.0, Keys.VOLUME, clipVol, Keys.FADE_IN, 0.0, Keys.FADE_OUT, 0.0, Keys.ROLE, "scene", FilmEditorKeys.SRC_LEN, U.round3(s.len())));
            starts.put(s.cid(), at);
            at += s.len();
        }
        double total = at;
        List<Object> vseen = new ArrayList<>();
        for (FilmReelVoices.Voc v : FilmReelVoices.voices(ready, parts)) {
            if (!v.fits()) continue;   // not seen yet: put in once it falls inside its scene
            vseen.add(v.key());
            Double s0 = starts.get(v.cid());
            if (s0 == null) continue;
            items.add(FilmReelVoices.voiceItem(v, s0 + v.t(), "a1", voiceVol));
        }
        for (Map<String, Object> t : U.maps(sound == null ? null : sound.get(Keys.TRACKS))) {
            Map<String, Object> a = Store.AUDIO.get(U.str(t, Keys.ID));
            if (a == null) continue;
            double dur = audioLen(a), start = U.num(t, Keys.START), off = U.num(t, Keys.OFFSET);
            boolean loop = U.truthy(t, Keys.LOOP);
            double len = U.num(t, Keys.END) > start ? U.num(t, Keys.END) - start : total - start;
            if (!loop) len = Math.min(len, Math.max(0.1, dur - off));
            if (len < 0.05 || start >= total) continue;
            String tr = U.truthy(t, Keys.VOICE) ? "a1" : U.truthy(t, Keys.SFX) ? "a2" : "a3";
            items.add(U.obj(Keys.ID, "it-" + U.hex(4), Keys.TRACK, tr, Keys.SRC, U.obj(Keys.AUDIO, U.str(t, Keys.ID)), Keys.NAME, U.str(a, Keys.NAME), Keys.AT, U.round3(start), FilmEditorKeys.IN, U.round3(off),
                    FilmEditorKeys.LEN, U.round3(len), Keys.SPEED, 1.0, Keys.VOLUME, t.get(Keys.VOLUME) == null ? 100.0 : U.num(t, Keys.VOLUME), Keys.FADE_IN, U.round3(U.num(t, Keys.FADE_IN)),
                    Keys.FADE_OUT, U.round3(U.num(t, Keys.FADE_OUT)), Keys.LOOP, loop, Keys.ROLE, tr.equals("a1") ? "voice" : tr.equals("a2") ? "sfx" : "music", FilmEditorKeys.SRC_LEN, U.round3(dur)));
        }
        Map<String, Object> doc = U.obj(Keys.NAME, U.str(reel, Keys.TITLE), Keys.W, wh[0], Keys.H, wh[1], FilmEditorKeys.END_FADE, 1.0, Keys.TRACKS, tracks, Keys.ITEMS, items, Keys.MEDIA, new ArrayList<>());
        if (sound != null && "normal".equals(U.str(sound, Keys.LOUDNESS))) doc.put(Keys.LOUDNESS, "normal");
        List<Object> seen = new ArrayList<>();
        for (Scene s : scenes) seen.add(s.cid());
        doc.put(FilmEditorKeys.SCENES_SEEN, seen);   // (2026-12-08) so a scene added later is pointed out once
        doc.put(FilmEditorKeys.VOICES_SEEN, vseen);   // … and a voice added later is put in once
        untangle(doc);   // (2026-12-08) never two pieces at once on one track: voices that overlap go on another voice track
        return doc;
    }






    static String kindOf(Map<String, Object> doc, String track) {
        for (Map<String, Object> t : U.maps(doc.get(Keys.TRACKS))) if (U.str(t, Keys.ID).equals(track)) return U.str(t, Keys.KIND);
        return "";
    }

    static String newTrackId(Map<String, Object> doc, String kind) {
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> t : U.maps(doc.get(Keys.TRACKS))) ids.add(U.str(t, Keys.ID));
        int n = 1;
        while (ids.contains(kind.charAt(0) + "" + n)) n++;
        return kind.charAt(0) + "" + n;
    }

    /** (2026-12-08, Ayan: "placing one video on another in the same track … should not be the case") Never two pieces at
     *  once on one track: a piece that overlaps one before it on its track moves to the next track of its kind that's
     *  free there (a new one is added under a sound track, or above a video track, named after it). It plays the same:
     *  sounds mix as before, and on video the later piece is drawn over the earlier one either way. Returns whether
     *  anything moved. */
    public static boolean untangle(Map<String, Object> doc) {
        List<Object> tracks = new ArrayList<>(U.list(doc.get(Keys.TRACKS)));
        List<Map<String, Object>> items = U.maps(doc.get(Keys.ITEMS));
        boolean moved = false;
        for (int ti = 0; ti < tracks.size(); ti++) {
            Map<String, Object> t = U.map(tracks.get(ti));
            String id = U.str(t, Keys.ID), kind = U.str(t, Keys.KIND);
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (U.str(it, Keys.TRACK).equals(id)) on.add(it);
            on.sort((x, y) -> Double.compare(U.num(x, Keys.AT), U.num(y, Keys.AT)));
            List<Map<String, Object>> kept = new ArrayList<>();
            for (Map<String, Object> it : on) {
                if (!overlaps(kept, it)) { kept.add(it); continue; }
                Map<String, Object> to = null;   // the nearest other track of its kind (below a sound track, above a video track) free there
                int step = "video".equals(kind) ? -1 : 1;
                for (int j = ti + step; j >= 0 && j < tracks.size(); j += step) {
                    Map<String, Object> u = U.map(tracks.get(j));
                    if (!kind.equals(U.str(u, Keys.KIND)) || U.truthy(u, Keys.LOCK) || U.truthy(u, FilmEditorKeys.DUCK) != U.truthy(t, FilmEditorKeys.DUCK)) continue;   // never quieter or louder than where it was
                    List<Map<String, Object>> there = new ArrayList<>();
                    for (Map<String, Object> y : items) if (U.str(y, Keys.TRACK).equals(U.str(u, Keys.ID))) there.add(y);
                    if ("voice".equals(U.str(it, Keys.ROLE))) {   // a voice goes on a voice track (not Sound effects or Music)
                        boolean allVoices = there.stream().allMatch(y -> "voice".equals(U.str(y, Keys.ROLE)));
                        if (!allVoices || (there.isEmpty() && !U.str(u, Keys.NAME).toLowerCase(Locale.ROOT).contains("voice"))) continue;
                    }
                    if (!overlaps(there, it)) { to = u; break; }
                }
                if (to == null) {
                    if (tracks.size() >= FilmEditor.MAX_TRACKS) { kept.add(it); continue; }   // no room for another track: left as it is
                    doc.put(Keys.TRACKS, tracks);
                    to = track(newTrackId(doc, kind), kind, U.cut(U.str(t, Keys.NAME), 34) + " 2");
                    tracks.add("video".equals(kind) ? ti : ti + 1, to);
                    if ("video".equals(kind)) ti++;   // this track moved down one
                }
                it.put(Keys.TRACK, U.str(to, Keys.ID));
                moved = true;
            }
        }
        doc.put(Keys.TRACKS, tracks);
        return moved;
    }

    static boolean overlaps(List<Map<String, Object>> on, Map<String, Object> it) {
        double a = U.num(it, Keys.AT), b = a + U.num(it, FilmEditorKeys.LEN);
        for (Map<String, Object> y : on) if (y != it && U.num(y, Keys.AT) < b - 0.01 && U.num(y, Keys.AT) + U.num(y, FilmEditorKeys.LEN) > a + 0.01) return true;
        return false;
    }

    public static Map<String, Object> track(String id, String kind, String name) { return U.obj(Keys.ID, id, Keys.KIND, kind, Keys.NAME, name); }

    static double audioLen(Map<String, Object> a) {
        return U.num(a, Keys.DURATION) > 0 ? U.num(a, Keys.DURATION) : Math.max(0.1, Probe.duration(Config.UD.resolve(U.str(a, Keys.FILE))));
    }
}
