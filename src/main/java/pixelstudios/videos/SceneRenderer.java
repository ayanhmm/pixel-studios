package pixelstudios.videos;

import pixelstudios.util.Computer;
import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.scenes.Scenes;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Response;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.ModelRole;
import pixelstudios.ai.Models;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Builds;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.catalog.Videos;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
import pixelstudios.util.MacTurn;
import java.io.IOException;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/** Making a scene on this Mac. */
public final class SceneRenderer {
    // ------------------------------------------------------------ making a scene on this Mac (role "render")

    /** The local renderer that makes this clip, or null: the scene's own maker when it names a local renderer
     *  (site:&lt;id&gt;), else the project's site when that's one; for scenes the studio makes (render, custom), the project's
     *  renderer or the first renderer in Connections. Chosen by role, never by name. */
    static Map<String, Object> rendererFor(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> eff = new LinkedHashMap<>();
        Scenes.addEffective(eff, reel, clip);
        String mk = Util.str(eff, Keys.MAKER_EFFECTIVE);
        if (mk.isEmpty()) mk = "site";
        String sid = mk.startsWith("site:") ? mk.substring(5) : Util.str(Records.project(reel), Keys.SITE);
        Map<String, Object> e = Models.entry(sid, ModelRole.RENDER);
        if (e != null) return e;
        return mk.equals("render") || mk.equals("custom") ? Models.first(ModelRole.RENDER) : null;
    }

    /** (2026-12-13) Whether this scene is meant to be made on this Mac (render, custom, or a local model's id as its site),
     *  so a missing locally hosted models add-on is the reason, not an online maker. */
    static boolean madeHere(Map<String, Object> reel, Map<String, Object> clip) {
        Map<String, Object> eff = new LinkedHashMap<>();
        Scenes.addEffective(eff, reel, clip);
        String mk = Util.str(eff, Keys.MAKER_EFFECTIVE);
        if (mk.equals("render") || mk.equals("custom")) return true;
        String sid = mk.startsWith("site:") ? mk.substring(5) : Util.str(Records.project(reel), Keys.SITE);
        return sid.startsWith("lm-");
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/render {html, duration, fps?, quality?}: the scene (HTML and CSS animations,
     *  as the page builds it from its template, or any scene an agent wrote) is sent to the clip's local renderer at the
     *  project's frame size, and the MP4 it gives back becomes the clip's video (cropped and probed like any other).
     *  Pictures it points at inside the studio (/user-data/…, /graphics/template-samples/…, or the old /template-samples/…) are put inside the HTML first, so a
     *  renderer never needs to reach the studio. One heavy job at a time. */
    public static Response renderClip(String rid, String cid, Map<String, Object> body) {
        Map<String, Object> reel, clip, e;
        long w, h;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Response.err(404, "Clip not found");
            e = rendererFor(reel, clip);
            if (e == null && !Models.installed() && madeHere(reel, clip)) return Response.err(404, Models.NO_MODELS);   // (2026-12-13) scenes are rendered by a local model: the locally hosted models add-on isn't there
            if (e == null) return Response.err(400, "No renderer makes this scene: its maker is an online site. Pick a renderer from Connections → Video → Locally hosted in Scene → Made, or as the project's site.");
            boolean wide = "landscape".equals(Records.projectFormat(Records.project(reel)));
            w = wide ? 1920 : 1080; h = wide ? 1080 : 1920;
        }
        String html = Util.str(body, Keys.HTML);
        double duration = Util.num(body, Keys.DURATION);
        long fps = body.get(Keys.FPS) instanceof Number n ? n.longValue() : 30;
        if (html.isBlank()) return Response.err(400, "html is needed: the scene as HTML and CSS animations.");
        if (html.length() > 5_000_000) return Response.err(400, "The scene's HTML is too big (over 5 MB before pictures).");
        if (!(duration >= 0.5 && duration <= 600)) return Response.err(400, "duration is 0.5 to 600 seconds.");
        if (fps < 1 || fps > 60) return Response.err(400, "fps is 1 to 60.");
        String quality = List.of("draft", "standard", "high").contains(Util.str(body, Keys.QUALITY)) ? Util.str(body, Keys.QUALITY) : "standard";
        String id = Util.str(e, Keys.ID);
        // (2026-12-03, owner) it waits its turn in the build queue (Builds): never rendered while a video builds
        String title, scene;
        synchronized (Store.LOCK) {
            title = Util.str(reel, Keys.TITLE);
            List<Map<String, Object>> cs = Util.maps(reel.get(Keys.CLIPS));
            scene = Util.truthy(clip, Keys.NAME) ? "“" + Util.str(clip, Keys.NAME) + "”" : "scene " + (cs.indexOf(clip) + 1);
        }
        String wait = Builds.sceneTurn(rid, cid, title, scene, duration * 4 + 10, 60L * 60 * 1000);
        if (wait != null) return Response.err(409, wait);
        try {
            synchronized (Store.LOCK) {   // as it is now: it may have been deleted while it waited
                reel = Store.REELS.get(rid);
                clip = reel == null ? null : Records.findClip(reel, cid);
                if (clip == null) return Response.err(409, "The scene was deleted while it waited in the build queue, so it wasn't made.");
            }
            return renderTurn(rid, cid, reel, clip, e, body, html, duration, fps, quality, w, h);
        } finally { Builds.sceneDone(rid, cid); }
    }

