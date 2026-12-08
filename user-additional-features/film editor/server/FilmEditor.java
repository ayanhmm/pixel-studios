package pixelstudios;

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

/**
 * 🎞 Film editor (2026-12-08, asked by Ayan; an add-on: Pixel Studios/user-additional-features/film editor). A video
 * editor with a timeline: video tracks above, sound tracks below. Each piece can be trimmed, split, moved (a voice can run
 * on past its scene's cut into the next), faded, sped up or slowed down, and turned up or down. Ayan's choices
 * (2026-12-08): the timeline shows each scene's video (with its own sound, which can be detached) and separate tracks
 * for voices, sound effects and music. Post-production edits are a separate <b>edit list</b>, so the scenes themselves
 * never change. A scene rebuilt later keeps its place and trims where they still fit. Exporting makes the edited video
 * the <b>Final video</b>, and the compiled one is kept beside it so you can switch back. On its own (start.sh) it edits
 * any video, sound and picture files from the Mac. ffmpeg does every export on this Mac: no paid API, no outside library.
 *
 * <p>An edit list (the "doc"): {name, w, h, loudness?: "normal", end_fade: 0–5 s,
 * tracks: [{id, kind: video | audio, name, mute?, lock?, hide?, duck?, volume? (0–200 %, every sound on it), opacity? (0–100 %,
 * a video track), color? (a label), size? (small | big), sync? (sync lock)}] (top to bottom as shown, video ones first),
 * items: [{id, track, src: {scene: cid} | {audio: id} | {image: id} | {video: id} | {media: id} | {frame: name}, name?,
 * at (s on the timeline), in (s into the source), len (s on the timeline), speed: 0.25–4, volume: 0–200 %, fade_in,
 * fade_out (s), mute? (a video piece's own sound off), loop? (sound), fit?: fit | fill (pictures), group? (moved
 * together), role?, src_len? (the source's length when it was placed)}], media: [{id, file, name, kind, duration}]
 * (files brought in from the Mac)}.
 *
 * <ul>
 * <li>{@code GET film-editor/reel/<rid>} → {doc, scenes, saved, post}: its edit list (the saved one, else one laid out as
 *     Compile joins it), after making each scene's piece ready (cropped, watermarked, trimmed, its own sound). Progress
 *     at {@code GET film-editor/progress/reel:<rid>}.</li>
 * <li>{@code POST film-editor/reel/<rid> {doc}} saves it; {@code DELETE} forgets it (back to how Compile lays it out).</li>
 * <li>{@code POST film-editor/reel/<rid>/export} → the edited video becomes the video's Final video; the compiled one
 *     is kept ({@code final_compiled}). {@code POST film-editor/reel/<rid>/use {edited: bool}} switches between them.</li>
 * <li>{@code GET/POST film-editor/projects}, {@code GET/POST/DELETE film-editor/projects/<id>},
 *     {@code POST film-editor/projects/<id>/export}: projects of its own (any files).</li>
 * <li>{@code POST film-editor/media?reel=|project=} (a file, header X-Filename) → {media}; {@code POST film-editor/frame
 *     {reel?|project?, src, t}} → {frame, url}: a still of that moment (for a freeze frame).</li>
 * </ul>
 */
final class FilmEditor {
    private FilmEditor() {}

    static final int MAX_TRACKS = 24, MAX_ITEMS = 400, MAX_MEDIA = 200;
    /** (2026-12-08, Ayan's track functions) a track's colour label and height */
    static final List<String> COLORS = List.of("red", "orange", "yellow", "green", "teal", "blue", "purple", "pink"), SIZES = List.of("small", "big");
    static final double MAX_SECONDS = 1800;
    static final Set<String> IMAGE_EXT = Set.of(".png", ".jpg", ".jpeg", ".webp");
    static final Map<String, Map<String, Object>> PROGRESS = new ConcurrentHashMap<>();
    /** What's exporting or saving now ("reel:<id>", "project:<id>"): taken with add (one at a time) and only removed by
     *  whoever took it (code review 2026-12-08 #13: opening the editor used to clear the guard, so two exports ran at once). */
    static final Set<String> BUSY = ConcurrentHashMap.newKeySet();

    static Path home() { return Config.UD.resolve("film-editor"); }
    static Path space(String key) { return home().resolve(key); }   // a project's folder, or "video-<rid>" for a studio video's files
    static Path reelDoc(Map<String, Object> reel) { return Store.reelDir(reel).resolve("post-production.json"); }
    static Path reelPieces(Map<String, Object> reel) { return Store.reelDir(reel).resolve("post-production"); }
    static String url(Path f) { return "user-data/" + Store.udRel(f); }

    // ------------------------------------------------------------ routes
    static Api.Resp route(Api.Req q) throws Exception {
        List<String> p = q.parts();
        if (p.isEmpty() || !p.get(0).equals("film-editor")) return null;
        String m = q.method();
        if (p.size() == 3 && p.get(1).equals("progress") && m.equals("GET")) return Api.Resp.ok(PROGRESS.getOrDefault(p.get(2), U.obj("state", "idle")));
        if (p.size() >= 3 && p.get(1).equals("reel")) {
            String rid = p.get(2);
            if (p.size() == 3 && m.equals("GET")) return openReel(rid);
            if (p.size() == 3 && m.equals("POST")) return saveReel(rid, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return forgetReel(rid);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return exportReel(rid);
            if (p.size() == 4 && p.get(3).equals("use") && m.equals("POST")) return use(rid, U.truthy(q.body(), "edited"));
            if (p.size() == 4 && p.get(3).equals("save") && m.equals("POST")) return saveVersion(rid, q.body());   // (2026-12-08) a saved version
            if (p.size() == 5 && p.get(3).equals("saves") && m.equals("DELETE")) return deleteVersion(rid, p.get(4));
            if (p.size() == 6 && p.get(3).equals("saves") && p.get(5).equals("reveal") && m.equals("POST")) return revealVersion(rid, p.get(4));
        }
        if (p.size() == 2 && p.get(1).equals("projects")) {
            if (m.equals("GET")) return Api.Resp.ok(U.obj("projects", projects()));
            if (m.equals("POST")) return newProject(q.body());
        }
        if (p.size() >= 3 && p.get(1).equals("projects")) {
            String id = p.get(2);
            if (!id.matches("fp-[0-9a-f]{6}")) return Api.Resp.err(404, "No such project.");
            if (p.size() == 3 && m.equals("GET")) return openProject(id);
            if (p.size() == 3 && m.equals("POST")) return saveProject(id, q.body());
            if (p.size() == 3 && m.equals("DELETE")) return deleteProject(id);
            if (p.size() == 4 && p.get(3).equals("export") && m.equals("POST")) return exportProject(id, q.body());
        }
        if (p.size() == 2 && p.get(1).equals("media") && m.equals("POST")) return upload(q);
        if (p.size() == 2 && p.get(1).equals("frame") && m.equals("POST")) return frame(q.body());
        return Api.Resp.err(404, "Not found");
    }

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
            dir = reelPieces(reel);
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
                    if (mine) PROGRESS.put(pk, pr); else mine = PROGRESS.putIfAbsent(pk, pr) == null;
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
        } finally { if (mine) PROGRESS.remove(pk); }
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
        Map<String, Object> sound = Library.withBackground(Library.withSfx(Library.audioFor(project, reel), ready, parts), reel);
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
            double at = U.num(scene, "at") + (v.t() - U.num(scene, "in")) / speed(scene);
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
                    if (tracks.size() >= MAX_TRACKS) { kept.add(it); continue; }   // no room for another track: left as it is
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

