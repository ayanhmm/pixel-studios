package pixelstudios.videos;

import pixelstudios.scenes.Scenes;
import pixelstudios.util.Probe;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.ai.LocalModels;
import pixelstudios.ai.ModelRunner;
import pixelstudios.ai.ModelTests;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreSaves;
import pixelstudios.videos.Builds;
import pixelstudios.videos.Media;
import pixelstudios.videos.Model;
import pixelstudios.catalog.Videos;
import pixelstudios.voices.VoiceMaker;
import pixelstudios.voices.VoiceMore;
import pixelstudios.voices.VoiceRetime;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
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
        String mk = U.str(eff, "maker_effective");
        if (mk.isEmpty()) mk = "site";
        String sid = mk.startsWith("site:") ? mk.substring(5) : U.str(Records.project(reel), "site");
        Map<String, Object> e = LocalModels.ALL.get(sid);
        if (e != null && U.str(e, "role").equals("render")) return new LinkedHashMap<>(e);
        if (mk.equals("render") || mk.equals("custom"))
            for (Map<String, Object> x : LocalModels.ALL.values()) if (U.str(x, "role").equals("render")) return new LinkedHashMap<>(x);
        return null;
    }

    /** POST /reels/&lt;rid&gt;/clips/&lt;cid&gt;/render {html, duration, fps?, quality?}: the scene (HTML and CSS animations,
     *  as the page builds it from its template, or any scene an agent wrote) is sent to the clip's local renderer at the
     *  project's frame size, and the MP4 it gives back becomes the clip's video (cropped and probed like any other).
     *  Pictures it points at inside the studio (/user-data/…, /template-samples/…) are put inside the HTML first, so a
     *  renderer never needs to reach the studio. One heavy job at a time. */
    static Resp renderClip(String rid, String cid, Map<String, Object> body) {
        Map<String, Object> reel, clip, e;
        long w, h;
        synchronized (Store.LOCK) {
            reel = Store.REELS.get(rid);
            clip = reel == null ? null : Records.findClip(reel, cid);
            if (clip == null) return Resp.err(404, "Clip not found");
            e = rendererFor(reel, clip);
            if (e == null) return Resp.err(400, "No renderer makes this scene: its maker is an online site. Pick a renderer from Connections → Video → Locally hosted in Scene → Made, or as the project's site.");
            boolean wide = "landscape".equals(Records.projectFormat(Records.project(reel)));
            w = wide ? 1920 : 1080; h = wide ? 1080 : 1920;
        }
        String html = U.str(body, "html");
        double duration = U.num(body, "duration");
        long fps = body.get("fps") instanceof Number n ? n.longValue() : 30;
        if (html.isBlank()) return Resp.err(400, "html is needed: the scene as HTML and CSS animations.");
        if (html.length() > 5_000_000) return Resp.err(400, "The scene's HTML is too big (over 5 MB before pictures).");
        if (!(duration >= 0.5 && duration <= 600)) return Resp.err(400, "duration is 0.5 to 600 seconds.");
        if (fps < 1 || fps > 60) return Resp.err(400, "fps is 1 to 60.");
        String quality = List.of("draft", "standard", "high").contains(U.str(body, "quality")) ? U.str(body, "quality") : "standard";
        String id = U.str(e, "id");
        // (2026-12-03, Ayan) it waits its turn in the build queue (Builds): never rendered while a video builds
        String title, scene;
        synchronized (Store.LOCK) {
            title = U.str(reel, "title");
            List<Map<String, Object>> cs = U.maps(reel.get("clips"));
            scene = U.truthy(clip, "name") ? "“" + U.str(clip, "name") + "”" : "scene " + (cs.indexOf(clip) + 1);
        }
        String wait = Builds.sceneTurn(rid, cid, title, scene, duration * 4 + 10, 60L * 60 * 1000);
        if (wait != null) return Resp.err(409, wait);
        try {
            synchronized (Store.LOCK) {   // as it is now: it may have been deleted while it waited
                reel = Store.REELS.get(rid);
                clip = reel == null ? null : Records.findClip(reel, cid);
                if (clip == null) return Resp.err(409, "The scene was deleted while it waited in the build queue, so it wasn't made.");
            }
            return renderTurn(rid, cid, reel, clip, e, body, html, duration, fps, quality, w, h);
        } finally { Builds.sceneDone(rid, cid); }
    }

    private static Resp renderTurn(String rid, String cid, Map<String, Object> reel, Map<String, Object> clip, Map<String, Object> e,
                                       Map<String, Object> body, String html, double duration, long fps, String quality, long w, long h) {
        String id = U.str(e, "id");
        synchronized (LocalModels.JOB) {
            String bad = ModelRunner.ensure(id);
            if (bad != null) return Resp.err(502, bad);
            ModelRunner.setStatus(id, "busy", null);
            synchronized (Store.LOCK) { clip.put("rendering", U.obj("by", U.str(e, "name"), "since", U.stamp())); StoreChanges.touchReel(reel); }
            long t0 = System.currentTimeMillis();
            Path tmp = null;
            Map<String, Object> files = new LinkedHashMap<>();   // background videos, as files the renderer copies into its job folder
            try {
                String full = inlinePictures(withVideoFiles(html, duration, files));
                AddOns.SceneHtml threeD = AddOns.as("3d-player", AddOns.SceneHtml.class);   // 3D characters (the 3D player add-on): its runtime and their models go inside the scene
                if (threeD != null) full = threeD.expand(full);
                Map<String, Object> ask = U.obj("html", full, "width", w, "height", h, "fps", fps, "duration", duration, "quality", quality);
                if (!files.isEmpty()) ask.put("files", files);
                byte[] req = Json.write(ask).getBytes(StandardCharsets.UTF_8);
                if (req.length > 20_000_000)   // (code review 2026-12-08 #35) the renderer hangs up on more, which only said "Connection reset"
                    return Resp.err(413, String.format(java.util.Locale.ROOT, "This scene is %.1f MB to send, and %s takes at most 20 MB: use smaller pictures or 3D models in it.", req.length / 1e6, U.str(e, "name")));
                HttpResponse<byte[]> r = ModelTests.postStoppable(e, "/render", req, 900, () -> Builds.sceneStopped(rid, cid));
                if (r == null) return Resp.err(409, "Cancelled: you stopped making this scene, so nothing was saved. Its video is as it was.");
                ModelRunner.used(id);
                if (r.statusCode() != 200) return Resp.err(502, U.str(e, "name") + " couldn't render it: " + ModelTests.errorText(r));
                tmp = Files.createTempFile("pixel-render-", ".mp4");
                Files.write(tmp, r.body());
                if (Probe.duration(tmp) <= 0) return Resp.err(502, U.str(e, "name") + " sent something that isn't a video (" + r.body().length + " bytes).");
                long ms = System.currentTimeMillis() - t0;
                synchronized (Store.LOCK) {
                    Map<String, Object> now = Store.sceneNow(rid, cid);   // (2026-12-02) as it is now; gone: nothing is saved
                    if (now == null) return Resp.err(409, "The scene was deleted while it was being rendered, so nothing was saved.");
                    clip = now;
                    reel = Store.REELS.get(rid);
                    clip.remove("rendering");
                    clip.put("source_name", "Made on this Mac by " + U.str(e, "name") + ".mp4");
                    clip.put("source_site", id);
                    clip.put("rendered", U.obj("by", U.str(e, "name"), "renderer", id, "at", U.stamp(), "ms", ms, "duration", duration, "width", w, "height", h, "fps", fps));
                    String sig = U.str(body, "sig");   // what the scene was drawn from (template, pictures, morphs, words, subtitles, length): Compile makes it again when that changes
                    if (sig.matches("[a-z0-9]{1,40}")) U.map(clip.get("rendered")).put("sig", sig);
                    Media.attachFile(reel, clip, tmp, true);
                    tmp = null;
                    // (2026-12-04) its watermarks were drawn into this very file (a template's watermark layer): not stamped again
                    if (U.truthy(body, "watermarks_drawn") && clip.get("rendered") != null) {
                        U.map(clip.get("rendered")).put("marked_file", U.str(clip, "original"));
                        if (U.str(body, "sig_plain").matches("[a-z0-9]{1,40}")) U.map(clip.get("rendered")).put("sig_plain", U.str(body, "sig_plain"));
                        StoreSaves.saveReel(reel);
                    }
                    return Resp.ok(Model.clipOut(reel, clip));
                }
            } catch (Exception ex) {
                return Resp.err(502, "Rendering didn't work: " + (ex.getMessage() == null ? ex.toString() : ex.getMessage()));
            } finally {
                synchronized (Store.LOCK) { if (clip.remove("rendering") != null) StoreChanges.touchReel(reel); }
                ModelRunner.setStatus(id, "running", null);
                U.deleteQuietly(tmp);
                for (Object f : files.values()) U.deleteQuietly(Path.of(String.valueOf(f)));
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
            Path f = Config.UD.resolve(java.net.URLDecoder.decode(m.group(1).replace("+", "%2B"), StandardCharsets.UTF_8)).normalize();
            String rep = m.group();
            if (f.startsWith(Videos.filesDir().normalize()) && Files.isRegularFile(f)) {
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

    private static final java.util.regex.Pattern PICTURE_REF = java.util.regex.Pattern.compile("(?<=[\"'(])/(user-data|template-samples)/([^\"')?#\s]+)(?:[?#][^\"')\s]*)?");

    /** Pictures the scene points at inside the studio, put inside it as data: addresses. */
    static String inlinePictures(String html) throws IOException {
        java.util.regex.Matcher m = PICTURE_REF.matcher(html);
        StringBuilder out = new StringBuilder();
        Map<String, String> done = new java.util.HashMap<>();
        while (m.find()) {
            String rel = java.net.URLDecoder.decode(m.group(2).replace("+", "%2B"), StandardCharsets.UTF_8);
            Path root = m.group(1).equals("user-data") ? Config.UD : Config.STATIC.resolve("template-samples");
            Path f = root.resolve(rel).normalize();
            String type = switch (FileTypes.ext(f)) { case ".png" -> "image/png"; case ".jpg", ".jpeg" -> "image/jpeg"; case ".webp" -> "image/webp"; case ".gif" -> "image/gif"; case ".svg" -> "image/svg+xml"; default -> ""; };
            String rep = m.group();
            if (f.startsWith(root) && !type.isEmpty() && Files.isRegularFile(f) && !f.startsWith(Config.UD.resolve("accounts")))
                rep = done.computeIfAbsent(f.toString(), k -> { try { return "data:" + type + ";base64," + java.util.Base64.getEncoder().encodeToString(Files.readAllBytes(f)); } catch (IOException x) { return m.group(); } });
            m.appendReplacement(out, java.util.regex.Matcher.quoteReplacement(rep));
        }
        m.appendTail(out);
        return out.toString();
    }

    /** The network routes: POST /local-models/&lt;id&gt;/start | stop | check | test {text?, language?, voice?}. */
    public static Resp network(Req q) {
        List<String> p = q.parts();
        if (p.size() == 2 && p.get(0).equals("local-models") && p.get(1).equals("pick-folder") && q.method().equals("POST")) return LocalModels.pickFolder(q.body());
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("render") && q.method().equals("POST"))
            return renderClip(p.get(1), p.get(3), q.body());
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && q.method().equals("POST"))
            return VoiceMaker.make(p.get(1), p.get(3), q.body());   // the scene's voice, plain or expressive
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("upload") && q.method().equals("POST")) {
            try { return VoiceRetime.upload(p.get(1), p.get(3), q); }   // (2026-12-02) a voice from the Mac
            catch (IOException e) { return Resp.err(502, "The voice couldn't be read: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 5 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice-more") && q.method().equals("POST")) {
            try { return VoiceMore.set(p.get(1), p.get(3), q.body()); }   // (2026-12-08) its voice pieces after the first
            catch (IOException e) { return Resp.err(502, "Its words couldn't be timed: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice-more") && p.get(5).equals("speak") && q.method().equals("POST")) {
            try { return VoiceMore.speak(p.get(1), p.get(3), q.body()); }   // (2026-12-08) a voice piece's words, spoken
            catch (IOException e) { return Resp.err(502, "Making the voice didn't work: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Resp.err(500, "Interrupted"); }
        }
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("use-heard") && q.method().equals("POST"))
            return VoiceRetime.useHeard(p.get(1), p.get(3), q.body());   // (2026-12-02) the narration made what its voice says
        if (p.size() == 6 && p.get(0).equals("reels") && p.get(2).equals("clips") && p.get(4).equals("voice") && p.get(5).equals("retime") && q.method().equals("POST")) {
            try { return VoiceRetime.retime(p.get(1), p.get(3)); }   // (2026-12-02) its words timed again
            catch (IOException e) { return Resp.err(502, "Timing didn't work: " + e.getMessage()); }
            catch (InterruptedException e) { Thread.currentThread().interrupt(); return Resp.err(500, "Interrupted"); }
        }
        try {   // (2026-12-03) the add-ons' routes (the voice studio: voice-studio/…), when they're installed
            Resp ar = AddOns.route(q);
            if (ar != null) return ar;
        } catch (Exception e) { return Resp.err(500, "An add-on failed: " + e.getMessage()); }
        if (q.parts().size() >= 1 && q.parts().get(0).equals("voice-studio") && !AddOns.has("voice-studio"))
            return Resp.err(404, "The voice studio isn't installed. Contact the app administrator to get it.");
        if (p.size() != 3 || !p.get(0).equals("local-models") || !q.method().equals("POST")) return null;
        String id = p.get(1);
        if (ModelRunner.entry(id) == null) return Resp.err(404, "No such entry.");
        return switch (p.get(2)) {
            case "start" -> { String bad = ModelRunner.ensure(id); yield bad == null ? Resp.ok(LocalModels.out(ModelRunner.entry(id))) : Resp.err(502, bad); }
            case "stop" -> { String bad = ModelRunner.stop(id); yield bad == null ? Resp.ok(LocalModels.out(ModelRunner.entry(id))) : Resp.err(400, bad); }
            case "check" -> {
                Map<String, Object> e = ModelRunner.entry(id);
                boolean up = ModelRunner.healthy(e);
                if (up) { LocalModels.RUNNING.putIfAbsent(id, new LocalModels.Run(null, System.currentTimeMillis(), new long[]{System.currentTimeMillis()})); ModelRunner.setStatus(id, "running", null); }
                else if (LocalModels.RUNNING.get(id) == null || LocalModels.RUNNING.get(id).process() == null) { LocalModels.RUNNING.remove(id); ModelRunner.setStatus(id, "stopped", null); }
                yield Resp.ok(LocalModels.out(e));
            }
            case "test" -> ModelTests.test(id, q.body());
            default -> null;
        };
    }
}
