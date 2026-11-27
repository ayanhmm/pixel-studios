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
 * The owner's own media in the catalog, and what's added to a finished video after the clips are joined.
 *
 * <ul>
 *   <li><b>Audio</b> (Catalog → Audio): music and voiceovers, user-data/media/audio/&lt;id&gt;.json with the file in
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
        return o;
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
        Store.IMAGES.put(U.str(e, "id"), e);
        Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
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
                String kind = List.of("voice", "effect").contains(q.query().get("kind")) ? q.query().get("kind") : "music";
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
            if (q.method().equals("POST")) {   // rename, kind, a note (for example its licence)
                if (body.containsKey("name") && !U.str(body, "name").isBlank()) a.put("name", U.str(body, "name").strip());
                if (List.of("music", "voice", "effect").contains(U.str(body, "kind"))) a.put("kind", U.str(body, "kind"));
                if (body.containsKey("note")) a.put("note", U.str(body, "note").strip());
                Store.writeJson(audioDir().resolve(U.str(a, "id") + ".json"), a);
                return Api.Resp.ok(audioOut(a));
            }
            if (q.method().equals("DELETE")) {
                Store.AUDIO.remove(U.str(a, "id"));
                Files.deleteIfExists(Config.UD.resolve(U.str(a, "file")));
                Files.deleteIfExists(audioDir().resolve(U.str(a, "id") + ".json"));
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
                String saved = Images.save(q.upload(), q.filename(), "library", title, 2048);
                Map<String, Object> e = U.obj("id", "img-" + U.hex(3), "name", title, "file", saved, "source", "upload", "created", U.stamp());
                Store.IMAGES.put(U.str(e, "id"), e);
                Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
                return Api.Resp.ok(imageOut(e));
            }
            if (parts.size() != 2) return null;
            Map<String, Object> e = Store.IMAGES.get(parts.get(1));
            if (e == null) return Api.Resp.err(404, "No such picture.");
            if (q.method().equals("POST")) {
                if (!U.str(body, "name").isBlank()) e.put("name", U.str(body, "name").strip());
                Store.writeJson(imageDir().resolve(U.str(e, "id") + ".json"), e);
                return Api.Resp.ok(imageOut(e));
            }
            if (q.method().equals("DELETE")) {
                Store.IMAGES.remove(U.str(e, "id"));
                Images.delete(U.str(e, "file"));
                Files.deleteIfExists(imageDir().resolve(U.str(e, "id") + ".json"));
                Store.touch(imageDir().resolve(U.str(e, "id") + ".json"));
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
            if (!Store.AUDIO.containsKey(U.str(t, "id"))) return "there's no audio '" + U.str(t, "id") + "' in the catalog";
            if (U.num(t, "volume") < 0 || U.num(t, "volume") > 300) return "a sound's volume must be 0 to 300 (%)";
            for (String k : List.of("start", "end", "offset", "fade_in", "fade_out")) if (U.num(t, k) < 0) return k + " can't be negative";
            if (U.num(t, "end") > 0 && U.num(t, "end") < U.num(t, "start") + 0.2) return "a sound must end after it starts";
        }
        return null;
    }

    static final List<String> MODES = List.of("clips", "music", "mix");

    /** A project's sound for its videos: {mode: clips (their own sound only) | music (music instead; clips start muted) |
     *  mix (music over the clips' sound), pool: [audio ids, given out in turn to new videos], volume, loop, fade_in, fade_out, site}. */
    static String projectAudioError(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "audio must be an object";
        Map<String, Object> a = U.map(o);
        if (a.get("mode") != null && !MODES.contains(U.str(a, "mode"))) return "mode must be clips, music or mix";
        for (Object id : U.list(a.get("pool"))) if (!Store.AUDIO.containsKey(String.valueOf(id))) return "there's no audio '" + id + "' in the catalog";
        if (U.num(a, "volume") < 0 || U.num(a, "volume") > 300) return "volume must be 0 to 300 (%)";
        if (U.num(a, "fade_in") < 0 || U.num(a, "fade_out") < 0) return "fades can't be negative";
        if (U.truthy(a, "site") && !"audio".equals(Config.siteKind(Config.allSites().get(U.str(a, "site"))))) return "site must be one of Catalog → Audio";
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
            if (s == null || !Config.siteKind(s).equals("caption")) return Api.Resp.err(400, "Pick a site from Catalog → Captions.");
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