    static Api.Resp openReel(String rid) throws IOException {
        List<Scene> scenes;
        try { scenes = scenes(rid); }
        catch (IllegalArgumentException e) { return Api.Resp.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Api.Resp.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            Path f = reelDoc(reel);
            boolean saved = Files.isRegularFile(f);
            Map<String, Object> doc = saved ? Store.readJson(f) : laidOut(reel, scenes);
            List<Object> notes = new ArrayList<>();
            if (saved) {
                String before = Json.write(clean(doc));
                follow(doc, scenes, notes);
                addVoices(doc, reel, notes);   // (2026-12-08) voices the video has now that the edit never had
                untangle(doc);   // an edit from before 2026-12-08 may have two pieces at once on a track
                if (!before.equals(Json.write(clean(doc)))) Store.writeJson(f, clean(doc));   // a new scene is pointed out once; new voices kept
            }
            List<Object> vb = new ArrayList<>();   // (2026-12-08) every voice of every scene, for the bin's 🎙 Voices
            {
                Map<String, Object> project = Model.project(reel);
                List<Map<String, Object>> rd = ready(reel);
                List<Media.Part> pts = new ArrayList<>();
                for (Map<String, Object> c : rd) pts.add(new Media.Part(Config.UD.resolve(U.str(c, "original")), Media.crop(project, reel, c), U.num(c, "duration"), Brand.effective(project, reel, c), U.map(c.get("edit"))));
                Map<String, String> names = new HashMap<>();
                Map<String, Double> lens = new HashMap<>();
                for (Scene s : scenes) { names.put(s.cid(), s.name()); lens.put(s.cid(), s.len()); }
                for (Voc v : voices(rd, pts)) { Map<String, Object> a = Store.AUDIO.get(v.audio());
                    Map<String, Object> e = U.obj("key", v.key(), "audio", v.audio(), "name", U.str(a, "name"), "scene", names.getOrDefault(v.cid(), ""), "len", U.round3(audioLen(a)), "url", "user-data/" + U.str(a, "file"));
                    if (!v.fits()) { e.put("outside", v.t() < 0 ? "trimmed" : "after"); e.put("at", U.round3(v.t())); e.put("scene_len", U.round3(lens.getOrDefault(v.cid(), 0.0))); }
                    vb.add(e); }
            }
            List<Object> sc = new ArrayList<>();
            for (Scene s : scenes) sc.add(U.obj("id", s.cid(), "name", s.name(), "url", url(s.file()), "len", U.round3(s.len()), "sound", s.sound()));
            return Api.Resp.ok(U.obj("doc", doc, "scenes", sc, "saved", saved, "notes", notes, "post", reel.get("post"), "final_compiled", reel.get("final_compiled"),
                    "catalog", catalog(doc), "space", "video-" + rid, "voices", vb, "saves", reel.get("post_saves") == null ? List.of() : reel.get("post_saves")));
        }
    }

