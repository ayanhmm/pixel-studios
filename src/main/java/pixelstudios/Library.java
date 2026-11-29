package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * The owner's own media in Connections, and what's added to a finished video after the clips are joined.
 *
 * <ul>
 *   <li><b>Audio</b> (Catalog → Audios): music and voiceovers, user-data/media/audio/&lt;id&gt;.json with the file in
 *       user-data/media/audio/files/. A video may get audio tracks at Build: {@code reel.audio = {clip_volume, tracks: [{id,
 *       volume, start, offset, loop}]}} (volumes in %, start = when it comes in, offset = where in the track it starts).</li>
 *   <li><b>Images</b> (Catalog → Images): pictures uploaded, or thumbnails kept for later, user-data/media/image-library/&lt;id&gt;.json
 *       with the picture in images/library/. Thumbnails can be made from them.</li>
 *   <li><b>Captioned version</b>: the finished video sent to a caption site and brought back with burned-in captions,
 *       {@code reel.captioned = {file, site, status: waiting | ready, use, stale}}. When it's ready and current, it's what's posted.</li>
 * </ul>
 */
final class Library {
    private Library() {}

    static final Set<String> AUDIO_EXT = Set.of(".mp3", ".m4a", ".wav", ".aac", ".ogg", ".flac");

    static Path audioDir() { return Layout.dir("audio"); }
    static Path imageDir() { return Layout.dir("image-library"); }

    static List<Object> list(Map<String, Map<String, Object>> m) {
        List<Object> out = new ArrayList<>(m.values());
        out.sort((a, b) -> U.str(U.map(b), "created").compareTo(U.str(U.map(a), "created")));   // newest first
        return out;
    }

