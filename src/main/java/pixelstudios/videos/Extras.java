package pixelstudios.videos;

import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.catalog.Images;
import pixelstudios.catalog.Library;
import pixelstudios.catalog.MediaDetails;
import pixelstudios.catalog.MediaStore;
import pixelstudios.store.Bin;
import pixelstudios.store.Layout;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.util.Fonts;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Thumbnails, and the caption &amp; hashtag library. (Posting and scheduling are the publishing add-on's.)
 *
 * <p><b>Thumbnails</b>: {@code reel.thumb = {file, kind: frame | upload | project}}, the picture in images/thumbs/. A
 * project may have a thumbnail template (a picture; the video's title is written over it). Preparing one needs no
 * add-on; publishing to YouTube sends it after the video.
 *
 * <p><b>Library</b>: user-data/branding/library/&lt;id&gt;.json, {id, kind: caption | hashtags, name, text}.
 */
public final class Extras {
    private Extras() {}

    // ------------------------------------------------------------ thumbnails
    static Path thumbDir() { return Layout.dir("images").resolve("thumbs"); }

    /** A new picture for the video's thumbnail (a new file each time; nothing is renamed). The old one goes to Recently
     *  deleted (code review 2026-12-08 #7, #8: it may be the owner's upload); returns that item's id, or null. */
    static String setThumb(Map<String, Object> reel, String file, String kind, Object at) {
        Map<String, Object> t = U.obj("file", file, "kind", kind, "made", U.stamp());
        if (at != null) t.put("at", at);
        return setThumb(reel, t);
    }

    public static String setThumb(Map<String, Object> reel, Map<String, Object> t) {
        Map<String, Object> old = U.map(reel.get("thumb"));
        String binned = null;
        if (U.truthy(old, "file") && !U.str(old, "file").equals(U.str(t, "file")) && Images.owned(U.str(old, "file")) != null)
            binned = Bin.put("thumbnail", "Thumbnail of “" + U.str(reel, "title") + "”", List.of(Images.owned(U.str(old, "file"))), U.obj("reel", U.str(reel, "id"), "thumb", new java.util.LinkedHashMap<>(old)));
        reel.put("thumb", t);
        StoreSaves.saveReel(reel);
        return binned;
    }

    static Path newThumbPath(Map<String, Object> reel) throws IOException {
        Files.createDirectories(thumbDir());
        return thumbDir().resolve(U.slug(U.str(reel, "title"), "video") + "-" + U.hex(3) + ".jpg");
    }

    /** One frame of the finished video, at `t` seconds, as a picture at most 1280 px on its longest side. */
    static String frame(Map<String, Object> reel, double t) throws IOException {
        Path out = newThumbPath(reel);
        U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", String.format(Locale.ROOT, "%.2f", Math.max(0, t)), "-i",
                Config.UD.resolve(U.str(reel, "final")).toString(), "-frames:v", "1", "-vf", "scale='if(gt(iw,ih),1280,-2)':'if(gt(iw,ih),-2,1280)'", "-q:v", "3", out.toString()), null);   // longest side 1280 px (YouTube's limit is 2 MB)
        if (r.code() != 0 || !Files.exists(out)) throw new IOException(r.err().isEmpty() ? "couldn't take that frame" : U.tail(r.err(), 300));
        return Store.udRel(out);
    }

    /** The project's thumbnail template with this video's title written over it (1280x720). */
    static String fromTemplate(Map<String, Object> reel, Map<String, Object> project) throws IOException {
        Map<String, Object> tpl = U.map(project.get("yt_thumb"));
        Path img = Config.UD.resolve(U.str(tpl, "image"));
        if (!U.truthy(tpl, "image") || !Files.isRegularFile(img)) throw new IOException("This project has no thumbnail template yet.");
        Path out = newThumbPath(reel);
        Path text = Files.createTempFile("pixelstudios-title", ".txt");
        try {
            Files.writeString(text, wrap(U.str(reel, "title"), 22));
            String color = U.str(tpl, "color").matches("#[0-9a-fA-F]{6}") ? "0x" + U.str(tpl, "color").substring(1) : "white";
            String place = U.str(tpl, "place");
            String y = place.equals("top") ? "60" : place.equals("middle") ? "(h-text_h)/2" : "h-text_h-60";
            String vf = "scale=1280:720:force_original_aspect_ratio=increase,crop=1280:720,drawtext=fontfile=" + Media.q(Fonts.fallback())
                    + ":textfile=" + Media.q(text.toString()) + ":expansion=none:fontsize=84:line_spacing=12:fontcolor=" + color
                    + ":box=1:boxcolor=black@0.45:boxborderw=24:x=(w-text_w)/2:y=" + y;
            U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", img.toString(), "-frames:v", "1", "-vf", vf, "-q:v", "3", out.toString()), null);
            if (r.code() != 0 || !Files.exists(out)) throw new IOException(r.err().isEmpty() ? "couldn't make the thumbnail" : U.tail(r.err(), 300));
        } finally {
            Files.deleteIfExists(text);
        }
        return Store.udRel(out);
    }

    /** Break a title into lines of about `width` characters (at most 3 lines). */
    static String wrap(String title, int width) {
        List<String> lines = new ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String w : title.strip().split("\\s+")) {
            if (line.length() > 0 && line.length() + 1 + w.length() > width) { lines.add(line.toString()); line.setLength(0); }
            if (line.length() > 0) line.append(' ');
            line.append(w);
        }
        if (line.length() > 0) lines.add(line.toString());
        if (lines.size() > 3) { lines = new ArrayList<>(lines.subList(0, 3)); lines.set(2, lines.get(2) + "…"); }
        return String.join("\n", lines);
    }

    /**
     * Which thumbnail a video without its own gets: "template", "pool" or "none". thumb_mode (Default settings → Thumbnails)
     * alone decides; yt_thumb.auto, the old "use it for every video" box, only follows it. Older projects that turned the
     * box off while on the template (or with no thumb_mode) read as "none", as they worked before.
     */
    public static String thumbMode(Map<String, Object> project) {
        String mode = U.str(project, "thumb_mode");
        if (mode.equals("pool") || mode.equals("none")) return mode;
        return "false".equals(String.valueOf(U.map(project.get("yt_thumb")).get("auto"))) ? "none" : "template";
    }

    /** The picture to send with a YouTube upload: the video's own, else as the project's thumb_mode says (thumbMode). */
    public static Path thumbFor(Map<String, Object> reel) {
        Map<String, Object> t = U.map(reel.get("thumb"));
        if (U.truthy(t, "file") && Files.isRegularFile(Config.UD.resolve(U.str(t, "file")))) return Config.UD.resolve(U.str(t, "file"));
        Map<String, Object> project = Records.project(reel);
        String mode = thumbMode(project);
        if (mode.equals("none")) return null;
        if (mode.equals("pool")) {   // the picture this video was given from the project's pool
            Map<String, Object> img = Store.IMAGES.get(U.str(reel, "thumb_pick"));
            if (img == null) return null;
            try {
                setThumb(reel, Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(reel, "title"), 1280), "pool", null);
                return Config.UD.resolve(U.str(U.map(reel.get("thumb")), "file"));
            } catch (IOException | RuntimeException e) { return null; }
        }
        Map<String, Object> tpl = U.map(project.get("yt_thumb"));
        if (!U.truthy(tpl, "image")) return null;
        try {
            String f = fromTemplate(reel, project);
            setThumb(reel, f, "project", null);
            return Config.UD.resolve(f);
        } catch (IOException e) {
            return null;
        }
    }

    /** /reels/&lt;id&gt;/thumbnail: POST {frame: seconds} or {project: true}; POST …/thumbnail/upload (raw picture); DELETE. Under the lock. */
    public static Resp thumbRoute(Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("thumbnail")) return null;
        Map<String, Object> body = q.body();
        if (q.method().equals("DELETE") && sub.size() == 1) {
            Images.delete(U.str(U.map(reel.get("thumb")), "file"));
            reel.remove("thumb");
            StoreSaves.saveReel(reel);
            return Resp.ok(Model.reelOut(reel));
        }
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture (JPEG or PNG).");
            String was = setThumb(reel, Images.save(q.upload(), q.filename(), "thumbs", U.str(reel, "title"), 1280), "upload", null);
            return Resp.ok(thumbOut(reel, was));
        }
        if (sub.size() == 2 && sub.get(1).equals("keep")) {   // keep the thumbnail in Catalog → Images for later
            Map<String, Object> t = U.map(reel.get("thumb"));
            if (!U.truthy(t, "file")) return Resp.err(400, "There's no thumbnail to keep.");
            Map<String, Object> e = MediaStore.keepImage(Config.UD.resolve(U.str(t, "file")), "Thumbnail: " + U.str(reel, "title"), "thumbnail");
            return Resp.ok(Library.imageOut(e));
        }
        if (sub.size() != 1) return null;
        String was;
        try {
            if (U.truthy(body, "image")) {   // a picture from Catalog → Images (a copy, sized for YouTube)
                Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
                if (img == null) return Resp.err(404, "That picture isn't in Catalog → Images.");
                was = setThumb(reel, Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(reel, "title"), 1280), "image", null);
            }
            else if (U.truthy(body, "project")) was = setThumb(reel, fromTemplate(reel, Records.project(reel)), "project", null);
            else if (body.get("frame") instanceof Number) {
                if (!U.truthy(reel, "final")) return Resp.err(400, "Build the video first, then pick a frame from it.");
                double t = Math.min(U.num(body, "frame"), Math.max(0, U.num(reel, "final_duration") - 0.05));
                was = setThumb(reel, frame(reel, t), "frame", U.round3(t));
            } else return Resp.err(400, "Send {frame: seconds} or {project: true}.");
        } catch (IOException e) {
            return Resp.err(400, e.getMessage());
        }
        return Resp.ok(thumbOut(reel, was));
    }

    /** The video, and (code review 2026-12-08 #8) the Recently deleted item holding the thumbnail it replaced, for undo. */
    private static Map<String, Object> thumbOut(Map<String, Object> reel, String was) {
        Map<String, Object> o = new java.util.LinkedHashMap<>(Model.reelOut(reel));
        if (was != null) o.put("thumb_was", was);
        return o;
    }

    /** /projects/&lt;id&gt;/thumbnail: POST raw picture (the template), DELETE. Under the lock. */
    public static Resp projectThumb(Req q, Map<String, Object> p) throws IOException {
        Map<String, Object> before = Json.copy(p);   // its existing videos keep the template they had
        boolean keepOld = Model.hasVideos(p);
        Map<String, Object> tpl = U.map(p.get("yt_thumb"));
        if (q.method().equals("DELETE")) {
            if (!keepOld) Images.delete(U.str(tpl, "image"));
            tpl.remove("image");
        } else {
            if (q.upload() == null || !Images.EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Resp.err(400, "Choose a picture.");
            String saved = Images.save(q.upload(), q.filename(), "thumbs", U.str(p, "name") + " template", 1920);
            if (!keepOld) Images.delete(U.str(tpl, "image"));
            tpl.put("image", saved);
            if (!tpl.containsKey("auto")) tpl.put("auto", true);
        }
        p.put("yt_thumb", tpl);
        StoreSaves.saveProject(p);
        Model.freezeForVideos(before, p);
        return Resp.ok(p);
    }

    // ------------------------------------------------------------ the caption & hashtag library
    public static Path libDir() { return Layout.dir("library"); }

    public static List<Object> library() {
        List<Object> out = new ArrayList<>(Store.LIBRARY.values());
        out.sort((a, b) -> U.str(U.map(a), "name").compareToIgnoreCase(U.str(U.map(b), "name")));
        return out;
    }

    public static Resp libraryRoute(Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("library")) return null;
        Map<String, Object> body = q.body();
        if (q.is("POST", "library")) {
            String id = U.str(body, "id");
            Map<String, Object> x = id.isEmpty() ? null : Store.LIBRARY.get(id);
            String kind = body.containsKey("kind") ? U.str(body, "kind") : x == null ? "caption" : U.str(x, "kind");
            if (!List.of("caption", "hashtags").contains(kind)) return Resp.err(400, "kind must be 'caption' or 'hashtags'.");
            String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(x, "name");
            String text = body.containsKey("text") ? U.str(body, "text").strip() : U.str(x, "text");
            if (name.isEmpty() || name.length() > 60) return Resp.err(400, "Give it a name (at most 60 characters).");
            if (text.isEmpty() || text.length() > 2200) return Resp.err(400, "Its text must be 1 to 2,200 characters (Instagram's caption limit).");
            List<Object> tags = body.containsKey("tags") ? MediaDetails.tags(body.get("tags")) : new ArrayList<>(U.list(x == null ? null : x.get("tags")));   // (2026-12-01) like other cards
            if (tags == null) return Resp.err(400, "At most " + MediaDetails.MAX_TAGS + " tags, each at most " + MediaDetails.MAX_TAG_LEN + " characters.");
            if (x == null) x = U.obj("id", U.newId("lib"), "created", U.stamp());
            if (tags.isEmpty()) x.remove("tags"); else x.put("tags", tags);
            x.put("kind", kind);
            x.put("name", name);
            x.put("text", text);
            if (body.containsKey("demo")) { if (U.truthy(body, "demo")) x.put("demo", true); else x.remove("demo"); }   // an example the studio started with
            Store.LIBRARY.put(U.str(x, "id"), x);
            StoreFiles.writeJson(libDir().resolve(U.str(x, "id") + ".json"), x);
            return Resp.ok(x);
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Map<String, Object> x = Store.LIBRARY.remove(parts.get(1));
            if (x == null) return Resp.err(404, "Not in the library.");
            Bin.put("library", U.str(x, "name"), List.of(libDir().resolve(parts.get(1) + ".json")), U.obj("id", parts.get(1)));   // into Recently deleted (2026-12-02)
            StoreChanges.touch(libDir().resolve(parts.get(1) + ".json"));
            return Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
