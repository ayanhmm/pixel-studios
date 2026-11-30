package pixelstudios;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Videos (Catalog → Videos): short videos kept to use as a scene's background (its BG tab), uploaded or saved from
 * Wikimedia Commons. Each is user-data/media/videos/&lt;id&gt;.json with the video and its still in media/videos/files/.
 *
 * <p>Every video is kept at the quality asked for when it comes in (original, 1080, 720, 480 or 360: the short side
 * in pixels), as H.264 MP4 without sound (backgrounds play muted), and only the part asked for (start, length). A
 * background is usually darkened or softened, so 480 or 720 is plenty and much smaller on disk. From Commons the
 * smallest of its own ready-made copies that is still at least that quality is downloaded, never more.
 *
 * <p>Routes: POST /api/videos/upload?name=&amp;tags=&amp;quality=&amp;start=&amp;length= (raw file, header X-Filename),
 * POST /api/videos/commons {title, quality?, start?, length?, tags?, allow?}, POST /api/videos/&lt;id&gt; {name?, tags?},
 * DELETE /api/videos/&lt;id&gt; (to Recently deleted). The two that bring a video in run outside the lock (downloading
 * and converting take a while). Search: GET /api/commons/search?type=video&amp;q=…
 */
final class Videos {
    private Videos() {}

    static final List<String> QUALITIES = List.of("original", "1080", "720", "480", "360");
    static final String DEFAULT_QUALITY = "720";
    static final long MAX_DOWNLOAD = 600L * 1024 * 1024;
    static final double MAX_LENGTH = 600;
    private static final String UA = "PixelStudios/1.0 (local video studio app)";
    private static final HttpClient CLIENT = HttpClient.newBuilder().followRedirects(HttpClient.Redirect.NORMAL).connectTimeout(Duration.ofSeconds(20)).build();

    static Path dir() { return Layout.dir("videos"); }
    static Path filesDir() { return dir().resolve("files"); }

    static Map<String, Object> out(Map<String, Object> v) {
        Map<String, Object> o = new LinkedHashMap<>(v);
        o.put("url", "user-data/" + U.str(v, "file"));
        if (U.truthy(v, "poster")) o.put("poster_url", "user-data/" + U.str(v, "poster"));
        if (!o.containsKey("tags")) o.put("tags", List.of());
        return o;
    }

    static List<Object> all() {
        List<Object> out = new ArrayList<>();
        for (Object o : Library.list(Store.VIDEOS)) out.add(out(U.map(o)));
        return out;
    }

    /** The quality asked for, or null when it isn't one of QUALITIES (empty = the default, 720). */
    static String quality(String q) {
        if (q == null || q.isBlank()) return DEFAULT_QUALITY;
        q = q.strip().toLowerCase(Locale.ROOT).replaceFirst("p$", "");
        return QUALITIES.contains(q) ? q : null;
    }

    /** start and length from text ("" = from the start, all of it); null when bad. */
    static double[] span(Object start, Object length) {
        try {
            double s = start == null || String.valueOf(start).isBlank() ? 0 : Double.parseDouble(String.valueOf(start));
            double l = length == null || String.valueOf(length).isBlank() ? 0 : Double.parseDouble(String.valueOf(length));
            if (s < 0 || l < 0 || l > MAX_LENGTH || s > 36000) return null;
            return new double[]{s, l};
        } catch (NumberFormatException e) { return null; }
    }