    static Map<String, Object> audioOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        return o;
    }

    static Map<String, Object> imageOut(Map<String, Object> a) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(a);
        o.put("url", "user-data/" + U.str(a, "file"));
        o.put("kind", !U.str(a, "lottie").isEmpty() ? "lottie" : U.str(a, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");   // an animation (its picture is its still), drawn in code, or a picture
        if (!U.str(a, "lottie").isEmpty()) o.put("lottie_url", "user-data/" + U.str(a, "lottie"));
        if (!o.containsKey("tags")) o.put("tags", List.of());
        return o;
    }

    static double r4(double v) { return Math.round(v * 10000) / 10000.0; }

    // ------------------------------------------------------------ details: description, source, aliases
    /** Aliases as given (a list, or text with commas or new lines): trimmed, no repeats (case ignored), at most 30 of at
     *  most 100 characters; null if bad. An alias is another name to find it by (the search it was saved from). */
    static List<Object> aliases(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split("[,\\n]")) : U.list(v)) {
            String t = String.valueOf(o).strip().replaceAll("\\s+", " ");
            if (t.isEmpty() || out.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(t))) continue;
            if (t.length() > 100 || out.size() >= 30) return null;
            out.add(t);
        }
        return out;
    }

    /** Why the details in body (description, source, aliases) can't be kept, or null. */
    static String detailsError(Map<String, Object> body) {
        if (body.containsKey("description") && U.str(body, "description").length() > 2000) return "A description is at most 2000 characters.";
        if (body.containsKey("source") && U.str(body, "source").length() > 120) return "source is at most 120 characters.";
        if (body.containsKey("aliases") && aliases(body.get("aliases")) == null) return "At most 30 aliases, each at most 100 characters.";
        return null;
    }

    static void applyDetails(Map<String, Object> e, Map<String, Object> body) {
        if (body.containsKey("description")) { String d = U.str(body, "description").strip(); if (d.isEmpty()) e.remove("description"); else e.put("description", d); }
        if (body.containsKey("source") && !U.str(body, "source").isBlank()) e.put("source", U.str(body, "source").strip());
        if (body.containsKey("aliases")) { List<Object> a = aliases(body.get("aliases")); if (a == null || a.isEmpty()) e.remove("aliases"); else e.put("aliases", a); }
    }

    /** Adds the words it was found with as an alias (saved from a search). Call under the lock; the caller writes it. */
    static boolean addAlias(Map<String, Object> e, String words) {
        String w = words == null ? "" : words.strip().replaceAll("\\s+", " ");
        if (w.isEmpty() || w.length() > 100) return false;
        List<Object> a = new ArrayList<>(U.list(e.get("aliases")));
        if (a.stream().anyMatch(x -> String.valueOf(x).equalsIgnoreCase(w)) || w.equalsIgnoreCase(U.str(e, "name"))) return false;
        if (a.size() >= 30) a.remove(0);
        a.add(w);
        e.put("aliases", a);
        return true;
    }

    /** The tags older saves added for where a file came from (now its source field): taken off, once. */
    static final Map<String, String> SOURCE_TAGS = Map.of("commons", "wikimedia commons", "openverse", "openverse", "lottiefiles", "lottiefiles");

    static void dropSourceTags(Map<String, Map<String, Object>> all, java.util.function.Function<String, Path> path) {
        for (Map<String, Object> e : all.values()) {
            String t = SOURCE_TAGS.get(U.str(e, "source"));
            if (t == null || !U.list(e.get("tags")).contains(t)) continue;
            List<Object> tags = new ArrayList<>(U.list(e.get("tags")));
            tags.remove(t);
            e.put("tags", tags);
            Store.writeJson(path.apply(U.str(e, "id")), e);
        }
    }

    /** Tags as given (a list, or text with commas): lower case, trimmed, at most 12 of at most 30 characters; null if bad. */
    static List<Object> tags(Object v) {
        List<Object> out = new ArrayList<>();
        if (v == null) return out;
        for (Object o : v instanceof String s ? List.of((Object[]) s.split(",")) : U.list(v)) {
            String t = String.valueOf(o).strip().toLowerCase(Locale.ROOT).replaceAll("\\s+", " ");
            if (t.isEmpty() || out.contains(t)) continue;
            if (t.length() > 30 || out.size() >= 12) return null;
            out.add(t);
        }
        return out;
    }

    /** user-data/media/image-index.json: every image in one file (id, name, kind, tags, rig, file, licence, source), so
     *  an AI agent (or anything else) finds an image that's already here with one read, before looking anywhere else.
     *  Written again after every change; never versioned. */
    static Path indexPath() { return Layout.dir("images").getParent().resolve("image-index.json"); }

    static void writeIndex() {
        try {
            List<Object> all = new ArrayList<>();
            for (Object o : list(Store.IMAGES)) {
                Map<String, Object> x = U.map(o), e = new java.util.LinkedHashMap<>();
                for (String k : List.of("id", "name", "description", "aliases", "tags", "rig", "file", "source", "license", "license_name", "creator", "credit", "landing", "lottie", "transparent", "hidden", "parent", "accuracy", "created")) if (x.get(k) != null && !"".equals(x.get(k))) e.put(k, x.get(k));
                e.put("kind", !U.str(x, "lottie").isEmpty() ? "lottie" : U.str(x, "file").toLowerCase(Locale.ROOT).endsWith(".svg") ? "svg" : "picture");
                e.put("url", "/user-data/" + U.str(x, "file"));
                all.add(e);
            }
            Map<String, Object> idx = U.obj("_note", "Every image in Pixel Studios (Catalog → Images), kept up to date by the studio. Check here first: use an image that's already here before searching online or making one.",
                    "updated", U.stamp(), "count", (long) all.size(), "images", all);
            Path p = indexPath(), tmp = p.resolveSibling(p.getFileName() + ".tmp");
            Files.createDirectories(p.getParent());
            Files.writeString(tmp, Json.pretty(idx));
            Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE);
        } catch (IOException e) {
            System.err.println("Couldn't write the image index: " + e.getMessage());
        }
    }

    /** A new picture in the image library, from a file saved in user-data/; an SVG's rig parts are noted. */
    static Map<String, Object> addImage(String title, String saved, String source, List<Object> tags) throws IOException {
        Map<String, Object> e = U.obj("id", "img-" + U.hex(3), "name", title, "file", saved, "source", source, "tags", tags, "created", U.stamp());
        Boolean bare = Transparency.ofFile(Config.UD.resolve(saved));   // no background: it can be a prop
        if (bare != null) e.put("transparent", bare);
        if (saved.endsWith(".svg")) {
            List<String> rig = Images.rigParts(Files.readString(Config.UD.resolve(saved)));
            if (!rig.isEmpty()) e.put("rig", rig);
        }
        Store.IMAGES.put(U.str(e, "id"), e);
        Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
        writeIndex();   // user-data/media/image-index.json has every picture, uploads too
        return e;
    }

    /** A file name that's free in dir, readable, from the name the owner gave (never replacing a file). */
    static Path freeFile(Path dir, String name, String ext) throws IOException {
        Files.createDirectories(dir);
        String base = name.replaceAll("[/\\\\:*?\"<>|\\p{Cntrl}]+", " ").strip();
        if (base.isEmpty()) base = "file";
        if (base.length() > 60) base = base.substring(0, 60).strip();
        Path f = dir.resolve(base + ext);
        for (int n = 2; Files.exists(f); n++) f = dir.resolve(base + " (" + n + ")" + ext);
        return f;
    }

    /** Keep a picture already in user-data/media/images/ in the image library too (a copy, so each can go its own way). */
    static Map<String, Object> keepImage(Path src, String name, String source) throws IOException {
        String ext = src.toString().toLowerCase(Locale.ROOT).endsWith(".png") ? ".png" : ".jpg";
        Path dst = freeFile(Layout.dir("images").resolve("library"), name, ext);
        Files.copy(src, dst);
        Map<String, Object> e = U.obj("id", "img-" + U.hex(3), "name", name, "file", Store.udRel(dst), "source", source, "created", U.stamp());
        Boolean bare = Transparency.ofFile(dst);
        if (bare != null) e.put("transparent", bare);
        Store.IMAGES.put(U.str(e, "id"), e);
        Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
        writeIndex();
        writeIndex();
        return e;
    }

    // ------------------------------------------------------------ /api/audio, /api/images
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty()) return null;
        Map<String, Object> body = q.body();
        if (parts.get(0).equals("audio")) {
            if (q.is("POST", "audio", "upload")) {   // raw file, header X-Filename; ?name=&kind=music|voice
                Path name = Path.of(q.filename()).getFileName();
                String ext = Main.ext(name);
                if (q.upload() == null || !AUDIO_EXT.contains(ext)) return Api.Resp.err(400, "Choose an audio file (MP3, M4A, WAV, AAC, OGG or FLAC).");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = name.toString().replaceFirst("\\.[^.]*$", "");
                String kind = List.of("voice", "effect").contains(q.query().getOrDefault("kind", "")) ? q.query().get("kind") : "music";
                Path dst = freeFile(audioDir().resolve("files"), title, ext);
                Files.move(q.upload(), dst, StandardCopyOption.REPLACE_EXISTING);
                double d = Media.duration(dst);
                if (d <= 0) { Files.deleteIfExists(dst); return Api.Resp.err(400, "That file couldn't be read as audio."); }
                Map<String, Object> a = U.obj("id", "aud-" + U.hex(3), "name", title, "kind", kind, "file", Store.udRel(dst), "duration", d,
                        "created", U.stamp(), "note", "");
                Store.AUDIO.put(U.str(a, "id"), a);
                Store.writeJson(audioDir().resolve(U.str(a, "id") + ".json"), a);
                return Api.Resp.ok(audioOut(a));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> a = Store.AUDIO.get(parts.get(1));
            if (a == null) return Api.Resp.err(404, "No such audio.");
            if (q.method().equals("POST")) {   // rename, kind, a note (for example its licence), details
                String badDetails = detailsError(body);
                if (badDetails != null) return Api.Resp.err(400, badDetails);
                applyDetails(a, body);
                if (body.containsKey("hidden")) { if (U.truthy(body, "hidden")) a.put("hidden", true); else a.remove("hidden"); }   // left out of lists and pickers
                if (body.containsKey("name") && !U.str(body, "name").isBlank()) a.put("name", U.str(body, "name").strip());
                if (List.of("music", "voice", "effect").contains(U.str(body, "kind"))) a.put("kind", U.str(body, "kind"));
                if (body.containsKey("note")) a.put("note", U.str(body, "note").strip());
                if (body.containsKey("tags")) {
                    List<Object> tags = tags(body.get("tags"));
                    if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
                    a.put("tags", tags);
                }
                Store.writeJson(audioDir().resolve(U.str(a, "id") + ".json"), a);
                return Api.Resp.ok(audioOut(a));
            }
            if (q.method().equals("DELETE")) {
                Store.AUDIO.remove(U.str(a, "id"));   // into Recently deleted, to restore or delete for good
                Bin.put("audio", U.str(a, "name"), java.util.Arrays.asList(Bin.ud(U.str(a, "file")), audioDir().resolve(U.str(a, "id") + ".json")), U.obj("id", U.str(a, "id")));
                Store.touch(audioDir().resolve(U.str(a, "id") + ".json"));
                return Api.Resp.ok(U.obj("ok", true));
            }
            return null;
        }
        if (parts.get(0).equals("images")) {
            if (q.is("POST", "images", "upload")) {
                if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture.");
                String title = q.query().getOrDefault("name", "").strip();
                if (title.isEmpty()) title = Path.of(q.filename()).getFileName().toString().replaceFirst("\\.[^.]*$", "");
                List<Object> tags = tags(q.query().get("tags"));
                if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
                String saved;
                try { saved = Images.save(q.upload(), q.filename(), "library", title, 2048); }
                catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
                return Api.Resp.ok(imageOut(addImage(title, saved, "upload", tags)));
            }
            if (q.is("POST", "images", "code")) {   // SVG drawn in code, pasted: {name, svg, tags?}
                String title = U.str(body, "name").strip();
                if (title.isEmpty() || title.length() > 80) return Api.Resp.err(400, "Give it a name of at most 80 characters.");
                List<Object> tags = tags(body.get("tags"));
                if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
                String saved;
                try { saved = Images.saveSvg(Layout.dir("images").resolve("library"), U.str(body, "svg"), title); }
                catch (IllegalArgumentException x) { return Api.Resp.err(400, x.getMessage()); }
                return Api.Resp.ok(imageOut(addImage(title, saved, "code", tags)));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> e = Store.IMAGES.get(parts.get(1));
            if (e == null) return Api.Resp.err(404, "No such picture.");
            if (q.method().equals("POST")) {
                String badDetails = detailsError(body);
                if (badDetails != null) return Api.Resp.err(400, badDetails);
                applyDetails(e, body);
                if (body.containsKey("hidden")) { if (U.truthy(body, "hidden")) e.put("hidden", true); else e.remove("hidden"); }
                if (!U.str(body, "name").isBlank()) e.put("name", U.str(body, "name").strip());
                if (body.containsKey("fit")) {   // where the drawing really is in the picture (measured by the page), so scenes ignore its empty margins
                    Map<String, Object> f = U.map(body.get("fit"));
                    double x = U.num(f, "x"), y = U.num(f, "y"), w = U.num(f, "w"), h = U.num(f, "h"), ar = U.num(f, "ar");
                    if (body.get("fit") == null) e.remove("fit");
                    else if (x < 0 || y < 0 || w <= 0 || h <= 0 || x + w > 1.0001 || y + h > 1.0001 || ar <= 0 || ar > 20) return Api.Resp.err(400, "fit is {x, y, w, h} (parts of 1) and ar (width / height)");
                    else e.put("fit", U.obj("x", r4(x), "y", r4(y), "w", r4(w), "h", r4(h), "ar", r4(ar), "v", (long) U.num(f, "v")));
                }
                if (body.containsKey("tags")) {
                    List<Object> tags = tags(body.get("tags"));
                    if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
                    e.put("tags", tags);
                }
                Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
                writeIndex();
                return Api.Resp.ok(imageOut(e));
            }
            if (q.method().equals("DELETE")) {
                Store.IMAGES.remove(U.str(e, "id"));   // into Recently deleted
                Bin.put("image", U.str(e, "name"), java.util.Arrays.asList(Bin.picture(U.str(e, "file")), Lottie.owned(U.str(e, "lottie")), imageDir().resolve(U.str(e, "id") + ".json")), U.obj("id", U.str(e, "id")));
                Store.touch(imageDir().resolve(U.str(e, "id") + ".json"));
                writeIndex();
                return Api.Resp.ok(U.obj("ok", true));
            }
        }
        return null;
    }

    // ------------------------------------------------------------ a video's audio tracks
    /** Why a video's audio setting can't be used, or null. */
    static String audioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("clip_volume") != null && (U.num(a, "clip_volume") < 0 || U.num(a, "clip_volume") > 200)) return "clip_volume must be 0 to 200 (%)";
        List<Map<String, Object>> ts = U.maps(a.get("tracks"));
        if (ts.size() > 8) return "at most 8 sounds";
        for (Map<String, Object> t : ts) {
            if (!Store.AUDIO.containsKey(U.str(t, "id"))) return "there's no audio '" + U.str(t, "id") + "' in Connections";
            if (U.num(t, "volume") < 0 || U.num(t, "volume") > 300) return "a sound's volume must be 0 to 300 (%)";
            for (String k : List.of("start", "end", "offset", "fade_in", "fade_out")) if (U.num(t, k) < 0) return k + " can't be negative";
            if (U.num(t, "end") > 0 && U.num(t, "end") < U.num(t, "start") + 0.2) return "a sound must end after it starts";
        }
        return null;
    }

    /** A video's background music: {id: an audio file, volume 0–100 % (low: 12 by default), fade_in, fade_out 0–10 s}, or null. */
    static String backgroundError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "background_music must be {id, volume?, fade_in?, fade_out?} or null";
        Map<String, Object> b = U.map(o);
        if (!Store.AUDIO.containsKey(U.str(b, "id"))) return "there's no audio '" + U.str(b, "id") + "' in Connections";
        if (b.get("volume") != null && (U.num(b, "volume") < 0 || U.num(b, "volume") > 100)) return "its volume must be 0 to 100 (%)";
        for (String k : List.of("fade_in", "fade_out")) if (b.get(k) != null && (U.num(b, k) < 0 || U.num(b, k) > 10)) return k + " must be 0 to 10 s";
        return null;
    }

    /** The video's sound with its background music added: from the start to the end, looped, quietly under everything. */
    static Map<String, Object> withBackground(Map<String, Object> audio, Map<String, Object> reel) {
        Map<String, Object> b = U.map(reel.get("background_music"));
        String id = U.str(b, "id");
        if (id.isEmpty() || !Store.AUDIO.containsKey(id)) return audio;
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        for (Map<String, Object> t : tracks) if (U.str(t, "id").equals(id)) return audio;   // already one of its sounds
        tracks.add(U.obj("id", id, "volume", b.get("volume") == null ? 12.0 : U.num(b, "volume"), "start", 0.0, "offset", 0.0, "loop", true,
                "fade_in", b.get("fade_in") == null ? 1.0 : U.num(b, "fade_in"), "fade_out", b.get("fade_out") == null ? 2.0 : U.num(b, "fade_out"), "background", true));
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    static final List<String> MODES = List.of("clips", "music", "mix");

    /** A project's sound for its videos: {mode: clips (their own sound only) | music (music instead; clips start muted) |
     *  mix (music over the clips' sound), pool: [audio ids, given out in turn to new videos], volume, loop, fade_in, fade_out, site}. */
    static String projectAudioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("mode") != null && !MODES.contains(U.str(a, "mode"))) return "mode must be clips, music or mix";
        for (Object id : U.list(a.get("pool"))) if (!Store.AUDIO.containsKey(String.valueOf(id))) return "there's no audio '" + id + "' in Connections";
        if (U.num(a, "volume") < 0 || U.num(a, "volume") > 300) return "volume must be 0 to 300 (%)";
        if (U.num(a, "fade_in") < 0 || U.num(a, "fade_out") < 0) return "fades can't be negative";
        if (U.truthy(a, "site") && !"audio".equals(Config.siteKind(Config.allSites().get(U.str(a, "site"))))) return "site must be one of Catalog → Audios";
        return null;
    }

    /** What a video sounds like: its own setting, else the project's (with the music it was given in turn). */
    static Map<String, Object> audioFor(Map<String, Object> project, Map<String, Object> reel) {
        if (reel.get("audio") instanceof Map<?, ?> own) return U.map(own);
        Map<String, Object> pa = U.map(project == null ? null : project.get("audio"));
        String mode = U.str(pa, "mode");
        if (mode.isEmpty() || mode.equals("clips")) return null;
        String pick = U.str(reel, "audio_pick");
        if (!Store.AUDIO.containsKey(pick)) return null;
        Map<String, Object> t = U.obj("id", pick, "volume", pa.get("volume") == null ? (mode.equals("mix") ? 35.0 : 100.0) : U.num(pa, "volume"),
                "start", 0.0, "offset", 0.0, "loop", !pa.containsKey("loop") || U.truthy(pa, "loop"), "fade_in", U.num(pa, "fade_in"), "fade_out", pa.get("fade_out") == null ? 1.0 : U.num(pa, "fade_out"));
        return U.obj("clip_volume", 100.0, "tracks", List.of(t), "from_project", true);
    }

    /** A new video gets the next music and picture from the project's pools (round robin). Call under the lock. */
    static void assignPicks(Map<String, Object> project, Map<String, Object> reel) {
        Map<String, Object> rr = U.map(project.get("rr"));
        List<Object> pool = U.list(U.map(project.get("audio")).get("pool"));
        if (!pool.isEmpty()) {
            long n = (long) U.num(rr, "audio");
            reel.put("audio_pick", String.valueOf(pool.get((int) (n % pool.size()))));
            rr.put("audio", n + 1);
        }
        List<Object> pics = U.list(project.get("thumb_pool"));
        if (!pics.isEmpty() && "pool".equals(U.str(project, "thumb_mode"))) {
            long n = (long) U.num(rr, "thumb");
            reel.put("thumb_pick", String.valueOf(pics.get((int) (n % pics.size()))));
            rr.put("thumb", n + 1);
        }
        if (!rr.isEmpty()) { project.put("rr", rr); Store.saveProject(project); }
    }

    /**
     * A video's sound with each scene's voice added (clip.voice, made by the studio): every voice plays from its scene's
     * start in the finished video (0.15 s in, as the scene's words are timed) to the scene's end, worked out at Build from
     * the clips joined, in their order and at their lengths (trims, cuts and speed included), so reordering or a new
     * length needs nothing else. A voice already among the video's tracks (added by hand) isn't added again.
     * Other tracks (music) are kept as they are. Returns audio unchanged when there's no voice to add.
     */
    static Map<String, Object> withVoices(Map<String, Object> audio, List<Map<String, Object>> clips, List<Media.Part> parts) {
        List<Map<String, Object>> tracks = new ArrayList<>(U.maps(audio == null ? null : audio.get("tracks")));
        java.util.Set<String> have = new java.util.HashSet<>();
        for (Map<String, Object> t : tracks) have.add(U.str(t, "id"));
        double at = 0;
        int added = 0;
        for (int i = 0; i < clips.size() && i < parts.size(); i++) {
            Media.Part p = parts.get(i);
            double full = p.duration() > 0 ? p.duration() : Math.max(0.1, Media.duration(p.src())), len = p.length(full);
            String id = U.str(U.map(clips.get(i).get("voice")), "audio");
            if (!id.isEmpty() && Store.AUDIO.containsKey(id) && !have.contains(id)) {
                double start = at + Math.min(0.15, len / 4);
                tracks.add(U.obj("id", id, "volume", 100.0, "start", start, "end", at + len, "offset", 0.0, "loop", false, "fade_out", 0.05, "voice", true));
                have.add(id);
                added++;
            }
            at += len;
        }
        if (added == 0) return audio;
        Map<String, Object> out = new java.util.LinkedHashMap<>(audio == null ? U.obj("clip_volume", 100.0) : audio);
        out.put("tracks", tracks);
        return out;
    }

    /**
     * The extra inputs and filter text that mix a video's tracks into its sound: [a] (the joined clips' sound) becomes
     * [aout]. Returns null when there's nothing to add.
     */
    static String mix(Map<String, Object> audio, double total, List<String> inputs, int next) {
        if (audio == null) return null;
        List<Map<String, Object>> ts = new ArrayList<>();
        for (Map<String, Object> t : U.maps(audio.get("tracks"))) if (Store.AUDIO.containsKey(U.str(t, "id"))) ts.add(t);
        double cv = audio.get("clip_volume") == null ? 100 : U.num(audio, "clip_volume");
        if (ts.isEmpty() && cv == 100) return null;
        StringBuilder f = new StringBuilder(String.format(Locale.ROOT, "[a]volume=%.2f[a0];", cv / 100));
        StringBuilder mixIn = new StringBuilder("[a0]");
        int k = 0;
        for (Map<String, Object> t : ts) {
            Path file = Config.UD.resolve(U.str(Store.AUDIO.get(U.str(t, "id")), "file"));
            if (U.truthy(t, "loop")) inputs.addAll(List.of("-stream_loop", "-1"));
            inputs.addAll(List.of("-i", file.toString()));
            long delay = Math.round(U.num(t, "start") * 1000);
            double vol = t.get("volume") == null ? 100 : U.num(t, "volume");
            // how long it plays: until its end time, else to the end of the video; fades at both ends of that
            double len = U.num(t, "end") > U.num(t, "start") ? U.num(t, "end") - U.num(t, "start") : Math.max(0.2, total - U.num(t, "start"));
            double fi = Math.min(U.num(t, "fade_in"), len / 2), fo = Math.min(U.num(t, "fade_out"), len / 2);
            String fades = (fi > 0 ? String.format(Locale.ROOT, ",afade=t=in:st=0:d=%.2f", fi) : "")
                    + (fo > 0 ? String.format(Locale.ROOT, ",afade=t=out:st=%.3f:d=%.2f", len - fo, fo) : "");
            f.append(String.format(Locale.ROOT, "[%d:a:0]atrim=start=%.3f,asetpts=PTS-STARTPTS,atrim=duration=%.3f,aresample=44100,aformat=sample_fmts=fltp:channel_layouts=stereo,volume=%.2f%s,adelay=%d|%d[t%d];",
                    next + k, U.num(t, "offset"), len, vol / 100, fades, delay, delay, k));
            mixIn.append("[t").append(k).append(']');
            k++;
        }
        double fade = Math.max(0, total - 1);
        f.append(mixIn).append(String.format(Locale.ROOT, "amix=inputs=%d:duration=first:normalize=0,afade=t=out:st=%.3f:d=1[aout]", k + 1, fade));
        return f.toString();
    }

    // ------------------------------------------------------------ captioned version
    /** /reels/&lt;id&gt;/captions: POST {site} (waiting for it from that site) or {use}; POST …/captions/upload; DELETE. Under the lock. */
    static Api.Resp captionRoute(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("captions")) return null;
        Map<String, Object> body = q.body();
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (q.method().equals("DELETE") && sub.size() == 1) {
            if (U.truthy(cap, "file")) Files.deleteIfExists(Config.UD.resolve(U.str(cap, "file")));
            reel.remove("captioned");
            Store.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) {
            String ext = Main.ext(Path.of(q.filename()));
            if (q.upload() == null || !Main.VIDEO_EXT.contains(ext)) return Api.Resp.err(400, "Choose a video file.");
            attachCaptioned(reel, q.upload(), U.str(cap, "site"), ext);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (sub.size() != 1) return null;
        if (body.containsKey("use")) {
            if (!U.truthy(cap, "file")) return Api.Resp.err(400, "There's no captioned version yet.");
            cap.put("use", U.truthy(body, "use"));
        } else {
            String site = U.str(body, "site");
            if (captionsOff(reel)) return Api.Resp.err(400, "This video is set to no captions. Choose a caption site for it first.");
            Map<String, Object> s = Config.allSites().get(site);
            if (s == null || !Config.siteKind(s).equals("captions")) return Api.Resp.err(400, "Pick a site from Connections → Captions.");
            if (!U.truthy(reel, "final")) return Api.Resp.err(400, "Build the video first: the caption site needs the finished video.");
            cap.put("site", site);
            cap.put("status", "waiting");
            cap.put("since", U.now());
        }
        reel.put("captioned", cap);
        Store.saveReel(reel);
        return Api.Resp.ok(Model.reelOut(reel));
    }

    /** The captioned video arrived (from the downloads watcher or an upload): keep it next to final.mp4. Under the lock. */
    static void attachCaptioned(Map<String, Object> reel, Path src, String site, String ext) throws IOException {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (U.truthy(cap, "file")) Files.deleteIfExists(Config.UD.resolve(U.str(cap, "file")));
        Path dst = Store.reelDir(reel).resolve("captioned-" + U.hex(3) + ext);
        Files.move(src, dst, StandardCopyOption.REPLACE_EXISTING);
        cap.put("file", Store.udRel(dst));
        cap.put("site", site);
        cap.put("status", "ready");
        cap.put("use", true);
        cap.put("stale", false);
        cap.put("duration", Media.duration(dst));
        cap.put("made", U.stamp());
        cap.remove("since");
        reel.put("captioned", cap);
        Store.saveReel(reel);
    }

    /** No captions for this video: its own choice (reel.captions = "none"), else its project's (caption_site = "none"). */
    static boolean captionsOff(Map<String, Object> reel) {
        String own = U.str(reel, "captions");
        return own.isEmpty() ? U.str(Model.project(reel), "caption_site").equals("none") : own.equals("none");
    }

    /** The file that's posted: the captioned version when it's there, chosen and current (and captions aren't off); otherwise final.mp4. */
    static Path postFile(Map<String, Object> reel) {
        Map<String, Object> cap = U.map(reel.get("captioned"));
        if (!captionsOff(reel) && U.truthy(cap, "use") && U.truthy(cap, "file") && !U.truthy(cap, "stale") && Files.isRegularFile(Config.UD.resolve(U.str(cap, "file"))))
            return Config.UD.resolve(U.str(cap, "file"));
        return Config.UD.resolve(U.str(reel, "final"));
    }
}