    @SuppressWarnings("try")   // the turn is held for the whole render
    private static Response renderTurn(String rid, String cid, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> e,
                                       Map<String, Object> body, String html, double duration, long fps, String quality, long w, long h) {
        // (2026-12-29) the one turn on this Mac: a picture a queue is painting is finished first, and waiting queue work lets the scene go first
        try (MacTurn.Hold turn = MacTurn.take(MacTurn.SCENES)) {
            return renderNow(rid, cid, reel, clip, e, body, html, duration, fps, quality, w, h);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            return Response.err(500, "Interrupted");
        }
    }

    private static Response renderNow(String rid, String cid, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> e,
                                      Map<String, Object> body, String html, double duration, long fps, String quality, long w, long h) {
        String id = Util.str(e, Keys.ID);
        synchronized (Models.job()) {
            String bad = Models.ensure(id);
            if (bad != null) return Response.err(502, bad);
            Models.status(id, "busy");
            synchronized (Store.LOCK) { clip.put(VideoKeys.RENDERING, Util.obj(Keys.BY, Util.str(e, Keys.NAME), Keys.SINCE, Util.stamp())); StoreChanges.touchReel(reel); }
            long t0 = System.currentTimeMillis();
            Path tmp = null;
            Map<String, Object> files = new LinkedHashMap<>();   // background videos, as files the renderer copies into its job folder
            try {
                String full = inlinePictures(withVideoFiles(html, duration, files));
                AddOns.SceneHtml threeD = AddOns.as("3d-player", AddOns.SceneHtml.class);   // 3D characters (the 3D player add-on): its runtime and their models go inside the scene
                if (threeD != null) full = threeD.expand(full);
                Map<String, Object> ask = Util.obj(Keys.HTML, full, Keys.WIDTH, w, Keys.HEIGHT, h, Keys.FPS, fps, Keys.DURATION, duration, Keys.QUALITY, quality);
                if (!files.isEmpty()) ask.put(Keys.FILES, files);
                byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
                if (req.length > 20_000_000)   // (code review 2026-12-08 #35) the renderer hangs up on more, which only said "Connection reset"
                    return Response.err(413, String.format(java.util.Locale.ROOT, "This scene is %.1f MB to send, and %s takes at most 20 MB: use smaller pictures or 3D models in it.", req.length / 1e6, Util.str(e, Keys.NAME)));
                HttpResponse<byte[]> r = Models.askStoppable(e, ModelRole.RENDER, req, "application/json", 900, () -> Builds.sceneStopped(rid, cid));
                if (r == null) return Response.err(409, "Cancelled: you stopped making this scene, so nothing was saved. Its video is as it was.");
                Models.used(id);
                if (r.statusCode() != 200) return Response.err(502, Util.str(e, Keys.NAME) + " couldn't render it: " + Models.errorText(r));
                tmp = Files.createTempFile("pixel-render-", ".mp4");
                Files.write(tmp, r.body());
                if (Probe.duration(tmp) <= 0) return Response.err(502, Util.str(e, Keys.NAME) + " sent something that isn't a video (" + r.body().length + " bytes).");
                long ms = System.currentTimeMillis() - t0;
                synchronized (Store.LOCK) {
                    Map<String, Object> now = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                    if (now == null) return Response.err(409, "The scene was deleted while it was being rendered, so nothing was saved.");
                    clip = now;
                    reel = Store.REELS.get(rid);
                    clip.remove(VideoKeys.RENDERING);
                    clip.put(Keys.SOURCE_NAME, "Made on " + Computer.THIS + " by " + Util.str(e, Keys.NAME) + ".mp4");
                    clip.put(Keys.SOURCE_SITE, id);
                    clip.put(Keys.RENDERED, Util.obj(Keys.BY, Util.str(e, Keys.NAME), VideoKeys.RENDERER, id, Keys.AT, Util.stamp(), Keys.MS, ms, Keys.DURATION, duration, Keys.WIDTH, w, Keys.HEIGHT, h, Keys.FPS, fps));
                    String sig = Util.str(body, Keys.SIG);   // what the scene was drawn from (template, pictures, morphs, words, subtitles, length): Compile makes it again when that changes
                    if (sig.matches("[a-z0-9]{1,40}")) Util.map(clip.get(Keys.RENDERED)).put(Keys.SIG, sig);
                    String moves = Util.str(body, VideoKeys.MOVES_SIG);   // (2026-12-24) the steps of the movements it was drawn with: sig names them only by id
                    if (moves.matches("[a-z0-9]{1,40}")) Util.map(clip.get(Keys.RENDERED)).put(VideoKeys.MOVES_SIG, moves);
                    Media.attachFile(reel, clip, tmp, true);
                    tmp = null;
                    // (2026-12-04) its watermarks were drawn into this very file (a template's watermark layer): not stamped again
                    if (Util.truthy(body, VideoKeys.WATERMARKS_DRAWN) && clip.get(Keys.RENDERED) != null) {
                        Util.map(clip.get(Keys.RENDERED)).put(Keys.MARKED_FILE, Util.str(clip, Keys.ORIGINAL));
                        if (Util.str(body, VideoKeys.SIG_PLAIN).matches("[a-z0-9]{1,40}")) Util.map(clip.get(Keys.RENDERED)).put(VideoKeys.SIG_PLAIN, Util.str(body, VideoKeys.SIG_PLAIN));
                        StoreSaves.saveReel(reel);
                    }
                    return Response.ok(Model.clipOut(reel, clip));
                }
            } catch (Exception ex) {
                return Response.err(502, "Rendering didn't work: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
            } finally {
                synchronized (Store.LOCK) { if (clip.remove(VideoKeys.RENDERING) != null) StoreChanges.touchReel(reel); }
                Models.status(id, "running");
                Util.deleteQuietly(tmp);
                for (Object f : files.values()) Util.deleteQuietly(Path.of(String.valueOf(f)));
            }
        }
    }

    private static final java.util.regex.Pattern VIDEO_REF = java.util.regex.Pattern.compile("src=\"/user-data/([^\"#?]+\\.mp4)(?:#t=([0-9.]+))?\"");

    /** Background videos the scene plays (src="/user-data/media/videos/files/….mp4#t=start", Catalog → Videos): each
     *  is cut from its start, looped to the scene's length, into a file of its own, and the scene points at it by name
     *  (bg-0.mp4…). The renderer is sent {files: {name: path on this Mac}} and copies them next to the scene: a video
     *  can't be put inside the HTML as a picture can. */
    static String withVideoFiles(String html, double duration, Map<String, Object> files) throws IOException {
        java.util.regex.Matcher m = VIDEO_REF.matcher(html);
        StringBuilder out = new StringBuilder();
        Map<String, String> done = new java.util.HashMap<>();
        while (m.find()) {
            Path f = Config.ud().resolve(java.net.URLDecoder.decode(m.group(1).replace("+", "%2B"), StandardCharsets.UTF_8)).normalize();
            String rep = m.group();
            if (Util.inside(f, Videos.filesDir()) && Files.isRegularFile(f)) {
                double start = m.group(2) == null ? 0 : Double.parseDouble(m.group(2));
                String key = f + "#" + start, name = done.get(key);
                if (name == null) {
                    name = "bg-" + files.size() + ".mp4";
                    files.put(name, Videos.renderCut(f, start, duration).toString());
                    done.put(key, name);
                }
                rep = "src=\"" + name + "\"";
            }
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }

    private static final java.util.regex.Pattern PICTURE_REF = java.util.regex.Pattern.compile("(?<=[\"'(])/(user-data|template-samples|graphics/template-samples)/([^\"')?#\s]+)(?:[?#][^\"')\s]*)?");

    /** Pictures the scene points at inside the studio, put inside it as data: addresses. */
    static String inlinePictures(String html) throws IOException {
        java.util.regex.Matcher m = PICTURE_REF.matcher(html);
        StringBuilder out = new StringBuilder();
        Map<String, String> done = new java.util.HashMap<>();
        while (m.find()) {
            String rel = java.net.URLDecoder.decode(m.group(2).replace("+", "%2B"), StandardCharsets.UTF_8);
            Path root = m.group(1).equals("user-data") ? Config.ud() : Config.staticDir().resolve("graphics/template-samples");   // (2027-01-02) a scene saved with the old address too
            Path f = root.resolve(rel).normalize();
            String type = switch (FileTypes.ext(f)) { case ".png" -> "image/png"; case ".jpg", ".jpeg" -> "image/jpeg"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; case ".svg" -> "image/svg+xml"; default -> ""; };
            String rep = m.group();
            // (review 2026-12-23) Util.inside, not startsWith: these files are read whole and written into the video as
            // data, so a link inside user-data/ named .png and pointing at accounts/ would have carried a sign-in
            // straight into a frame. The real path is checked, which is what makes the accounts line below hold.
            if (Util.inside(f, root) && !type.isEmpty() && Files.isRegularFile(f) && !Util.inside(f, Config.ud().resolve("accounts")))
                rep = done.computeIfAbsent(f.toString(), k -> { try { return "data:" + type + ";base64," + java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(f)); } catch (IOException x) { return m.group(); } });
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }
}
