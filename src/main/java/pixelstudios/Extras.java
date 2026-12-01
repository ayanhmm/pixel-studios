package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.OffsetDateTime;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Scheduled posting, YouTube thumbnails, and the caption &amp; hashtag library.
 *
 * <p><b>Scheduling.</b> A post record may hold {@code schedule: {at, mode}}. mode "studio": the studio starts the upload at
 * that time (it must be running then; a post more than 15 minutes late is never sent, it's marked missed instead, because
 * posting is public). mode "youtube" (YouTube only): the video is uploaded now as private with YouTube's own publishAt, so
 * YouTube makes it public at that time even when this Mac is off.
 *
 * <p><b>Thumbnails</b> (YouTube): {@code reel.thumb = {file, kind: frame | upload | project}}, the picture in
 * images/thumbs/. A project may have a thumbnail template (a picture; the video's title is written over it). It's sent
 * after the video is uploaded; YouTube only accepts custom thumbnails from verified channels, so a refusal is noted
 * without failing the post.
 *
 * <p><b>Library</b>: user-data/branding/library/&lt;id&gt;.json, {id, kind: caption | hashtags, name, text}.
 */
final class Extras {
    private Extras() {}

    static final long LATE_SECONDS = 15 * 60;
    /** Tests only (PIXEL_STUDIOS_FAST_SCHEDULE=1): times may be 2 s ahead, and the clock is checked every second. */
    static final boolean FAST = "1".equals(System.getenv("PIXEL_STUDIOS_FAST_SCHEDULE"));

    // ------------------------------------------------------------ scheduling
    static OffsetDateTime parseAt(String at) {
        try { return OffsetDateTime.parse(at); } catch (DateTimeParseException e) { return null; }
    }

    /** POST /reels/&lt;id&gt;/publish/&lt;platform&gt;/&lt;account&gt;/schedule {at, mode?} or {cancel: true}. Under the lock. */
    static Api.Resp schedule(Map<String, Object> reel, String platform, String account, Map<String, Object> body) {
        Map<String, Object> rec = Publish.rec(reel, platform, account);
        if (U.truthy(body, "cancel")) {
            Map<String, Object> s = U.map(rec.get("schedule"));
            if (U.str(s, "mode").equals("youtube") && U.truthy(rec, "video_id"))
                return Api.Resp.err(400, "It's already on YouTube, set to go public at that time. Change or cancel that in YouTube Studio.");
            rec.remove("schedule");
            Store.savePublish(reel, platform, account);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        OffsetDateTime at = parseAt(U.str(body, "at"));
        if (at == null) return Api.Resp.err(400, "at must be a date and time like 2026-12-01T18:30:00+05:30.");
        if (at.toEpochSecond() < U.now() + (FAST ? 2 : 60)) return Api.Resp.err(400, "Pick a time at least a minute from now.");
        if (at.toEpochSecond() > U.now() + 180L * 24 * 3600) return Api.Resp.err(400, "Pick a time within the next 6 months.");
        String mode = U.truthy(body, "mode") ? U.str(body, "mode") : "studio";
        if (!List.of("studio", "youtube").contains(mode) || (mode.equals("youtube") && !platform.equals("youtube")))
            return Api.Resp.err(400, "mode must be 'studio'" + (platform.equals("youtube") ? " or 'youtube'" : "") + ".");
        String state = Model.platformState(reel, platform, account);
        if (state.equals("posted") || state.equals("uploading")) return Api.Resp.err(400, "It's already " + state + " there.");
        if (state.equals("not linked")) return Api.Resp.err(400, "This video's project isn't linked to " + Connections.label(platform, account) + ".");
        rec.put("schedule", U.obj("at", at.toString(), "mode", mode, "set", U.stamp()));
        if (mode.equals("youtube")) {   // upload now, private until then
            Api.Resp r = Publish.start(reel, platform, account);
            if (r.status() != 200) { rec.remove("schedule"); Store.savePublish(reel, platform, account); }
            return r;
        }
        if (rec.get("status") != null && U.str(rec, "status").equals("error")) { rec.put("status", ""); rec.put("error", ""); }
        Store.savePublish(reel, platform, account);
        return Api.Resp.ok(Model.reelOut(reel));
    }

    /** Every 20 seconds: start the studio-scheduled posts that are due; mark the ones missed while the studio was closed. */
    static void startScheduler() {
        U.daemon(() -> {
            while (true) {
                U.sleep(FAST ? 1 : 20);
                try { tick(); } catch (RuntimeException e) { System.err.println("scheduler: " + e.getMessage()); }
            }
        });
    }

    static void tick() {
        synchronized (Store.LOCK) {
            double now = U.now();
            for (Map<String, Object> reel : new ArrayList<>(Store.REELS.values()))
                for (String p : Store.PLATFORMS)
                    for (var e : new ArrayList<>(U.map(U.map(reel.get("publish")).get(p)).entrySet())) {
                        Map<String, Object> rec = U.map(e.getValue());
                        Map<String, Object> s = U.map(rec.get("schedule"));
                        if (!U.str(s, "mode").equals("studio")) continue;
                        OffsetDateTime at = parseAt(U.str(s, "at"));
                        if (at == null || at.toEpochSecond() > now) continue;
                        rec.remove("schedule");
                        String when = at.toString().replace('T', ' ');
                        if (now - at.toEpochSecond() > LATE_SECONDS) {
                            rec.put("status", "error");
                            rec.put("error", "Scheduled for " + when + ", but Pixel Studios wasn't running then, so nothing was posted. Upload it now or schedule it again.");
                            Store.savePublish(reel, p, e.getKey());
                            continue;
                        }
                        Api.Resp r = Publish.start(reel, p, e.getKey());
                        if (r.status() != 200) {
                            rec.put("status", "error");
                            rec.put("error", "Scheduled for " + when + ", but it couldn't be posted: " + U.str(U.map(r.body()), "error"));
                        }
                        Store.savePublish(reel, p, e.getKey());
                    }
        }
    }

    // ------------------------------------------------------------ thumbnails
    static Path thumbDir() { return Layout.dir("images").resolve("thumbs"); }

    /** A new picture for the video's thumbnail: the old one goes (a new file each time; nothing is renamed). */
    static void setThumb(Map<String, Object> reel, String file, String kind, Object at) {
        Map<String, Object> old = U.map(reel.get("thumb"));
        if (U.truthy(old, "file") && !U.str(old, "file").equals(file)) Images.delete(U.str(old, "file"));
        Map<String, Object> t = U.obj("file", file, "kind", kind, "made", U.stamp());
        if (at != null) t.put("at", at);
        reel.put("thumb", t);
        Store.saveReel(reel);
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
            String vf = "scale=1280:720:force_original_aspect_ratio=increase,crop=1280:720,drawtext=fontfile=" + Brand.q(Brand.font())
                    + ":textfile=" + Brand.q(text.toString()) + ":expansion=none:fontsize=84:line_spacing=12:fontcolor=" + color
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
    static String thumbMode(Map<String, Object> project) {
        String mode = U.str(project, "thumb_mode");
        if (mode.equals("pool") || mode.equals("none")) return mode;
        return "false".equals(String.valueOf(U.map(project.get("yt_thumb")).get("auto"))) ? "none" : "template";
    }

    /** The picture to send with a YouTube upload: the video's own, else as the project's thumb_mode says (thumbMode). */
    static Path thumbFor(Map<String, Object> reel) {
        Map<String, Object> t = U.map(reel.get("thumb"));
        if (U.truthy(t, "file") && Files.isRegularFile(Config.UD.resolve(U.str(t, "file")))) return Config.UD.resolve(U.str(t, "file"));
        Map<String, Object> project = Model.project(reel);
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
    static Api.Resp thumbRoute(Api.Req q, Map<String, Object> reel, List<String> sub) throws IOException {
        if (sub.isEmpty() || !sub.get(0).equals("thumbnail")) return null;
        Map<String, Object> body = q.body();
        if (q.method().equals("DELETE") && sub.size() == 1) {
            Images.delete(U.str(U.map(reel.get("thumb")), "file"));
            reel.remove("thumb");
            Store.saveReel(reel);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (!q.method().equals("POST")) return null;
        if (sub.size() == 2 && sub.get(1).equals("upload")) {
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture (JPEG or PNG).");
            setThumb(reel, Images.save(q.upload(), q.filename(), "thumbs", U.str(reel, "title"), 1280), "upload", null);
            return Api.Resp.ok(Model.reelOut(reel));
        }
        if (sub.size() == 2 && sub.get(1).equals("keep")) {   // keep the thumbnail in Catalog → Images for later
            Map<String, Object> t = U.map(reel.get("thumb"));
            if (!U.truthy(t, "file")) return Api.Resp.err(400, "There's no thumbnail to keep.");
            Map<String, Object> e = Library.keepImage(Config.UD.resolve(U.str(t, "file")), "Thumbnail: " + U.str(reel, "title"), "thumbnail");
            return Api.Resp.ok(Library.imageOut(e));
        }
        if (sub.size() != 1) return null;
        try {
            if (U.truthy(body, "image")) {   // a picture from Catalog → Images (a copy, sized for YouTube)
                Map<String, Object> img = Store.IMAGES.get(U.str(body, "image"));
                if (img == null) return Api.Resp.err(404, "That picture isn't in Catalog → Images.");
                setThumb(reel, Images.save(Config.UD.resolve(U.str(img, "file")), U.str(img, "file"), "thumbs", U.str(reel, "title"), 1280), "image", null);
            }
            else if (U.truthy(body, "project")) setThumb(reel, fromTemplate(reel, Model.project(reel)), "project", null);
            else if (body.get("frame") instanceof Number) {
                if (!U.truthy(reel, "final")) return Api.Resp.err(400, "Build the video first, then pick a frame from it.");
                double t = Math.min(U.num(body, "frame"), Math.max(0, U.num(reel, "final_duration") - 0.05));
                setThumb(reel, frame(reel, t), "frame", U.round3(t));
            } else return Api.Resp.err(400, "Send {frame: seconds} or {project: true}.");
        } catch (IOException e) {
            return Api.Resp.err(400, e.getMessage());
        }
        return Api.Resp.ok(Model.reelOut(reel));
    }

    /** /projects/&lt;id&gt;/thumbnail: POST raw picture (the template), DELETE. Under the lock. */
    static Api.Resp projectThumb(Api.Req q, Map<String, Object> p) throws IOException {
        Map<String, Object> before = U.map(Json.parse(Json.write(p)));   // its existing videos keep the template they had
        boolean keepOld = Model.hasVideos(p);
        Map<String, Object> tpl = U.map(p.get("yt_thumb"));
        if (q.method().equals("DELETE")) {
            if (!keepOld) Images.delete(U.str(tpl, "image"));
            tpl.remove("image");
        } else {
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture.");
            String saved = Images.save(q.upload(), q.filename(), "thumbs", U.str(p, "name") + " template", 1920);
            if (!keepOld) Images.delete(U.str(tpl, "image"));
            tpl.put("image", saved);
            if (!tpl.containsKey("auto")) tpl.put("auto", true);
        }
        p.put("yt_thumb", tpl);
        Store.saveProject(p);
        Model.freezeForVideos(before, p);
        return Api.Resp.ok(p);
    }

    // ------------------------------------------------------------ the caption & hashtag library
    static Path libDir() { return Layout.dir("library"); }

    static List<Object> library() {
        List<Object> out = new ArrayList<>(Store.LIBRARY.values());
        out.sort((a, b) -> U.str(U.map(a), "name").compareToIgnoreCase(U.str(U.map(b), "name")));
        return out;
    }

    static Api.Resp libraryRoute(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("library")) return null;
        Map<String, Object> body = q.body();
        if (q.is("POST", "library")) {
            String id = U.str(body, "id");
            Map<String, Object> x = id.isEmpty() ? null : Store.LIBRARY.get(id);
            String kind = body.containsKey("kind") ? U.str(body, "kind") : x == null ? "caption" : U.str(x, "kind");
            if (!List.of("caption", "hashtags").contains(kind)) return Api.Resp.err(400, "kind must be 'caption' or 'hashtags'.");
            String name = body.containsKey("name") ? U.str(body, "name").strip() : U.str(x, "name");
            String text = body.containsKey("text") ? U.str(body, "text").strip() : U.str(x, "text");
            if (name.isEmpty() || name.length() > 60) return Api.Resp.err(400, "Give it a name (at most 60 characters).");
            if (text.isEmpty() || text.length() > 2200) return Api.Resp.err(400, "Its text must be 1 to 2,200 characters (Instagram's caption limit).");
            List<Object> tags = body.containsKey("tags") ? Library.tags(body.get("tags")) : new ArrayList<>(U.list(x == null ? null : x.get("tags")));   // (2026-12-01) like other cards
            if (tags == null) return Api.Resp.err(400, "At most " + Library.MAX_TAGS + " tags, each at most " + Library.MAX_TAG_LEN + " characters.");
            if (x == null) x = U.obj("id", U.newId("lib"), "created", U.stamp());
            if (tags.isEmpty()) x.remove("tags"); else x.put("tags", tags);
            x.put("kind", kind);
            x.put("name", name);
            x.put("text", text);
            if (body.containsKey("demo")) { if (U.truthy(body, "demo")) x.put("demo", true); else x.remove("demo"); }   // an example the studio started with
            Store.LIBRARY.put(U.str(x, "id"), x);
            Store.writeJson(libDir().resolve(U.str(x, "id") + ".json"), x);
            return Api.Resp.ok(x);
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Map<String, Object> x = Store.LIBRARY.remove(parts.get(1));
            if (x == null) return Api.Resp.err(404, "Not in the library.");
            Bin.put("library", U.str(x, "name"), List.of(libDir().resolve(parts.get(1) + ".json")), U.obj("id", parts.get(1)));   // into Recently deleted (2026-12-02)
            Store.touch(libDir().resolve(parts.get(1) + ".json"));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }
}
