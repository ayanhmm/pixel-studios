package pixelstudios.catalog;

import pixelstudios.store.StudioSettings;
import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.util.Probe;
import pixelstudios.catalog.Cards;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Store;
import pixelstudios.store.StoreFiles;
import pixelstudios.util.Util;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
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
 * The routes are in web.CatalogVideoRoutes; what they do is in catalog.service.CatalogVideoServiceImpl.
 */
public final class Videos {
    private Videos() {}

    public static final List<String> QUALITIES = List.of("original", "1080", "720", "480", "360");
    static final String DEFAULT_QUALITY = "720";
    public static final long MAX_DOWNLOAD = 600L * 1024 * 1024;
    public static final double MAX_LENGTH = 600;
    public static final String UA = "PixelStudios/1.0 (local video studio app)";

    public static Path dir() { return CatalogDao.videosDir(); }
    public static Path filesDir() { return CatalogDao.videoFiles(); }

    public static Map<String, Object> out(Map<String, Object> v) {
        Map<String, Object> o = new LinkedHashMap<>(v);
        o.put(Keys.URL, "user-data/" + Util.str(v, Keys.FILE));
        if (Util.truthy(v, Keys.POSTER)) o.put(CatalogKeys.POSTER_URL, "user-data/" + Util.str(v, Keys.POSTER));
        if (!o.containsKey(Keys.TAGS)) o.put(Keys.TAGS, List.of());
        Alerts.out(o, v, Alerts.ofFile(v, "scenes show nothing in its place"));   // (2026-12-29)
        Library.withScoreAndSources(o, v);   // (2026-12-17)
        return o;
    }

    public static List<Object> all() {
        List<Object> out = new ArrayList<>();
        for (Object o : Library.list(Store.VIDEOS)) out.add(out(Util.map(o)));
        return out;
    }

    /** The quality asked for, or null when it isn't one of QUALITIES (empty = the default, 720). */
    public static String quality(String q) {
        if (q == null || q.isBlank()) return DEFAULT_QUALITY;
        q = q.strip().toLowerCase(Locale.ROOT).replaceFirst("p$", "");
        return QUALITIES.contains(q) ? q : null;
    }