    /** (Ayan's choice) a scene rebuilt since the edit was made keeps its place and trims where they still fit; a scene
     *  that's gone is marked so (left out of the export). */
    /** Each scene piece's length of its scene (follow changes it when the scene was remade), and the scenes on the timeline
     *  that the editor saw when it opened (scenes_seen) but the video hasn't got now. A scene already gone when it opened
     *  isn't counted: the editor showed it as left out. */
    static String sceneState(Map<String, Object> doc, List<Scene> scenes) {
        Set<String> now = new HashSet<>(), seen = new HashSet<>();
        for (Scene s : scenes) now.add(s.cid());
        for (Object o : U.list(doc.get("scenes_seen"))) seen.add(String.valueOf(o));
        StringBuilder b = new StringBuilder();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            String cid = U.str(U.map(it.get("src")), "scene");
            if (!cid.isEmpty()) b.append(U.str(it, "id")).append(':').append(U.round3(U.num(it, "src_len"))).append(':').append(seen.contains(cid) && !now.contains(cid)).append(';');
        }
        return b.toString();
    }

    static void follow(Map<String, Object> doc, List<Scene> scenes, List<Object> notes) {
        Map<String, Scene> by = new LinkedHashMap<>();
        for (Scene s : scenes) by.put(s.cid(), s);
        Set<String> said = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            String cid = U.str(U.map(it.get("src")), "scene");
            if (cid.isEmpty()) continue;
            Scene s = by.get(cid);
            if (s == null) { it.put("missing", true); if (said.add(cid)) notes.add("A scene on the timeline (" + U.str(it, "name") + ") isn't in the video any more: it's left out."); continue; }
            it.remove("missing");
            if (Math.abs(U.num(it, "src_len") - s.len()) > 0.02) {
                double sp = speed(it), in = Math.min(U.num(it, "in"), Math.max(0, s.len() - 0.1));
                it.put("in", U.round3(in));
                it.put("len", U.round3(Math.max(0.1, Math.min(U.num(it, "len"), (s.len() - in) / sp))));
                it.put("src_len", U.round3(s.len()));
                it.put("changed", true);
                if (said.add(cid)) notes.add("“" + s.name() + "” changed since you edited it: its piece kept its place and trims where they still fit.");
            }
        }
        // (2026-12-08) scenes added to the video since (a new or duplicated scene): said once, never put in by themselves
        Set<String> placed = new HashSet<>(), seen = new HashSet<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) placed.add(U.str(U.map(it.get("src")), "scene"));
        boolean known = doc.get("scenes_seen") instanceof List;
        for (Object o : U.list(doc.get("scenes_seen"))) seen.add(String.valueOf(o));
        List<String> fresh = new ArrayList<>();
        for (Scene s : scenes) if (known && !seen.contains(s.cid()) && !placed.contains(s.cid())) fresh.add("“" + s.name() + "”");
        if (!fresh.isEmpty()) notes.add("New in the video since you edited it: " + String.join(", ", fresh) + ". Add " + (fresh.size() == 1 ? "it" : "them") + " from 🎬 Scenes.");
        List<Object> all = new ArrayList<>();
        for (Scene s : scenes) all.add(s.cid());
        doc.put("scenes_seen", all);
    }

    static Map<String, Object> catalog(Map<String, Object> doc) {   // names and addresses of the Catalog things it uses
        Map<String, Object> out = new LinkedHashMap<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            Map<String, Object> src = U.map(it.get("src"));
            for (String k : List.of("audio", "image", "video")) {
                String id = U.str(src, k);
                Map<String, Object> e = id.isEmpty() ? null : (k.equals("audio") ? Store.AUDIO : k.equals("image") ? Store.IMAGES : Store.VIDEOS).get(id);
                if (e != null) out.put(k + ":" + id, U.obj("name", U.str(e, "name"), "url", "user-data/" + U.str(e, "file"), "duration", U.num(e, "duration")));
            }
        }
        return out;
    }

    static Api.Resp saveReel(String rid, Map<String, Object> body) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            Map<String, Object> doc = U.map(body.get("doc"));
            String bad = error(doc, "video-" + rid, true);
            if (bad != null) return Api.Resp.err(400, bad);
            untangle(doc);   // (2026-12-08) the page never makes overlaps; one sent anyway goes on another track
            Store.writeJson(reelDoc(reel), clean(doc));
            if (U.truthy(U.map(reel.get("post")), "file") && !U.truthy(U.map(reel.get("post")), "stale")) { U.map(reel.get("post")).put("stale", true); Store.saveReel(reel); }
            return Api.Resp.ok(U.obj("saved", true));
        }
    }

    static Api.Resp forgetReel(String rid) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            Path f = reelDoc(reel);
            Map<String, Object> was = Files.isRegularFile(f) ? Store.readJson(f) : null;
            // (code review 2026-12-08 #7) the edit list goes to Recently deleted (restoring it brings the edit back)
            if (Files.isRegularFile(f)) Bin.put("file", "Post production edit of “" + U.str(reel, "title") + "”", List.of(f), U.obj());
            Store.forget(f);
            return Api.Resp.ok(U.obj("was", was));
        }
    }

    // ------------------------------------------------------------ checking a doc
    /** Why this edit list can't be kept, or null. space: where its brought-in files and stills are. */
    static String error(Map<String, Object> doc, String space, boolean reel) {
        if (doc.isEmpty()) return "Send the edit list as doc.";
        if (U.str(doc, "name").length() > 120) return "Its name is at most 120 characters.";
        if (!reel && (!(doc.get("w") instanceof Number) || !(doc.get("h") instanceof Number) || U.num(doc, "w") < 64 || U.num(doc, "w") > 3840 || U.num(doc, "h") < 64 || U.num(doc, "h") > 3840))
            return "Its size is w × h, 64 to 3840 pixels.";
        if (doc.get("end_fade") != null && !inRange(doc.get("end_fade"), 0, 5)) return "end_fade is 0 to 5 s.";
        List<Map<String, Object>> tracks = U.maps(doc.get("tracks")), items = U.maps(doc.get("items")), media = U.maps(doc.get("media"));
        if (tracks.isEmpty() || tracks.size() > MAX_TRACKS) return "It has 1 to " + MAX_TRACKS + " tracks.";
        if (items.size() > MAX_ITEMS) return "At most " + MAX_ITEMS + " pieces on the timeline.";
        if (media.size() > MAX_MEDIA) return "At most " + MAX_MEDIA + " files brought in.";
        Map<String, String> kinds = new LinkedHashMap<>();
        for (Map<String, Object> t : tracks) {
            if (!U.str(t, "id").matches("[a-z0-9-]{1,20}") || kinds.containsKey(U.str(t, "id"))) return "Each track has its own id (a-z, 0-9, -).";
            if (!List.of("video", "audio").contains(U.str(t, "kind"))) return "A track's kind is video or audio.";
            if (U.str(t, "name").length() > 40) return "A track's name is at most 40 characters.";
            String tn = "Track “" + U.cut(U.str(t, "name"), 40) + "”";
            if (t.get("volume") != null && !inRange(t.get("volume"), 0, 200)) return tn + ": its volume is 0 to 200 %.";
            if (t.get("opacity") != null && (!"video".equals(U.str(t, "kind")) || !inRange(t.get("opacity"), 0, 100))) return tn + ": opacity is 0 to 100 %, on a video track.";
            if (t.get("color") != null && !COLORS.contains(U.str(t, "color"))) return tn + ": its colour is " + String.join(", ", COLORS) + ".";
            if (t.get("size") != null && !SIZES.contains(U.str(t, "size"))) return tn + ": its size is small or big.";
            kinds.put(U.str(t, "id"), U.str(t, "kind"));
        }
        Set<String> mediaIds = new HashSet<>();
        for (Map<String, Object> x : media) {
            if (!U.str(x, "id").matches("m-[0-9a-f]{6}") || U.str(x, "file").contains("/") || U.str(x, "file").startsWith(".") || !Files.isRegularFile(space(space).resolve("media").resolve(U.str(x, "file"))))
                return "A file brought in (" + U.str(x, "name") + ") isn't there any more.";
            mediaIds.add(U.str(x, "id"));
        }
        Set<String> ids = new HashSet<>();
        for (Map<String, Object> it : items) {
            String where = "“" + U.cut(U.str(it, "name"), 40) + "”";
            if (!U.str(it, "id").matches("[a-z0-9-]{1,24}") || !ids.add(U.str(it, "id"))) return "Each piece has its own id.";
            String kind = kinds.get(U.str(it, "track"));
            if (kind == null) return where + " is on a track that isn't there.";
            for (String k : List.of("at", "in", "len")) if (!(it.get(k) instanceof Number) || U.num(it, k) < 0 || U.num(it, k) > MAX_SECONDS) return where + ": " + k + " is 0 to " + (int) MAX_SECONDS + " s.";
            if (U.num(it, "len") < 0.04) return where + " is too short (at least 0.04 s).";
            if (it.get("speed") != null && !inRange(it.get("speed"), 0.25, 4)) return where + ": speed is 0.25 to 4.";
            if (it.get("volume") != null && !inRange(it.get("volume"), 0, 200)) return where + ": volume is 0 to 200 %.";
            for (String k : List.of("fade_in", "fade_out")) if (it.get(k) != null && !inRange(it.get(k), 0, 30)) return where + ": " + k + " is 0 to 30 s.";
            if (it.get("fit") != null && !List.of("fit", "fill").contains(U.str(it, "fit"))) return where + ": fit is fit or fill.";
            if (U.str(it, "name").length() > 80) return where + ": its name is at most 80 characters.";
            String pe = placeError(it, kind);   // (2026-12-08)
            if (pe != null) return where + ": " + pe + ".";
            Map<String, Object> src = U.map(it.get("src"));
            if (src.size() != 1) return where + " needs one source.";
            String k = src.keySet().iterator().next(), v = U.str(src, k);
            String what;   // picture (video tracks only), sound (sound tracks only) or video (either: on a sound track, its sound)
            switch (k) {
                case "scene" -> { if (!reel) return where + ": scenes are only in a studio video."; what = "video"; }
                case "audio" -> { if (!Store.AUDIO.containsKey(v)) return where + ": its sound isn't in Catalog → Audios any more."; what = "sound"; }
                case "image" -> { if (!Store.IMAGES.containsKey(v)) return where + ": its picture isn't in Catalog → Images any more."; what = "picture"; }
                case "video" -> { if (!Store.VIDEOS.containsKey(v)) return where + ": its video isn't in Catalog → Videos any more."; what = "video"; }
                case "media" -> { if (!mediaIds.contains(v)) return where + ": its file isn't among the files brought in."; String mk = U.str(mediaOf(doc, v), "kind"); what = mk.equals("audio") ? "sound" : mk.equals("image") ? "picture" : "video"; }
                case "frame" -> { if (!v.matches("fr-[0-9a-f]{8}\\.png") || !Files.isRegularFile(space(space).resolve("frames").resolve(v))) return where + ": its still isn't there any more."; what = "picture"; }
                default -> { return where + ": a source is scene, audio, image, video, media or frame."; }
            }
            if (what.equals("picture") && !kind.equals("video")) return where + " is a picture: it goes on a video track.";
            if (what.equals("sound") && !kind.equals("audio")) return where + " is a sound: it goes on a sound track.";
        }
        return null;
    }

    static boolean inRange(Object v, double lo, double hi) { return v instanceof Number n && n.doubleValue() >= lo - 1e-9 && n.doubleValue() <= hi + 1e-9; }

    static Map<String, Object> mediaOf(Map<String, Object> doc, String id) {
        for (Map<String, Object> x : U.maps(doc.get("media"))) if (U.str(x, "id").equals(id)) return x;
        return U.obj();
    }

    /** Only what's kept (what the page adds for itself, like "changed" and "missing", is dropped). */
    static Map<String, Object> clean(Map<String, Object> doc) {
        Map<String, Object> out = new LinkedHashMap<>();
        for (String k : List.of("name", "w", "h", "loudness", "end_fade")) if (doc.get(k) != null) out.put(k, doc.get(k));
        for (String k : List.of("scenes_seen", "voices_seen"))   // (2026-12-08) what's been seen of the video: scenes, and voices
            if (doc.get(k) instanceof List<?> l) { List<Object> ids = new ArrayList<>(); for (Object o : l) if (o instanceof String x && x.length() <= 80 && ids.size() < MAX_ITEMS) ids.add(x); out.put(k, ids); }
        List<Object> tr = new ArrayList<>();
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) {
            Map<String, Object> y = U.obj("id", t.get("id"), "kind", t.get("kind"), "name", U.str(t, "name"));
            for (String k : List.of("mute", "lock", "hide", "duck", "sync")) if (U.truthy(t, k)) y.put(k, true);
            if (t.get("volume") instanceof Number n && Math.abs(n.doubleValue() - 100) > 1e-6) y.put("volume", U.round3(n.doubleValue()));   // 100 is left out: as before
            if (t.get("opacity") instanceof Number n && n.doubleValue() < 100 - 1e-6) y.put("opacity", U.round3(n.doubleValue()));
            for (String k : List.of("color", "size")) if (!U.str(t, k).isEmpty()) y.put(k, U.str(t, k));
            tr.add(y);
        }
        List<Object> its = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) {
            Map<String, Object> y = new LinkedHashMap<>();
            for (String k : List.of("id", "track", "src", "name", "at", "in", "len", "speed", "volume", "fade_in", "fade_out", "fit", "group", "role", "src_len", "box", "crop", "shape", "round"))
                if (it.get(k) != null && !"".equals(it.get(k))) y.put(k, it.get(k) instanceof Double d ? U.round3(d) : it.get(k));
            for (String k : List.of("mute", "loop")) if (U.truthy(it, k)) y.put(k, true);
            its.add(y);
        }
        out.put("tracks", tr);
        out.put("items", its);
        List<Object> md = new ArrayList<>();
        for (Map<String, Object> x : U.maps(doc.get("media"))) md.add(U.obj("id", x.get("id"), "file", x.get("file"), "name", U.str(x, "name"), "kind", U.str(x, "kind"), "duration", U.num(x, "duration"), "sound", U.truthy(x, "sound")));
        out.put("media", md);
        return out;
    }

    // ------------------------------------------------------------ export
    /** A piece's source, worked out: its file, and what it is. */
    record Src(Path file, boolean picture, boolean sound) {}

    static double speed(Map<String, Object> it) { double s = U.num(it, "speed"); return s >= 0.25 && s <= 4 ? s : 1; }

    /** Its file, or null (a scene that's gone). Under the lock. */
    static Src resolve(Map<String, Object> doc, Map<String, Object> it, String space, Map<String, Path> sceneFiles) {
        Map<String, Object> src = U.map(it.get("src"));
        if (src.containsKey("scene")) { Path f = sceneFiles.get(U.str(src, "scene")); return f == null ? null : new Src(f, false, true); }
        if (src.containsKey("audio")) { Map<String, Object> a = Store.AUDIO.get(U.str(src, "audio")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), false, true); }
        if (src.containsKey("image")) { Map<String, Object> a = Store.IMAGES.get(U.str(src, "image")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), true, false); }
        if (src.containsKey("video")) { Map<String, Object> a = Store.VIDEOS.get(U.str(src, "video")); return a == null ? null : new Src(Config.UD.resolve(U.str(a, "file")), false, true); }
        if (src.containsKey("frame")) {   // (code review 2026-12-08 #49) only a still of its own folder (never a path elsewhere)
            String v = U.str(src, "frame");
            return v.matches("fr-[0-9a-f]{8}\\.png") ? new Src(space(space).resolve("frames").resolve(v), true, false) : null;
        }
        Map<String, Object> m = mediaOf(doc, U.str(src, "media"));
        if (m.isEmpty()) return null;
        return new Src(space(space).resolve("media").resolve(U.str(m, "file")), "image".equals(U.str(m, "kind")), !"image".equals(U.str(m, "kind")));
    }

    /** What ffmpeg is given. */
    record Job(List<String> cmd, double total, List<Path> temps) {}

    /** Every piece's file, by its id (pieces whose source is gone are left out). Under the lock. */
    static Map<String, Src> sources(Map<String, Object> doc, String space, Map<String, Path> sceneFiles) {
        Map<String, Src> out = new LinkedHashMap<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) { Src s = resolve(doc, it, space, sceneFiles); if (s != null && Files.isRegularFile(s.file())) out.put(U.str(it, "id"), s); }
        return out;
    }

    /** (code review 2026-12-08 #49) What an export leaves out because its file is gone (null when nothing is): said with
     *  the answer, not silently. */
    static String leftOut(Map<String, Object> doc, Map<String, Src> srcs) {
        List<String> gone = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items")))
            if (!srcs.containsKey(U.str(it, "id"))) gone.add(U.truthy(it, "name") ? "“" + U.str(it, "name") + "”" : "a piece");
        if (gone.isEmpty()) return null;
        return "Left out " + gone.size() + (gone.size() == 1 ? " piece" : " pieces") + " whose file is gone: " + String.join(", ", gone.subList(0, Math.min(5, gone.size())))
                + (gone.size() > 5 ? " and " + (gone.size() - 5) + " more" : "") + ".";
    }

    static String f3(double v) { return String.format(Locale.ROOT, "%.3f", v); }

    /** The whole ffmpeg command for an edit list (video tracks drawn bottom first, every sound mixed in). */
    static Job job(Map<String, Object> doc, Map<String, Src> srcs, Path dst) {
        int w = (int) U.num(doc, "w") / 2 * 2, h = (int) U.num(doc, "h") / 2 * 2;
        Map<String, Map<String, Object>> tracks = new LinkedHashMap<>();
        for (Map<String, Object> t : U.maps(doc.get("tracks"))) tracks.put(U.str(t, "id"), t);
        List<Map<String, Object>> items = new ArrayList<>();
        for (Map<String, Object> it : U.maps(doc.get("items"))) if (tracks.containsKey(U.str(it, "track")) && srcs.containsKey(U.str(it, "id"))) items.add(it);
        double total = 0;
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(U.str(it, "track"));
            boolean counts = "video".equals(U.str(t, "kind")) ? !U.truthy(t, "hide") : !U.truthy(t, "mute");
            if (counts) total = Math.max(total, U.num(it, "at") + U.num(it, "len"));
        }
        if (total < 0.1) throw new IllegalArgumentException("There's nothing on the timeline to export.");
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        StringBuilder f = new StringBuilder();
        f.append(String.format(Locale.ROOT, "color=c=black:s=%dx%d:r=30:d=%s,format=yuva420p[b0];", w, h, f3(total)));
        int in = 0, b = 0;
        List<String> sounds = new ArrayList<>(), ducked = new ArrayList<>();
        List<Path> temps = new ArrayList<>();
        // video tracks bottom first (the list is top to bottom), each one's pieces by when they start
        List<Map<String, Object>> order = new ArrayList<>(tracks.values());
        java.util.Collections.reverse(order);
        for (Map<String, Object> t : order) {
            if (!"video".equals(U.str(t, "kind"))) continue;
            List<Map<String, Object>> on = new ArrayList<>();
            for (Map<String, Object> it : items) if (U.str(it, "track").equals(U.str(t, "id"))) on.add(it);
            on.sort((x, y) -> Double.compare(U.num(x, "at"), U.num(y, "at")));
            for (Map<String, Object> it : on) {
                Src s = srcs.get(U.str(it, "id"));
                double at = U.num(it, "at"), len = U.num(it, "len"), sp = speed(it);
                if (at >= total) continue;
                len = Math.min(len, total - at);
                if (U.truthy(t, "hide")) continue;   // (2026-12-08) 👁 hidden: left out, as the page plays it (it was drawn before)
                int mi = in++;   // its input
                if (s.picture()) cmd.addAll(List.of("-loop", "1", "-framerate", "30", "-t", f3(len + 0.1), "-i", s.file().toString()));
                else cmd.addAll(List.of("-i", s.file().toString()));
                double fi = Math.min(U.num(it, "fade_in"), len / 2), fo = Math.min(U.num(it, "fade_out"), len / 2);
                String fades = (fi > 0 ? ",fade=t=in:st=0:d=" + f3(fi) + ":alpha=1" : "") + (fo > 0 ? ",fade=t=out:st=" + f3(len - fo) + ":d=" + f3(fo) + ":alpha=1" : "");
                String cut = s.picture() ? "fps=30,trim=duration=" + f3(len) + ",setpts=PTS-STARTPTS"
                        : "trim=start=" + f3(U.num(it, "in")) + ":duration=" + f3(len * sp) + ",setpts=(PTS-STARTPTS)/" + String.format(Locale.ROOT, "%.4f", sp) + ",fps=30";
                Geo g = placed(it) ? geo(it, w, h, Media.shownDims(s.file())) : null;
                if (g == null) {   // the whole frame, as before 2026-12-08
                    String fit = "fill".equals(U.str(it, "fit"))
                            ? String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=increase,crop=%d:%d,setsar=1,format=yuva420p", w, h, w, h)
                            : String.format(Locale.ROOT, "scale=%d:%d:force_original_aspect_ratio=decrease,setsar=1,format=yuva420p,pad=%d:%d:(ow-iw)/2:(oh-ih)/2:color=black@0", w, h, w, h);
                    f.append('[').append(mi).append(":v:0]").append(cut).append(',').append(fit).append(fades).append(see(t)).append(",setpts=PTS+").append(f3(at)).append("/TB[p").append(mi).append("];");
                    f.append("[b").append(b).append("][p").append(mi).append(String.format(Locale.ROOT, "]overlay=eof_action=pass:enable='between(t,%s,%s)'[b%d];", f3(at), f3(at + len), b + 1));
                } else {   // (2026-12-08, Ayan) placed and sized on the frame, its edges cropped, in a shape
                    Path mask = mask(g, U.str(it, "shape"), it.get("round") == null ? 0.12 : U.num(it, "round"), dst.getParent());   // (code review 2026-12-08 #17) 0 % is square, as in the preview
                    f.append('[').append(mi).append(":v:0]").append(cut).append(',').append(g.chain()).append(",format=yuva420p");
                    if (mask != null) {
                        temps.add(mask);
                        int ki = in++;
                        cmd.addAll(List.of("-loop", "1", "-framerate", "30", "-t", f3(len + 0.1), "-i", mask.toString()));
                        f.append("[c").append(mi).append("];[").append(ki).append(String.format(Locale.ROOT, ":v:0]format=gray,scale=%d:%d,fps=30,trim=duration=%s,setpts=PTS-STARTPTS[k%d];[c%d][k%d]alphamerge", g.rw(), g.rh(), f3(len), mi, mi, mi));
                    }
                    f.append(fades).append(see(t)).append(",setpts=PTS+").append(f3(at)).append("/TB[p").append(mi).append("];");
                    f.append("[b").append(b).append("][p").append(mi).append(String.format(Locale.ROOT, "]overlay=x=%d:y=%d:eof_action=pass:enable='between(t,%s,%s)'[b%d];", g.rx(), g.ry(), f3(at), f3(at + len), b + 1));
                }
                b++;
                if (!s.picture() && s.sound() && !U.truthy(it, "mute") && !U.truthy(t, "mute") && Media.hasAudio(s.file())) sounds.add(soundChain(f, mi, it, len, sp, trackVol(t)));   // its own sound
            }
        }
        f.append("[b").append(b).append("]format=yuv420p[v];");
        for (Map<String, Object> it : items) {
            Map<String, Object> t = tracks.get(U.str(it, "track"));
            if (!"audio".equals(U.str(t, "kind")) || U.truthy(t, "mute")) continue;
            Src s = srcs.get(U.str(it, "id"));
            double at = U.num(it, "at"), len = Math.min(U.num(it, "len"), total - at), sp = speed(it);
            if (len < 0.04 || s.picture() || !Media.hasAudio(s.file())) continue;
            if (U.truthy(it, "loop")) cmd.addAll(List.of("-stream_loop", "-1"));
            cmd.addAll(List.of("-i", s.file().toString()));
            (U.truthy(t, "duck") ? ducked : sounds).add(soundChain(f, in, it, len, sp, trackVol(t)));
            in++;
        }
        f.append("anullsrc=r=44100:cl=stereo,atrim=duration=").append(f3(total)).append("[s0];");
        StringBuilder mix = new StringBuilder("[s0]");
        for (String s : sounds) mix.append(s);
        f.append(mix).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0[m];", sounds.size() + 1));
        String main = "[m]";
        if (!ducked.isEmpty()) {   // ducked tracks (music) go quieter while anything else sounds
            f.append("anullsrc=r=44100:cl=stereo,atrim=duration=").append(f3(total)).append("[s1];[s1]");
            for (String s : ducked) f.append(s);
            f.append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0[dk];", ducked.size() + 1));
            f.append("[m]asplit=2[m1][m2];[dk][m1]sidechaincompress=threshold=0.04:ratio=8:attack=20:release=400[dkd];[m2][dkd]amix=inputs=2:duration=first:normalize=0[md];");
            main = "[md]";
        }
        String level = "normal".equals(U.str(doc, "loudness")) ? "loudnorm=I=-16:TP=-1.5:LRA=11,aresample=44100," : "";
        double ef = Math.min(doc.get("end_fade") == null ? 1 : U.num(doc, "end_fade"), total / 2);
        f.append(main).append(level).append("alimiter=limit=0.891:level=false").append(ef > 0 ? ",afade=t=out:st=" + f3(total - ef) + ":d=" + f3(ef) : "").append("[aout]");
        cmd.addAll(List.of("-filter_complex", f.toString(), "-map", "[v]", "-map", "[aout]", "-t", f3(total), "-r", "30"));
        cmd.addAll(Media.encode());
        cmd.addAll(List.of("-progress", "pipe:1", "-nostats", dst.toString()));
        return new Job(cmd, total, temps);
    }

    // ------------------------------------------------------------ (2026-12-08, Ayan) a piece placed on the frame
    /* A piece on a video track may be moved and sized on the frame (box {x, y, w, h}: its place, fractions of the frame;
     * none = the whole frame), have its edges cut off (crop {l, t, r, b}: fractions of its own picture) and be cut into
     * a shape (shape: rounded (round: the corners, a fraction of its shorter side), circle (an oval in its box), heart,
     * star or diamond). Fit: all of what's left of it shows in the box (smaller, centred); fill: it covers the box (its
     * edges cut). The page draws it the same way (film-editor.js feGeo, feShapePath). */
    static final List<String> SHAPES = List.of("rect", "rounded", "circle", "heart", "star", "diamond");

    static boolean placed(Map<String, Object> it) {
        return it.get("box") instanceof Map || it.get("crop") instanceof Map || (U.truthy(it, "shape") && !"rect".equals(U.str(it, "shape")));
    }

    /** Where it's drawn: its size (rw × rh, even) and place (rx, ry) on the frame, and the filters that make it that size. */
    record Geo(int rw, int rh, int rx, int ry, String chain) {}

    static int even(double v) { return Math.max(2, (int) Math.round(v / 2) * 2); }

    static Geo geo(Map<String, Object> it, int w, int h, int[] dims) {
        Map<String, Object> bx = U.map(it.get("box")), cr = U.map(it.get("crop"));
        double x = bx.isEmpty() ? 0 : U.num(bx, "x"), y = bx.isEmpty() ? 0 : U.num(bx, "y"), bw = bx.isEmpty() ? 1 : U.num(bx, "w"), bh = bx.isEmpty() ? 1 : U.num(bx, "h");
        int sw = dims[0] > 0 ? dims[0] : w, sh = dims[1] > 0 ? dims[1] : h;
        int cx = (int) Math.floor(sw * U.num(cr, "l")), cy = (int) Math.floor(sh * U.num(cr, "t"));
        int cw = Math.max(2, (int) Math.floor(sw * (1 - U.num(cr, "l") - U.num(cr, "r")))), ch = Math.max(2, (int) Math.floor(sh * (1 - U.num(cr, "t") - U.num(cr, "b"))));
        cw = Math.min(cw, sw - cx); ch = Math.min(ch, sh - cy);
        double pw = bw * w, ph = bh * h;
        String crop = String.format(Locale.ROOT, "crop=%d:%d:%d:%d", cw, ch, cx, cy);
        if ("fill".equals(U.str(it, "fit"))) {   // it covers the box: scaled up to cover, the middle kept
            double k = Math.max(pw / cw, ph / ch);
            int rw = even(pw), rh = even(ph), sx = Math.max(rw, even(cw * k + 1)), sy = Math.max(rh, even(ch * k + 1));
            return new Geo(rw, rh, (int) Math.round(x * w), (int) Math.round(y * h), String.format(Locale.ROOT, "%s,scale=%d:%d,crop=%d:%d:(iw-ow)/2:(ih-oh)/2,setsar=1", crop, sx, sy, rw, rh));
        }
        double k = Math.min(pw / cw, ph / ch);
        int rw = even(cw * k), rh = even(ch * k);
        return new Geo(rw, rh, (int) Math.round(x * w + (pw - rw) / 2), (int) Math.round(y * h + (ph - rh) / 2), String.format(Locale.ROOT, "%s,scale=%d:%d,setsar=1", crop, rw, rh));
    }

    /** Its shape as a grey picture (white: shown), or null when it's a plain rectangle. */
    static Path mask(Geo g, String shape, double round, Path dir) throws java.io.UncheckedIOException {
        java.awt.Shape sh = shape(shape, round, g.rw(), g.rh());
        if (sh == null) return null;
        java.awt.image.BufferedImage im = new java.awt.image.BufferedImage(g.rw(), g.rh(), java.awt.image.BufferedImage.TYPE_BYTE_GRAY);
        java.awt.Graphics2D gr = im.createGraphics();
        gr.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        gr.setColor(java.awt.Color.WHITE);
        gr.fill(sh);
        gr.dispose();
        try {
            Path f = dir.resolve(".mask-" + U.hex(4) + ".png");
            javax.imageio.ImageIO.write(im, "png", f.toFile());
            return f;
        } catch (IOException e) { throw new java.io.UncheckedIOException(e); }
    }

    /** The shape in a box w × h (the page draws the same points: feShapePath). */
    static java.awt.Shape shape(String shape, double round, double w, double h) {
        switch (shape) {
            case "rounded" -> { double r = Math.max(0, Math.min(0.5, round)) * Math.min(w, h); return new java.awt.geom.RoundRectangle2D.Double(0, 0, w, h, 2 * r, 2 * r); }
            case "circle" -> { return new java.awt.geom.Ellipse2D.Double(0, 0, w, h); }
            case "diamond" -> { java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double(); p.moveTo(w / 2, 0); p.lineTo(w, h / 2); p.lineTo(w / 2, h); p.lineTo(0, h / 2); p.closePath(); return p; }
            case "star" -> {
                java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
                for (int k = 0; k < 10; k++) { double a = Math.toRadians(-90 + 36 * k), r = k % 2 == 0 ? 0.5 : 0.2; double px = w * (0.5 + r * Math.cos(a)), py = h * (0.55 + r * Math.sin(a)); if (k == 0) p.moveTo(px, py); else p.lineTo(px, py); }
                p.closePath();
                return p;
            }
            case "heart" -> {
                java.awt.geom.Path2D.Double p = new java.awt.geom.Path2D.Double();
                p.moveTo(.5 * w, .95 * h);
                p.curveTo(.2 * w, .72 * h, 0, .55 * h, 0, .32 * h); p.curveTo(0, .14 * h, .14 * w, .02 * h, .3 * w, .02 * h); p.curveTo(.4 * w, .02 * h, .47 * w, .08 * h, .5 * w, .17 * h);
                p.curveTo(.53 * w, .08 * h, .6 * w, .02 * h, .7 * w, .02 * h); p.curveTo(.86 * w, .02 * h, w, .14 * h, w, .32 * h); p.curveTo(w, .55 * h, .8 * w, .72 * h, .5 * w, .95 * h);
                p.closePath();
                return p;
            }
            default -> { return null; }
        }
    }

    /** What's wrong with a piece's place, crop and shape, or null. */
    static String placeError(Map<String, Object> it, String kind) {
        boolean any = it.get("box") != null || it.get("crop") != null || it.get("shape") != null || it.get("round") != null;
        if (any && !"video".equals(kind)) return "only a piece on a video track has a place, crop or shape";
        if (it.get("box") != null) {
            Map<String, Object> b = U.map(it.get("box"));
            if (!(it.get("box") instanceof Map) || !inRange(b.get("x"), -1, 1.98) || !inRange(b.get("y"), -1, 1.98) || !inRange(b.get("w"), 0.02, 3) || !inRange(b.get("h"), 0.02, 3))
                return "its place (box) is {x, y: -1 to 2, w, h: 0.02 to 3}, fractions of the frame";
        }
        if (it.get("crop") != null) {
            Map<String, Object> c = U.map(it.get("crop"));
            if (!(it.get("crop") instanceof Map)) return "its crop is {l, t, r, b}";
            for (String k : List.of("l", "t", "r", "b")) if (c.get(k) != null && !inRange(c.get(k), 0, 0.9)) return "each edge of its crop is 0 to 0.9";
            if (U.num(c, "l") + U.num(c, "r") > 0.95 || U.num(c, "t") + U.num(c, "b") > 0.95) return "its crop leaves at least 5% of it";
        }
        if (it.get("shape") != null && !SHAPES.contains(U.str(it, "shape"))) return "its shape is " + String.join(", ", SHAPES);
        if (it.get("round") != null && !inRange(it.get("round"), 0, 0.5)) return "its corners (round) are 0 to 0.5";
        return null;
    }

    /** (2026-12-08) A track's volume as a factor (1 when it has none), and a video track's opacity as a filter ("" when it has none). */
    static double trackVol(Map<String, Object> t) { return t.get("volume") instanceof Number n ? n.doubleValue() / 100 : 1; }
    static String see(Map<String, Object> t) {
        return t.get("opacity") instanceof Number n && n.doubleValue() < 100 - 1e-6 ? String.format(Locale.ROOT, ",lutyuv=a=val*%.4f", Math.max(0, n.doubleValue()) / 100) : "";
    }

    /** One piece's sound: cut, sped, its volume (times its track's) and fades, delayed to its place. Returns its label. */
    static String soundChain(StringBuilder f, int in, Map<String, Object> it, double len, double sp, double trackVol) {
        StringBuilder tempo = new StringBuilder();
        double s = sp;
        while (s > 2.0001) { tempo.append(",atempo=2"); s /= 2; }
        while (s < 0.4999) { tempo.append(",atempo=0.5"); s /= 0.5; }
        if (Math.abs(s - 1) > 1e-4) tempo.append(String.format(Locale.ROOT, ",atempo=%.4f", s));
        double vol = it.get("volume") == null ? 100 : U.num(it, "volume");
        double fi = Math.min(U.num(it, "fade_in"), len / 2), fo = Math.min(U.num(it, "fade_out"), len / 2);
        long ms = Math.round(U.num(it, "at") * 1000);
        f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%s:duration=%s,asetpts=PTS-STARTPTS%s,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,apad,atrim=duration=%s,volume=%.3f%s%s,adelay=%d|%d[q%d];",
                in, f3(U.num(it, "in")), f3(len * sp), tempo, f3(len), vol / 100 * trackVol,
                fi > 0 ? ",afade=t=in:st=0:d=" + f3(fi) : "", fo > 0 ? ",afade=t=out:st=" + f3(len - fo) + ":d=" + f3(fo) : "", ms, ms, in));
        return "[q" + in + "]";
    }

    static void run(Job j, String key) {
        U.Run r;
        try { r = U.runLines(j.cmd(), (line) -> {
            if (line.startsWith("out_time_us=")) {
                try { long us = Long.parseLong(line.substring(12).strip()); if (us >= 0) PROGRESS.put(key, U.obj("state", "working", "now", "Exporting", "percent", Math.min(99.0, 100 * us / 1e6 / j.total()))); }
                catch (NumberFormatException ignored) { /* N/A at the start */ }
            }
        });
        } finally { for (Path t : j.temps()) U.deleteQuietly(t); }   // (2026-12-08) its shape masks
        if (r.code() != 0) throw new IllegalStateException(r.err().isEmpty() ? "ffmpeg failed" : U.tail(r.err(), 600));
    }

    static Api.Resp exportReel(String rid) throws IOException { return renderReel(rid, null); }

    /** (2026-12-08, Ayan: "add a save option to the post production … visible on the clips editor > timeline > post
     *  production video, after the Final video"; he chose: keep versions, each can be deleted) POST
     *  /film-editor/reel/&lt;rid&gt;/save {name?}: the edit made into a video of its own, kept as a version
     *  (reel.post_saves, newest first: {id, name, file, duration, built}) in the video's post-production-saves/ folder.
     *  The Final video doesn't change. */
    static Api.Resp saveVersion(String rid, Map<String, Object> body) throws IOException {
        String name = U.str(body, "name").strip();
        if (name.length() > 80) return Api.Resp.err(400, "Its name is at most 80 characters.");
        return renderReel(rid, name);
    }

    /** DELETE /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;: a saved version into Recently deleted (restoring it puts it back in the list). */
    static Api.Resp deleteVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            List<Object> list = new ArrayList<>(U.list(reel.get("post_saves")));
            Map<String, Object> gone = null;
            for (Object o : list) if (U.str(U.map(o), "id").equals(id)) gone = U.map(o);
            if (gone == null) return Api.Resp.err(404, "That saved version isn't there any more.");
            list.remove(gone);
            if (list.isEmpty()) reel.remove("post_saves"); else reel.put("post_saves", list);
            Store.saveReel(reel);
            Bin.put("post-save", "“" + U.str(gone, "name") + "” (post production of “" + U.str(reel, "title") + "”)", List.of(Config.UD.resolve(U.str(gone, "file"))), U.obj("reel", rid, "save", new LinkedHashMap<>(gone)));
            return Api.Resp.ok(U.obj("reel", Model.reelOut(reel)));
        }
    }

    /** POST /film-editor/reel/&lt;rid&gt;/saves/&lt;id&gt;/reveal: shown in Finder. */
    static Api.Resp revealVersion(String rid, String id) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            for (Object o : U.list(reel == null ? null : reel.get("post_saves")))
                if (U.str(U.map(o), "id").equals(id)) { U.run("open", "-R", Config.UD.resolve(U.str(U.map(o), "file")).toString()); return Api.Resp.ok(U.obj("ok", true)); }
        }
        return Api.Resp.err(404, "That saved version isn't there any more.");
    }

    /** The edit made into a video: the Final video (saveName null: ⬇ Export) or a saved version (💾 Save). */
    static Api.Resp renderReel(String rid, String saveName) throws IOException {
        String key = "reel:" + rid;
        if (PROGRESS.containsKey(key) || !BUSY.add(key)) return Api.Resp.err(409, "It's already busy (getting scenes ready or exporting).");
        try { return renderReel(rid, saveName, key); } finally { BUSY.remove(key); }
    }

    static Api.Resp renderReel(String rid, String saveName, String key) throws IOException {
        List<Scene> scenes;
        try { scenes = scenes(rid); }
        catch (IllegalArgumentException e) { return Api.Resp.err(404, e.getMessage()); }
        catch (RuntimeException e) { return Api.Resp.err(500, "A scene couldn't be made ready: " + e.getMessage()); }
        Map<String, Object> doc;
        Map<String, Src> srcs;
        Path out, tmp;
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            Path f = reelDoc(reel);
            doc = Files.isRegularFile(f) ? Store.readJson(f) : laidOut(reel, scenes);
            // (code review 2026-12-08 #19) a scene remade or taken out since the editor opened: say so, rather than
            // exporting something different from the preview
            String was = sceneState(doc, scenes);
            List<Object> notes = new ArrayList<>();
            follow(doc, scenes, notes);
            if (!was.equals(sceneState(doc, scenes))) {
                List<String> said = new ArrayList<>();
                for (Object n : notes) if (!String.valueOf(n).startsWith("New in the video")) said.add(String.valueOf(n));
                return Api.Resp.err(409, "The video changed since the editor opened" + (said.isEmpty() ? "" : " (" + String.join(" ", said) + ")") + ": close the editor and open it again to see it, then export.");
            }
            Map<String, Path> files = new LinkedHashMap<>();
            for (Scene s : scenes) files.put(s.cid(), s.file());
            if (saveName == null) {
                out = Store.reelDir(reel).resolve("post-production.mp4");
                tmp = Store.reelDir(reel).resolve(".post-production-" + U.hex(3) + ".making.mp4");
            } else {
                Path dir = Store.reelDir(reel).resolve("post-production-saves");
                Files.createDirectories(dir);
                String n = U.slug(saveName.isEmpty() ? "version" : saveName, "version");
                out = dir.resolve(n + "-" + U.hex(3) + ".mp4");
                tmp = dir.resolve(".making-" + U.hex(3) + ".mp4");
            }
            srcs = sources(doc, "video-" + rid, files);
        }
        Job job;
        try { job = job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Api.Resp.err(500, "A shape couldn't be made: " + e.getMessage()); }
        PROGRESS.put(key, U.obj("state", "working", "now", saveName == null ? "Exporting" : "Saving", "percent", 0.0));
        try { run(job, key); }
        catch (RuntimeException e) { U.deleteQuietly(tmp); return Api.Resp.err(500, (saveName == null ? "The export" : "Saving") + " failed: " + e.getMessage()); }
        finally { PROGRESS.remove(key); }
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) { U.deleteQuietly(tmp); return Api.Resp.err(409, "The video was deleted while it was exported."); }
            Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
            if (saveName != null) {   // a version of its own: the Final video stays as it is
                List<Object> list = new ArrayList<>(U.list(reel.get("post_saves")));
                Map<String, Object> v = U.obj("id", "ps-" + U.hex(3), "name", saveName.isEmpty() ? "Version " + (list.size() + 1) : saveName, "file", Store.udRel(out),
                        "duration", Media.duration(out), "built", U.stamp());
                list.add(0, v);
                reel.put("post_saves", list);
                Store.saveReel(reel);
                return Api.Resp.ok(warned(U.obj("save", v, "reel", Model.reelOut(reel)), leftOut(doc, srcs)));
            }
            reel.put("post", U.obj("file", Store.udRel(out), "duration", Media.duration(out), "built", U.stamp(), "use", true));
            useEdited(reel);
            Store.saveReel(reel);
            return Api.Resp.ok(warned(U.obj("post", reel.get("post"), "reel", Model.reelOut(reel)), leftOut(doc, srcs)));
        }
    }

    /** The edited video becomes the Final video; the compiled one is kept as final_compiled. Under the lock. */
    static void useEdited(Map<String, Object> reel) {
        Map<String, Object> post = U.map(reel.get("post"));
        if (!U.str(reel, "final").equals(U.str(post, "file"))) {
            if (U.truthy(reel, "final")) reel.put("final_compiled", U.obj("file", reel.get("final"), "duration", reel.get("final_duration"), "built", reel.get("final_built"), "stale", U.truthy(reel, "final_stale")));
            reel.put("final", U.str(post, "file"));
        }
        reel.put("final_duration", U.num(post, "duration"));
        reel.put("final_built", U.str(post, "built"));
        reel.put("final_stale", false);
        if (!U.truthy(reel, "final_format")) reel.put("final_format", Model.projectFormat(Model.project(reel)));
        post.put("use", true);
        post.remove("stale");
        captionsFollow(reel);
    }

    /** A captioned version is current only while the Final video is the one it was made from (its "from"); older ones without it go out of date. */
    static void captionsFollow(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (!U.truthy(cap, "file")) return;
        cap.put("stale", !U.str(cap, "from").equals(Library.captionSource(reel)));
        reel.put("captioned", cap);
    }

    static Api.Resp use(String rid, boolean edited) {
        synchronized (Store.LOCK) {
            Map<String, Object> reel = Store.REELS.get(rid);
            if (reel == null) return Api.Resp.err(404, "That video isn't there any more.");
            Map<String, Object> post = U.map(reel.get("post"));
            if (edited) {
                if (!U.truthy(post, "file") || !Files.isRegularFile(Config.UD.resolve(U.str(post, "file")))) return Api.Resp.err(400, "There's no edited video yet: export it first.");
                useEdited(reel);
            } else {
                Map<String, Object> c = U.map(reel.get("final_compiled"));
                if (!U.truthy(c, "file")) return Api.Resp.err(400, "There's no compiled video to go back to: press Compile.");
                reel.put("final", c.get("file"));
                reel.put("final_duration", c.get("duration"));
                reel.put("final_built", c.get("built"));
                reel.put("final_stale", U.truthy(c, "stale"));
                reel.remove("final_compiled");
                post.put("use", false);
                captionsFollow(reel);
            }
            Store.saveReel(reel);
            return Api.Resp.ok(U.obj("reel", Model.reelOut(reel)));
        }
    }

    // ------------------------------------------------------------ projects of its own
    static Path projectFile(String id) { return space(id).resolve("project.json"); }

    static List<Object> projects() throws IOException {
        List<Object> out = new ArrayList<>();
        if (!Files.isDirectory(home())) return out;
        try (DirectoryStream<Path> ds = Files.newDirectoryStream(home(), "fp-*")) {
            for (Path d : ds) {
                Path f = d.resolve("project.json");
                if (!Files.isRegularFile(f)) continue;
                Map<String, Object> doc = Store.readJson(f);
                out.add(U.obj("id", d.getFileName().toString(), "name", U.str(doc, "name"), "w", doc.get("w"), "h", doc.get("h"), "items", U.list(doc.get("items")).size(), "changed", U.str(doc, "changed")));
            }
        }
        out.sort((a, b) -> U.str(U.map(b), "changed").compareTo(U.str(U.map(a), "changed")));
        return out;
    }

    static final Map<String, int[]> RATIOS = Map.of("vertical", new int[]{1080, 1920}, "landscape", new int[]{1920, 1080}, "square", new int[]{1080, 1080}, "portrait", new int[]{1080, 1350});

    static Api.Resp newProject(Map<String, Object> body) {
        String name = U.str(body, "name").strip();
        if (name.isEmpty() || name.length() > 120) return Api.Resp.err(400, "Give it a name (at most 120 characters).");
        int[] wh = RATIOS.get(U.str(body, "ratio").isEmpty() ? "vertical" : U.str(body, "ratio"));
        if (wh == null) return Api.Resp.err(400, "ratio is vertical, landscape, square or portrait.");
        String id = "fp-" + U.hex(3);
        Map<String, Object> doc = U.obj("name", name, "w", wh[0], "h", wh[1], "end_fade", 0.0,
                "tracks", List.of(track("v2", "video", "Overlay"), track("v1", "video", "Video"), track("a1", "audio", "Sound 1"), track("a2", "audio", "Sound 2"), track("a3", "audio", "Music")),
                "items", List.of(), "media", List.of(), "changed", U.stamp());
        Store.writeJson(projectFile(id), doc);
        return Api.Resp.ok(U.obj("id", id, "doc", doc));
    }

    static Api.Resp openProject(String id) {
        Path f = projectFile(id);
        if (!Files.isRegularFile(f)) return Api.Resp.err(404, "No such project.");
        Map<String, Object> doc = Store.readJson(f);
        List<Object> notes = new ArrayList<>();
        for (Map<String, Object> x : U.maps(doc.get("media")))
            if (!Files.isRegularFile(space(id).resolve("media").resolve(U.str(x, "file")))) notes.add("“" + U.str(x, "name") + "” isn't in its folder any more.");
        Map<String, Object> urls = new LinkedHashMap<>();
        for (Map<String, Object> x : U.maps(doc.get("media"))) urls.put(U.str(x, "id"), url(space(id).resolve("media").resolve(U.str(x, "file"))));
        synchronized (Store.LOCK) { return Api.Resp.ok(U.obj("id", id, "doc", doc, "notes", notes, "media_urls", urls, "catalog", catalog(doc), "space", id)); }
    }

    static Api.Resp saveProject(String id, Map<String, Object> body) {
        if (!Files.isRegularFile(projectFile(id))) return Api.Resp.err(404, "No such project.");
        Map<String, Object> doc = U.map(body.get("doc"));
        synchronized (Store.LOCK) {
            String bad = error(doc, id, false);
            if (bad != null) return Api.Resp.err(400, bad);
        }
        untangle(doc);   // (2026-12-08)
        Map<String, Object> out = clean(doc);
        out.put("changed", U.stamp());
        Store.writeJson(projectFile(id), out);
        return Api.Resp.ok(U.obj("saved", true));
    }

    static Api.Resp deleteProject(String id) {
        if (!Files.isDirectory(space(id))) return Api.Resp.err(404, "No such project.");
        String name = U.str(Store.readJson(projectFile(id)), "name");
        synchronized (Store.LOCK) { Bin.put("file", "Film editor project “" + name + "”", List.of(space(id)), U.obj()); }
        return Api.Resp.ok(U.obj("deleted", id));
    }

    static Api.Resp exportProject(String id, Map<String, Object> body) throws IOException {
        Path f = projectFile(id);
        if (!Files.isRegularFile(f)) return Api.Resp.err(404, "No such project.");
        String key = "project:" + id;
        if (!BUSY.add(key)) return Api.Resp.err(409, "It's already exporting.");
        try { return exportProject(id, body, f, key); } finally { BUSY.remove(key); }
    }

    static Api.Resp exportProject(String id, Map<String, Object> body, Path f, String key) throws IOException {
        Map<String, Object> doc = Store.readJson(f);
        Path dir = space(id).resolve("exports");
        Files.createDirectories(dir);
        Path out = dir.resolve(U.slug(U.str(doc, "name"), "film") + "-" + U.stamp().replace(":", "").replace("+", "_").substring(0, 15) + ".mp4");
        Path tmp = dir.resolve(".making-" + U.hex(3) + ".mp4");
        Map<String, Src> srcs;
        synchronized (Store.LOCK) {
            String bad = error(doc, id, false);
            if (bad != null) return Api.Resp.err(400, bad);
            srcs = sources(doc, id, Map.of());
        }
        Job job;
        try { job = job(doc, srcs, tmp); } catch (IllegalArgumentException e) { return Api.Resp.err(400, e.getMessage()); } catch (java.io.UncheckedIOException e) { return Api.Resp.err(500, "A shape couldn't be made: " + e.getMessage()); }
        PROGRESS.put(key, U.obj("state", "working", "now", "Exporting", "percent", 0.0));
        try { run(job, key); }
        catch (RuntimeException e) { U.deleteQuietly(tmp); return Api.Resp.err(500, "The export failed: " + e.getMessage()); }
        finally { PROGRESS.remove(key); }
        Files.move(tmp, out, StandardCopyOption.REPLACE_EXISTING);
        if (U.truthy(body, "reveal")) U.run("open", "-R", out.toString());
        return Api.Resp.ok(warned(U.obj("file", Store.udRel(out), "url", url(out), "duration", Media.duration(out)), leftOut(doc, srcs)));
    }

    static Map<String, Object> warned(Map<String, Object> answer, String warning) { if (warning != null) answer.put("warning", warning); return answer; }

    // ------------------------------------------------------------ files brought in, stills
    /** Which folder a request's things go in: a project's, or a studio video's ("video-<rid>"). */
    static String spaceOf(Map<String, String> query, Map<String, Object> body) {
        String rid = query.containsKey("reel") ? query.get("reel") : U.str(body, "reel"), pid = query.containsKey("project") ? query.get("project") : U.str(body, "project");
        if (!pid.isEmpty()) return pid.matches("fp-[0-9a-f]{6}") && Files.isRegularFile(projectFile(pid)) ? pid : null;
        synchronized (Store.LOCK) { return Store.REELS.containsKey(rid) ? "video-" + rid : null; }
    }

    static Api.Resp upload(Api.Req q) throws IOException {
        try {
            String sp = spaceOf(q.query(), U.obj());
            if (sp == null) return Api.Resp.err(404, "Open a project or a video first.");
            if (q.upload() == null) return Api.Resp.err(400, "Send a file.");
            String ext = Main.ext(Path.of(q.filename()));
            String kind = Main.VIDEO_EXT.contains(ext) ? "video" : Library.AUDIO_EXT.contains(ext) ? "audio" : IMAGE_EXT.contains(ext) ? "image" : null;
            if (kind == null) return Api.Resp.err(400, "Bring in a video (mp4, mov, webm, m4v), a sound (mp3, m4a, wav, aac, ogg, flac) or a picture (png, jpg, webp).");
            Path dir = space(sp).resolve("media");
            Files.createDirectories(dir);
            String id = "m-" + U.hex(3);
            Path dst = dir.resolve(id + ext);
            Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
            double d = kind.equals("image") ? 0 : Media.duration(dst);
            if (!kind.equals("image") && d <= 0) { U.deleteQuietly(dst); return Api.Resp.err(400, "That file couldn't be read as " + kind + "."); }
            String name = U.cut(U.stem(Path.of(q.filename()).getFileName().toString()), 80);
            return Api.Resp.ok(U.obj("media", U.obj("id", id, "file", dst.getFileName().toString(), "name", name, "kind", kind, "duration", U.round3(d), "sound", !kind.equals("image") && Media.hasAudio(dst)), "url", url(dst)));
        } finally { if (q.upload() != null) U.deleteQuietly(q.upload()); }
    }

    static Api.Resp frame(Map<String, Object> body) throws IOException {
        String sp = spaceOf(Map.of(), body);
        if (sp == null) return Api.Resp.err(404, "Open a project or a video first.");
        Map<String, Object> it = U.obj("src", U.map(body.get("src")));
        Src s;
        Map<String, Object> doc = sp.startsWith("fp-") ? Store.readJson(projectFile(sp)) : U.obj();
        if (sp.startsWith("video-")) synchronized (Store.LOCK) {   // (code review 2026-12-08 #15) its files brought in are in its own edit list
            Map<String, Object> reel = Store.REELS.get(sp.substring(6));
            if (reel != null && Files.isRegularFile(reelDoc(reel))) doc = Store.readJson(reelDoc(reel));
        }
        if (sp.startsWith("video-") && U.map(body.get("src")).containsKey("scene")) {
            Map<String, Path> files = new LinkedHashMap<>();
            for (Scene x : scenes(sp.substring(6))) files.put(x.cid(), x.file());
            synchronized (Store.LOCK) { s = resolve(doc, it, sp, files); }
        } else synchronized (Store.LOCK) { s = resolve(doc, it, sp, Map.of()); }
        if (s == null || !Files.isRegularFile(s.file())) return Api.Resp.err(404, "That piece's file isn't there.");
        Path dir = space(sp).resolve("frames");
        Files.createDirectories(dir);
        String name = "fr-" + U.hex(4) + ".png";
        Path dst = dir.resolve(name);
        double t = Math.max(0, U.num(body, "t"));
        U.Run r = s.picture() ? U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", s.file().toString(), "-frames:v", "1", dst.toString()), null)
                : U.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", f3(t), "-i", s.file().toString(), "-frames:v", "1", dst.toString()), null);
        if (r.code() != 0 || !Files.isRegularFile(dst)) return Api.Resp.err(500, "Couldn't take a still there: " + U.tail(r.err(), 300));
        return Api.Resp.ok(U.obj("frame", name, "url", url(dst)));
    }
}