    /**
     * Converts src into a new file in media/videos/files/: H.264 MP4 without sound, its short side at most the quality,
     * only [start, start + length]; plus a still (JPEG) from its first second. Outside the lock.
     */
    static Map<String, Object> convert(Path src, String name, String quality, double start, double length) throws IOException {
        Path dst = Library.freeFile(filesDir(), name, ".mp4");
        Path still = dst.resolveSibling(dst.getFileName().toString().replaceFirst("\\.mp4$", ".jpg"));
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        if (start > 0) cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", start)));
        cmd.addAll(List.of("-i", src.toString()));
        if (length > 0) cmd.addAll(List.of("-t", String.format(Locale.ROOT, "%.3f", length)));
        String fit = quality.equals("original") ? "" : "scale='if(gt(iw,ih),-2,min(" + quality + ",iw))':'if(gt(iw,ih),min(" + quality + ",ih),-2)',";
        cmd.addAll(List.of("-vf", fit + "fps='min(30,source_fps)',format=yuv420p", "-an", "-c:v", "libx264", "-preset", "veryfast",
                "-crf", quality.equals("original") ? "20" : "24", "-movflags", "+faststart",
                "-threads", String.valueOf((long) U.num(Store.loadSettings(), "ffmpeg_threads")), dst.toString()));
        U.Run r = U.run(cmd, null);
        double d = Media.duration(dst);
        if (r.code() != 0 || d <= 0) {
            U.deleteQuietly(dst);
            String why = r.err().isEmpty() ? "it isn't a video ffmpeg can read" : r.err().lines().reduce((a, b) -> b).orElse("");
            throw new IllegalArgumentException("That video couldn't be converted: " + why);
        }
        U.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", String.format(Locale.ROOT, "%.2f", Math.min(1, d / 3)), "-i", dst.toString(), "-frames:v", "1", "-vf", "scale='min(640,iw)':-2", still.toString()), null);
        String[] wh = Media.probe(dst, "stream=width,height", "v:0").split(",");
        Map<String, Object> v = U.obj("file", Store.udRel(dst), "duration", d, "quality", quality, "size", Files.size(dst));
        if (Files.isRegularFile(still)) v.put("poster", Store.udRel(still));
        try { v.put("width", Long.parseLong(wh[0].strip())); v.put("height", Long.parseLong(wh[1].strip())); } catch (RuntimeException ignored) { /* unknown size */ }
        return v;
    }

    /** Keeps a converted video in the catalog. Call under the lock. */
    static Map<String, Object> add(String name, Map<String, Object> made, String source, List<Object> tags) {
        Map<String, Object> e = U.obj("id", "vid-" + U.hex(3), "name", name, "source", source, "tags", tags, "created", U.stamp());
        e.putAll(made);
        Store.VIDEOS.put(U.str(e, "id"), e);
        Store.writeJson(dir().resolve(U.str(e, "id") + ".json"), e);
        return e;
    }