    /** start and length from text ("" = from the start, all of it); null when bad. */
    public static double[] span(Object start, Object length) {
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
    public static Map<String, Object> convert(Path src, String name, String quality, double start, double length) throws IOException {
        Path dst = MediaStore.freeFile(filesDir(), name, ".mp4");
        Path still = dst.resolveSibling(dst.getFileName().toString().replaceFirst("\\.mp4$", ".jpg"));
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error"));
        if (start > 0) cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", start)));
        cmd.addAll(List.of("-i", src.toString()));
        if (length > 0) cmd.addAll(List.of("-t", String.format(Locale.ROOT, "%.3f", length)));
        String fit = quality.equals("original") ? "" : "scale='if(gt(iw,ih),-2,min(" + quality + ",iw))':'if(gt(iw,ih),min(" + quality + ",ih),-2)',";
        cmd.addAll(List.of("-vf", fit + "fps='min(30,source_fps)',format=yuv420p", "-an", "-c:v", "libx264", "-preset", "veryfast",
                "-crf", quality.equals("original") ? "20" : "24", "-movflags", "+faststart",
                "-threads", String.valueOf(StudioSettings.load().ffmpegThreads()), dst.toString()));
        Util.Run r = Util.run(cmd, null);
        double d = Probe.duration(dst);
        if (r.code() != 0 || d <= 0) {
            Util.deleteQuietly(dst);
            String why = r.err().isEmpty() ? "it isn't a video ffmpeg can read" : r.lastErr();
            throw new IllegalArgumentException("That video couldn't be converted: " + why);
        }
        Util.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", String.format(Locale.ROOT, "%.2f", Math.min(1, d / 3)), "-i", dst.toString(), "-frames:v", "1", "-vf", "scale='min(640,iw)':-2", still.toString()), null);
        String[] wh = Probe.probe(dst, "stream=width,height", "v:0").split(",");
        Map<String, Object> v = Util.obj(Keys.FILE, UserData.relative(dst), Keys.DURATION, d, Keys.QUALITY, quality, Keys.SIZE, Files.size(dst));
        if (Files.isRegularFile(still)) v.put(Keys.POSTER, UserData.relative(still));
        try { v.put(Keys.WIDTH, Long.parseLong(wh[0].strip())); v.put(Keys.HEIGHT, Long.parseLong(wh[1].strip())); } catch (RuntimeException ignored) { /* unknown size */ }
        return v;
    }

    /** Keeps a converted video in the catalog. Call under the lock. */
    public static Map<String, Object> add(String name, Map<String, Object> made, String source, List<Object> tags) {
        Map<String, Object> e = Util.obj(Keys.ID, Util.newId("vid"), Keys.NAME, name, Keys.SOURCE, source, Keys.TAGS, tags, Keys.CREATED, Util.stamp());
        e.putAll(made);
        Store.putVideo(Util.str(e, Keys.ID), e);
        save(e);
        return e;
    }

    /** Writes a Catalog video's record. */
    public static void save(Map<String, Object> v) { StoreFiles.writeJson(dir().resolve(Util.str(v, Keys.ID) + ".json"), v); }

    // ------------------------------------------------------------ who uses a video
    /** Projects, videos and scenes that use a video (in their Videos list or as a scene's background). */
    public static List<String> usedBy(String id) {
        List<String> out = new ArrayList<>();
        for (Map<String, Object> p : Store.PROJECTS.values()) if (Cards.videos(p).stream().anyMatch(c -> Util.str(c, Keys.VIDEO).equals(id))) out.add("project “" + Util.str(p, Keys.NAME) + "”");
        for (Map<String, Object> r : Store.REELS.values()) {
            if (Cards.videos(r).stream().anyMatch(c -> Util.str(c, Keys.VIDEO).equals(id))) { out.add("video “" + Util.str(r, Keys.TITLE) + "”"); continue; }
            for (Map<String, Object> c : Util.maps(r.get(Keys.CLIPS))) if (Util.str(Util.map(c.get(Keys.BG)), Keys.VIDEO).equals(id)) { out.add("a scene of “" + Util.str(r, Keys.TITLE) + "”"); break; }
        }
        return out;
    }

    // ------------------------------------------------------------ lists and a scene's background
    /** Checks a project's or video's videos list (ids from Catalog → Videos); the problem, or null. */
    public static String listError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List)) return "videos must be a list of cards ({name, notes?, video?}) or video ids (Catalog → Videos)";
        if (Util.list(v).size() > Cards.MAX_VIDEOS) return "at most " + Cards.MAX_VIDEOS + " videos";
        for (Object o : Util.list(v)) {
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> x = Util.map(m);
                if (!Util.truthy(x, Keys.NAME) && !Store.VIDEOS.containsKey(Util.str(x, Keys.VIDEO))) return "each video card needs a name";
                if (Util.str(x, Keys.NAME).strip().length() > 60 || Util.str(x, Keys.NOTES).length() > 1000) return "a video card's name is at most 60 characters and its notes 1,000";   // (2026-12-02 #20d) as image cards
                if (Util.truthy(x, Keys.VIDEO) && !Store.VIDEOS.containsKey(Util.str(x, Keys.VIDEO))) return "no video '" + Util.str(x, Keys.VIDEO) + "' in Catalog → Videos";
                if (x.get(Keys.GEN) != null) { String bad = CatalogNeeds.generation().specError(x.get(Keys.GEN), "video", ""); if (bad != null) return bad; }
            } else if (!Store.VIDEOS.containsKey(String.valueOf(o)) && !String.valueOf(o).startsWith("v-")) return "no video '" + o + "' in Catalog → Videos";
        }
        return null;
    }

    /** A project's or video's videos as given: cards ({id?, name, notes?, video?}) or Catalog ids (each becomes a card;
     *  a card already linked to that video is kept). */
    public static void applyList(Map<String, Object> target, Map<String, Object> body) {
        if (!body.containsKey(Keys.VIDEOS)) return;
        List<Map<String, Object>> had = Cards.videos(target);
        List<Object> out = new ArrayList<>();
        for (Object o : Util.list(body.get(Keys.VIDEOS))) {
            if (o instanceof Map<?, ?> m) {
                Map<String, Object> x = Util.map(m), was = null;
                for (Map<String, Object> h : had) if (Util.str(h, Keys.ID).equals(Util.str(x, Keys.ID))) was = h;
                Map<String, Object> c = was != null ? new LinkedHashMap<>(was) : Util.obj(Keys.ID, Util.newId("v"), Keys.CREATED, Util.stamp());
                c.put(Keys.NAME, Util.truthy(x, Keys.NAME) ? Util.str(x, Keys.NAME).strip() : Util.str(Store.VIDEOS.get(Util.str(x, Keys.VIDEO)), Keys.NAME));
                c.put(Keys.NOTES, Util.str(x, Keys.NOTES));
                c.put(Keys.VIDEO, Util.str(x, Keys.VIDEO));
                if (x.containsKey(Keys.GEN)) { if (x.get(Keys.GEN) == null) c.remove(Keys.GEN); else c.put(Keys.GEN, CatalogNeeds.generation().cleanSpec(x.get(Keys.GEN), Util.map(c.get(Keys.GEN)))); }   // got from a prompt (Generate)
                out.add(c);
            } else {
                String id = String.valueOf(o);
                Map<String, Object> keep = null;
                for (Map<String, Object> h : had) if (Util.str(h, Keys.VIDEO).equals(id) || Util.str(h, Keys.ID).equals(id)) keep = h;
                if (keep != null && !out.contains(keep)) out.add(keep); else if (keep == null) out.add(Cards.card(id));
            }
        }
        if (out.isEmpty()) target.remove(Keys.VIDEOS); else target.put(Keys.VIDEOS, out);
    }

    /** Motion drawn over a picture background (CSS only, nothing downloaded); several can be on at once. */
    public static final List<String> MOTIONS = List.of("particles", "clouds", "parallax", "snow", "rain", "fireflies", "bokeh", "stars", "dust", "rays", "fog", "leaves", "bubbles", "sparkles", "glow");

    /** A bg's motion as a list (one name, or a list of names), or null when it isn't one. */
    public static List<String> motions(Object v) {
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
    public static String bgError(Object v, Map<String, Object> reel) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "bg must be {video?, start?, motion?}";
        Map<String, Object> m = Util.map(v);
        for (String k : m.keySet()) if (!List.of("video", "start", "motion", "same").contains(k)) return "bg: unknown part '" + k + "' (video, start, motion, same)";
        if (m.get(Keys.SAME) != null && !(m.get(Keys.SAME) instanceof Boolean)) return "bg: same is true (the scene before's background, kept without a transition) or false";
        if (Util.truthy(m, Keys.VIDEO) && !Store.VIDEOS.containsKey(Util.str(m, Keys.VIDEO)) && (reel == null || Cards.videoCard(reel, Util.str(m, Keys.VIDEO)) == null)) return "bg: no video or video card '" + Util.str(m, Keys.VIDEO) + "'";
        if (reel != null && Util.truthy(m, Keys.VIDEO) && !Cards.ownVideo(reel, Util.str(m, Keys.VIDEO))) return "bg: '" + Util.str(m, Keys.VIDEO) + "' isn't one of this video's or its project's videos (add it to the video's Videos first)";   // (2026-12-01)
        if (m.get(Keys.START) != null && (!(m.get(Keys.START) instanceof Number n) || n.doubleValue() < 0 || n.doubleValue() > 36000)) return "bg: start is seconds into the video";
        if (motions(m.get(Keys.MOTION)) == null) return "bg: motion is one or a list (at most 6) of " + String.join(", ", MOTIONS);
        return null;
    }

    public static Map<String, Object> cleanBg(Object v) {
        Map<String, Object> m = Util.map(v), out = new LinkedHashMap<>();
        if (Util.truthy(m, Keys.SAME)) return Util.obj(Keys.SAME, true);   // the scene before's background, as it is
        if (Util.truthy(m, Keys.VIDEO)) {
            out.put(Keys.VIDEO, Util.str(m, Keys.VIDEO));
            if (Util.num(m, Keys.START) > 0) out.put(Keys.START, Util.round2(Util.num(m, Keys.START)));
        }
        List<String> mo = motions(m.get(Keys.MOTION));
        // (2026-12-02) a list kept even empty: the scene's own "no motion" over its template's Backgrounds → Motion on top
        if (mo != null && (!mo.isEmpty() || m.get(Keys.MOTION) instanceof List)) out.put(Keys.MOTION, new ArrayList<Object>(mo));
        return out;
    }

    // ------------------------------------------------------------ for the renderer
    /** A background video for one render: the part from start, looped to fill the scene, without sound, as a file of
     *  its own (the renderer reads files from its job folder; a video can't be put inside the HTML). Caller deletes it. */
    public static Path renderCut(Path src, double start, double duration) throws IOException {
        Path out = Files.createTempFile("pixel-bg-", ".mp4");
        double len = Probe.duration(src);
        double s = len > 0 && start < len ? start : 0;
        List<String> cmd = new ArrayList<>(List.of("ffmpeg", "-y", "-v", "error", "-stream_loop", "-1"));
        if (s > 0) cmd.addAll(List.of("-ss", String.format(Locale.ROOT, "%.3f", s)));
        cmd.addAll(List.of("-i", src.toString(), "-t", String.format(Locale.ROOT, "%.3f", duration + 0.5), "-an", "-c:v", "libx264", "-preset", "veryfast", "-crf", "20",
                "-pix_fmt", "yuv420p", "-movflags", "+faststart", out.toString()));
        Util.Run r = Util.run(cmd, null);
        if (r.code() != 0 || Probe.duration(out) <= 0) { Util.deleteQuietly(out); throw new IOException("the background video couldn't be prepared: " + r.err()); }
        return out;
    }
}