    // ------------------------------------------------------------ bringing videos in (outside the lock)
    static Api.Resp upload(Api.Req q) {
        Path up = q.upload();
        try {
            if (up == null || !Main.VIDEO_EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a video file (MP4, MOV, WebM or M4V).");
            String quality = quality(q.query().get("quality"));
            if (quality == null) return Api.Resp.err(400, "quality is original, 1080, 720, 480 or 360.");
            double[] sp = span(q.query().get("start"), q.query().get("length"));
            if (sp == null) return Api.Resp.err(400, "start and length are seconds (length at most " + (long) MAX_LENGTH + ").");
            String title = q.query().getOrDefault("name", "").strip();
            if (title.isEmpty()) title = Path.of(q.filename()).getFileName().toString().replaceFirst("\\.[^.]*$", "");
            if (title.length() > 80) title = title.substring(0, 80).strip();
            List<Object> tags = Library.tags(q.query().get("tags"));
            if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
            Map<String, Object> made = convert(up, title, quality, sp[0], sp[1]);
            synchronized (Store.LOCK) { return Api.Resp.ok(out(add(title, made, "upload", tags))); }
        } catch (IllegalArgumentException e) {
            return Api.Resp.err(400, e.getMessage());
        } catch (IOException e) {
            return Api.Resp.err(500, "Couldn't keep it: " + e.getMessage());
        } finally {
            U.deleteQuietly(up);
        }
    }

    /** The Commons copy to download for a quality: the smallest WebM or MP4 copy whose short side is at least it,
     *  else the biggest there is, else the original. */
    static String pick(Map<String, Object> info, String quality) {
        String orig = U.str(info, "url");
        if (quality.equals("original")) return orig;
        int want = Integer.parseInt(quality);
        Map<String, Object> best = null, biggest = null;
        for (Map<String, Object> d : U.maps(info.get("derivatives"))) {
            String type = U.str(d, "type");
            if (!type.startsWith("video/webm") && !type.startsWith("video/mp4")) continue;
            double s = Math.min(U.num(d, "width"), U.num(d, "height"));
            if (biggest == null || s > Math.min(U.num(biggest, "width"), U.num(biggest, "height"))) biggest = d;
            if (s >= want - 8 && (best == null || s < Math.min(U.num(best, "width"), U.num(best, "height")))) best = d;
        }
        double origShort = Math.min(U.num(info, "width"), U.num(info, "height"));
        if (best != null) return U.str(best, "src");
        if (biggest != null && origShort > 0 && Math.min(U.num(biggest, "width"), U.num(biggest, "height")) >= origShort - 8) return U.str(biggest, "src");
        return orig;   // the original is smaller than the quality anyway
    }

    static Api.Resp saveCommons(Map<String, Object> body) {
        String title = U.str(body, "title").strip();
        if (!title.startsWith("File:") || title.length() > 300 || title.contains("|")) return Api.Resp.err(400, "Pick a result to save.");
        String quality = quality(U.str(body, "quality"));
        if (quality == null) return Api.Resp.err(400, "quality is original, 1080, 720, 480 or 360.");
        double[] sp = span(body.get("start"), body.get("length"));
        if (sp == null) return Api.Resp.err(400, "start and length are seconds (length at most " + (long) MAX_LENGTH + ").");
        List<Object> tags = Library.tags(body.get("tags"));
        if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
        synchronized (Store.LOCK) {   // saved before at this quality and part: the same video
            for (Map<String, Object> x : Store.VIDEOS.values())
                if (U.str(x, "commons_title").equals(title) && U.str(x, "quality").equals(quality) && U.num(x, "from") == sp[0] && U.num(x, "length_asked") == sp[1])
                    return Api.Resp.ok(U.obj("video", out(x), "existing", true));
        }
        Path tmp = null;
        try {
            Map<String, Object> page = Commons.videoPage(title);   // its details from Commons itself, not from the page
            Map<String, Object> o = page == null ? null : Commons.out(page);
            if (o == null) return Api.Resp.err(400, "Its licence isn't one the studio uses (only CC0, public domain, CC BY and, when you allow it, CC BY-SA).");
            if (!U.truthy(o, "safe") && !U.truthy(body, "allow"))
                return Api.Resp.err(400, "Its licence (" + U.str(o, "license_name") + ") is share-alike: " + U.str(o, "warning") + " Save it anyway only if that's fine for this use.");
            Map<String, Object> info = U.maps(page.get("videoinfo")).isEmpty() ? U.obj() : U.maps(page.get("videoinfo")).get(0);
            String mime = U.str(info, "mime");
            if (!mime.startsWith("video/") && !mime.equals("application/ogg")) return Api.Resp.err(400, "It isn't a video (" + mime + ").");
            String src = pick(info, quality);
            if (!src.startsWith("https://") && !src.startsWith("http://")) return Api.Resp.err(400, "Wikimedia Commons has no file for this one.");
            tmp = Files.createTempFile("pixel-commons-video-", ".bin");
            HttpResponse<InputStream> r = CLIENT.send(HttpRequest.newBuilder(URI.create(src)).timeout(Duration.ofMinutes(10)).header("User-Agent", UA).GET().build(), HttpResponse.BodyHandlers.ofInputStream());
            if (r.statusCode() != 200) return Api.Resp.err(502, "Its file couldn't be downloaded (" + r.statusCode() + ").");
            try (InputStream in = r.body(); var os = Files.newOutputStream(tmp)) {
                byte[] buf = new byte[65536];
                long n = 0;
                for (int k; (k = in.read(buf)) > 0; ) {
                    n += k;
                    if (n > MAX_DOWNLOAD) throw new IOException("it's over " + (MAX_DOWNLOAD / 1_000_000) + " MB: pick a lower quality");
                    os.write(buf, 0, k);
                }
            }
            Map<String, Object> made = convert(tmp, U.str(o, "name"), quality, sp[0], sp[1]);
            synchronized (Store.LOCK) {
                Map<String, Object> v = add(U.str(o, "name"), made, "commons", tags);
                for (String k : List.of("license", "license_name", "license_url", "creator", "credit", "landing")) v.put(k, o.get(k));
                v.put("commons_title", title);
                v.put("from", sp[0]);
                v.put("length_asked", sp[1]);
                if (!U.truthy(o, "safe")) v.put("license_warning", U.str(o, "warning"));
                Store.writeJson(dir().resolve(U.str(v, "id") + ".json"), v);
                return Api.Resp.ok(U.obj("video", out(v), "existing", false));
            }
        } catch (Net.PubError e) {
            return Api.Resp.err(502, "Couldn't reach Wikimedia Commons: " + e.getMessage());
        } catch (IllegalArgumentException e) {
            return Api.Resp.err(400, e.getMessage());
        } catch (IOException | RuntimeException e) {
            return Api.Resp.err(502, "Couldn't save it: " + e.getMessage());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Api.Resp.err(500, "Interrupted");
        } finally {
            U.deleteQuietly(tmp);
        }
    }

    // ------------------------------------------------------------ renaming, tags, deleting (under the lock)
    static Api.Resp route(Api.Req q) {
        List<String> parts = q.parts();
        if (parts.size() != 2 || !parts.get(0).equals("videos") || List.of("upload", "commons").contains(parts.get(1))) return null;
        Map<String, Object> e = Store.VIDEOS.get(parts.get(1)), body = q.body();
        if (e == null) return Api.Resp.err(404, "No such video.");
        if (q.method().equals("POST")) {
            String badDetails = Library.detailsError(body);
            if (badDetails != null) return Api.Resp.err(400, badDetails);
            Library.applyDetails(e, body);
            if (body.containsKey("hidden")) { if (U.truthy(body, "hidden")) e.put("hidden", true); else e.remove("hidden"); }   // left out of lists and pickers
            if (!U.str(body, "name").isBlank()) e.put("name", U.str(body, "name").strip());
            if (body.containsKey("tags")) {
                List<Object> tags = Library.tags(body.get("tags"));
                if (tags == null) return Api.Resp.err(400, "At most 12 tags, each at most 30 characters.");
                e.put("tags", tags);
            }
            Store.writeJson(dir().resolve(U.str(e, "id") + ".json"), e);
            return Api.Resp.ok(out(e));
        }
        if (q.method().equals("DELETE")) {
            List<String> users = usedBy(U.str(e, "id"));
            if (!users.isEmpty() && !"1".equals(q.query().get("force")))
                return Api.Resp.err(409, "It's used by " + String.join(", ", users.subList(0, Math.min(3, users.size()))) + (users.size() > 3 ? " and more" : "") + ". Delete it anyway?");
            Store.VIDEOS.remove(U.str(e, "id"));   // into Recently deleted
            Bin.put("catalog-video", U.str(e, "name"), java.util.Arrays.asList(Bin.ud(U.str(e, "file")), Bin.ud(U.str(e, "poster")), dir().resolve(U.str(e, "id") + ".json")), U.obj("id", U.str(e, "id")));
            Store.touch(dir().resolve(U.str(e, "id") + ".json"));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    /** Projects, videos and scenes that use a video (in their Videos list or as a scene's background). */
    static List<String> usedBy(String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Cards.videos(p).stream().anyMatch(c -> U.str(c, "video").equals(id))) out.add("project “" + U.str(p, "name") + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Cards.videos(r).stream().anyMatch(c -> U.str(c, "video").equals(id))) { out.add("video “" + U.str(r, "title") + "”"); continue; }
            for (Map<String, Object> c : U.maps(r.get("clips"))) if (U.str(U.map(c.get("bg")), "video").equals(id)) { out.add("a scene of “" + U.str(r, "title") + "”"); break; }
        }
        return out;
    }

    // ------------------------------------------------------------ lists and a scene's background
    /** Checks a project's or video's videos list (ids from Catalog → Videos); the problem, or null. */
    static String listError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List)) return "videos must be a list of cards ({name, notes?, video?}) or video ids (Catalog → Videos)";
        if (U.list(v).size() > Cards.MAX_VIDEOS) return "at most " + Cards.MAX_VIDEOS + " videos";
        for (Object o : U.list(v)) {
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> x = U.map(m);
                if (!U.truthy(x, "name") && !Store.VIDEOS.containsKey(U.str(x, "video"))) return "each video card needs a name";
                if (U.truthy(x, "video") && !Store.VIDEOS.containsKey(U.str(x, "video"))) return "no video '" + U.str(x, "video") + "' in Catalog → Videos";
                if (x.get("gen") != null) { String bad = Generate.specError(x.get("gen"), "video", ""); if (bad != null) return bad; }
            } else if (!Store.VIDEOS.containsKey(String.valueOf(o)) && !String.valueOf(o).startsWith("v-")) return "no video '" + o + "' in Catalog → Videos";
        }
        return null;
    }

    /** A project's or video's videos as given: cards ({id?, name, notes?, video?}) or Catalog ids (each becomes a card;
     *  a card already linked to that video is kept). */
    static void applyList(Map<String, Object> target, Map<String, Object> body) {
        if (!body.containsKey("videos")) return;
        List<Map<String, Object>> had = Cards.videos(target);
        List<Object> out = new ArrayList<>();
        for (Object o : U.list(body.get("videos"))) {
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> x = U.map(m), was = null;
                for (Map<String, Object> h : had) if (U.str(h, "id").equals(U.str(x, "id"))) was = h;
                Map<String, Object> c = was != null ? new LinkedHashMap<>(was) : U.obj("id", "v-" + U.hex(3), "created", U.stamp());
                c.put("name", U.truthy(x, "name") ? U.str(x, "name").strip() : U.str(Store.VIDEOS.get(U.str(x, "video")), "name"));
                c.put("notes", U.str(x, "notes"));
                c.put("video", U.str(x, "video"));
                if (x.containsKey("gen")) { if (x.get("gen") == null) c.remove("gen"); else c.put("gen", Generate.cleanSpec(x.get("gen"), U.map(c.get("gen")))); }   // got from a prompt (Generate)
                out.add(c);
            } else {
                String id = String.valueOf(o);
                Map<String, Object> keep = null;
                for (Map<String, Object> h : had) if (U.str(h, "video").equals(id) || U.str(h, "id").equals(id)) keep = h;
                if (keep != null && !out.contains(keep)) out.add(keep); else if (keep == null) out.add(Cards.card(id));
            }
        }
        if (out.isEmpty()) target.remove("videos"); else target.put("videos", out);
    }

    /** Motion drawn over a picture background (CSS only, nothing downloaded); several can be on at once. */
    static final List<String> MOTIONS = List.of("particles", "clouds", "parallax", "snow", "rain", "fireflies", "bokeh", "stars", "dust", "rays", "fog", "leaves", "bubbles", "sparkles", "glow");

    /** A bg's motion as a list (one name, or a list of names), or null when it isn't one. */
    static List<String> motions(Object v) {
        List<String> out = new ArrayList<>();
        if (v == null || "".equals(v)) return out;
        for (Object o : v instanceof List<?> l ? l : List.of(v)) {
            String n = String.valueOf(o).strip();
            if (!MOTIONS.contains(n)) return null;
            if (!out.contains(n)) out.add(n);
        }
        return out.size() > 6 ? null : out;
    }

    /** A scene's background (its BG tab), besides its place picture (images.place): {video?: an id from Catalog → Videos
     *  (played muted, looped, from start seconds), start?, motion?: one or a list (at most 6) of MOTIONS (over a picture)}. */
    static String bgError(Object v) { return bgError(v, null); }

    /** As above; with a video, bg.video may also be one of its (or its project's) video cards. */
    static String bgError(Object v, Map<String, Object> reel) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "bg must be {video?, start?, motion?}";
        Map<String, Object> m = U.map(v);
        for (String k : m.keySet()) if (!List.of("video", "start", "motion", "same").contains(k)) return "bg: unknown part '" + k + "' (video, start, motion, same)";
        if (m.get("same") != null && !(m.get("same") instanceof Boolean)) return "bg: same is true (the scene before's background, kept without a transition) or false";
        if (U.truthy(m, "video") && !Store.VIDEOS.containsKey(U.str(m, "video")) && (reel == null || Cards.videoCard(reel, U.str(m, "video")) == null)) return "bg: no video or video card '" + U.str(m, "video") + "'";
        if (m.get("start") != null && (!(m.get("start") instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 36000)) return "bg: start is seconds into the video";
        if (motions(m.get("motion")) == null) return "bg: motion is one or a list (at most 6) of " + String.join(", ", MOTIONS);
        return null;
    }

    static Map<String, Object> cleanBg(Object v) {
        Map<String, Object> m = U.map(v), out = new LinkedHashMap<>();
        if (U.truthy(m, "same")) return U.obj("same", true);   // the scene before's background, as it is
        if (U.truthy(m, "video")) {
            out.put("video", U.str(m, "video"));
            if (U.num(m, "start") > 0) out.put("start", U.round2(U.num(m, "start")));
        }
        List<String> mo = motions(m.get("motion"));
        if (mo != null && !mo.isEmpty()) out.put("motion", new ArrayList<Object>(mo));
        return out;
    }

    // ------------------------------------------------------------ for the renderer
    /** A background video for one render: the part from start, looped to fill the scene, without sound, as a file of
     *  its own (the renderer reads files from its job folder; a video can't be put inside the HTML). Caller deletes it. */
    static Path renderCut(Path src, double start, double duration) throws IOException {
        Path out = Files.createTempFile("pixel-bg-", ".mp4");
        double len = Media.duration(src);
        double s = len > 0 && start < len ? start : 0;
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-stream_loop", "-1"));
        if (s > 0) cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", s)));
        cmd.addAll(List.of("-i", src.toString(), "-t", String.format(Locale.ROOT, "%.3f", duration + 0.5), "-an", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                "-pix_fmt", "yuv420p", "-movflags", "+faststart", out.toString()));
        U.Run r = U.run(cmd, null);
        if (r.code() != 0 || Media.duration(out) <= 0) { U.deleteQuietly(out); throw new IOException("the background video couldn't be prepared: " + r.err()); }
        return out;
    }
}
