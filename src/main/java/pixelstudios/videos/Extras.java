package pixelstudios.videos;

import pixelstudios.util.Keys;
import pixelstudios.videos.api.VideoKeys;
import pixelstudios.store.dao.UserData;
import pixelstudios.store.dao.VideoDao;
import pixelstudios.store.Records;
import pixelstudios.util.FileTypes;
import pixelstudios.http.Request;
import pixelstudios.http.Response;
import pixelstudios.catalog.Images;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreSaves;
import pixelstudios.config.Config;
import pixelstudios.config.Fonts;
import pixelstudios.util.Json;
import pixelstudios.util.Util;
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
    static Path thumbDir() { return VideoDao.thumbs(); }

    /** A new picture for the video's thumbnail (a new file each time; nothing is renamed). The old one goes to Recently
     *  deleted (code review 2026-12-08 #7, #8: it may be the owner's upload); returns that item's id, or null. */
    public static String setThumb(Map<String, Object> reel, String file, String kind, Object at) {
        Map<String, Object> t = Util.obj(Keys.FILE, file, Keys.KIND, kind, Keys.MADE, Util.stamp());
        if (at != null) t.put(Keys.AT, at);
        return setThumb(reel, t);
    }

    public static String setThumb(Map<String, Object> reel, Map<String, Object> t) {
        Map<String, Object> old = Util.map(reel.get(Keys.THUMB));
        String binned = null;
        if (Util.truthy(old, Keys.FILE) && !Util.str(old, Keys.FILE).equals(Util.str(t, Keys.FILE)) && Images.owned(Util.str(old, Keys.FILE)) != null)
            binned = Bin.put(Keys.THUMBNAIL, "Thumbnail of “" + Util.str(reel, Keys.TITLE) + "”", List.of(Images.owned(Util.str(old, Keys.FILE))), Util.obj(Keys.REEL, Util.str(reel, Keys.ID), Keys.THUMB, new java.util.LinkedHashMap<>(old)));
        reel.put(Keys.THUMB, t);
        StoreSaves.saveReel(reel);
        return binned;
    }

    static Path newThumbPath(Map<String, Object> reel) throws IOException {
        Files.createDirectories(thumbDir());
        return thumbDir().resolve(Util.slug(Util.str(reel, Keys.TITLE), "video") + "-" + Util.hex(3) + ".jpg");
    }

    /** One frame of the finished video, at `t` seconds, as a picture at most 1280 px on its longest side. */
    public static String frame(Map<String, Object> reel, double t) throws IOException {
        Path out = newThumbPath(reel);
        Util.Run r = Util.run(List.of("ffmpeg", "-y", "-v", "error", "-ss", String.format(Locale.ROOT, "%.2f", Math.max(0, t)), "-i",
                Config.ud().resolve(Util.str(reel, Keys.FINAL)).toString(), "-frames:v", "1", "-vf", "scale='if(gt(iw,ih),1280,-2)':'if(gt(iw,ih),-2,1280)'", "-q:v", "3", out.toString()), null);   // longest side 1280 px (YouTube's limit is 2 MB)
        if (r.code() != 0 || !Files.exists(out)) throw new IOException(Util.withToolAdvice(r.err().isEmpty() ? "couldn't take that frame" : Util.tail(r.err(), 300)));
        return UserData.relative(out);
    }

    /** The project's thumbnail template with this video's title written over it (1280x720). */
    public static String fromTemplate(Map<String, Object> reel, Map<String, Object> project) throws IOException {
        Map<String, Object> tpl = Util.map(project.get(Keys.YT_THUMB));
        Path img = Config.ud().resolve(Util.str(tpl, Keys.IMAGE));
        if (!Util.truthy(tpl, Keys.IMAGE) || !Files.isRegularFile(img)) throw new IOException("This project has no thumbnail template yet.");
        Path out = newThumbPath(reel);
        Path text = Files.createTempFile("pixelstudios-title", ".txt");
        try {
            Files.writeString(text, wrap(Util.str(reel, Keys.TITLE), 22));
            String color = Util.str(tpl, Keys.COLOR).matches("#[0-9a-fA-F]{6}") ? "0x" + Util.str(tpl, Keys.COLOR).substring(1) : "white";
            String place = Util.str(tpl, Keys.PLACE);
            String y = place.equals("top") ? "60" : place.equals("middle") ? "(h-text_h)/2" : "h-text_h-60";
            String vf = "scale=1280:720:force_original_aspect_ratio=increase,crop=1280:720,drawtext=fontfile=" + Media.filterPath(Fonts.fallback())
                    + ":textfile=" + Media.filterPath(text.toString()) + ":expansion=none:fontsize=84:line_spacing=12:fontcolor=" + color
                    + ":box=1:boxcolor=black@0.45:boxborderw=24:x=(w-text_w)/2:y=" + y;
            Util.Run r = Util.run(List.of("ffmpeg", "-y", "-v", "error", "-i", img.toString(), "-frames:v", "1", "-vf", vf, "-q:v", "3", out.toString()), null);
            if (r.code() != 0 || !Files.exists(out)) throw new IOException(Util.withToolAdvice(r.err().isEmpty() ? "couldn't make the thumbnail" : Util.tail(r.err(), 300)));
        } finally {
            Files.deleteIfExists(text);
        }
        return UserData.relative(out);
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
     * Which thumbnail a video without its own gets: "template", "pool" or "none". thumb_mode (the project's Branding → Thumbnails)
     * alone decides; yt_thumb.auto, the old "use it for every video" box, only follows it. Older projects that turned the
     * box off while on the template (or with no thumb_mode) read as "none", as they worked before.
     */
    public static String thumbMode(Map<String, Object> project) {
        String mode = Util.str(project, Keys.THUMB_MODE);
        if (mode.equals("pool") || mode.equals("none")) return mode;
        return "false".equals(String.valueOf(Util.map(project.get(Keys.YT_THUMB)).get(Keys.AUTO))) ? "none" : "template";
    }

    /** The picture to send with a YouTube upload: the video's own, else as the project's thumb_mode says (thumbMode). */
    public static Path thumbFor(Map<String, Object> reel) {
        Map<String, Object> t = Util.map(reel.get(Keys.THUMB));
        if (Util.truthy(t, Keys.FILE) && Files.isRegularFile(Config.ud().resolve(Util.str(t, Keys.FILE)))) return Config.ud().resolve(Util.str(t, Keys.FILE));
        Map<String, Object> project = Records.project(reel);
        String mode = thumbMode(project);
        if (mode.equals("none")) return null;
        if (mode.equals("pool")) {   // the picture this video was given from the project's pool
            Map<String, Object> img = Store.IMAGES.get(Util.str(reel, VideoKeys.THUMB_PICK));
            if (img == null) return null;
            try {
                String f = Images.save(Config.ud().resolve(Util.str(img, Keys.FILE)), Util.str(img, Keys.FILE), "thumbs", Util.str(reel, Keys.TITLE), 1280);
                synchronized (Store.LOCK) { setThumb(reel, f, "pool", null); }   // (review 2026-12-11 #6) the reel changes under the lock (an upload calls this without it)
                return Config.ud().resolve(f);
            } catch (IOException | RuntimeException e) { return null; }
        }
        Map<String, Object> tpl = Util.map(project.get(Keys.YT_THUMB));
        if (!Util.truthy(tpl, Keys.IMAGE)) return null;
        try {
            String f = fromTemplate(reel, project);
            synchronized (Store.LOCK) { setThumb(reel, f, "project", null); }   // (review 2026-12-11 #6) under the lock, as above
            return Config.ud().resolve(f);
        } catch (IOException | RuntimeException e) {   // (review 2026-12-11 #6) any failure is "no thumbnail", never a dead upload
            return null;
        }
    }

    /** /projects/&lt;id&gt;/thumbnail: POST raw picture (the template), DELETE. Under the lock. */
    public static Response projectThumb(Request q, Map<String, Object> p) throws IOException {
        Map<String, Object> before = Json.copy(p);   // its existing videos keep the template they had
        boolean keepOld = Model.hasVideos(p);
        Map<String, Object> tpl = Util.map(p.get(Keys.YT_THUMB));
        if (q.method().equals("DELETE")) {
            if (!keepOld) Images.delete(Util.str(tpl, Keys.IMAGE));
            tpl.remove(Keys.IMAGE);
        } else {
            if (q.upload() == null || !FileTypes.IMAGE_EXT.contains(FileTypes.ext(Path.of(q.filename())))) return Response.err(400, "Choose a picture.");
            String saved = Images.save(q.upload(), q.filename(), "thumbs", Util.str(p, Keys.NAME) + " template", 1920);
            if (!keepOld) Images.delete(Util.str(tpl, Keys.IMAGE));
            tpl.put(Keys.IMAGE, saved);
            if (!tpl.containsKey(Keys.AUTO)) tpl.put(Keys.AUTO, true);
        }
        p.put(Keys.YT_THUMB, tpl);
        StoreSaves.saveProject(p);
        Model.freezeForVideos(before, p);
        return Response.ok(p);
    }

    // ------------------------------------------------------------ the caption & hashtag library
    public static Path libDir() { return VideoDao.captionsDir(); }

    public static List<Object> library() {
        List<Object> out = new ArrayList<>(Store.LIBRARY.values());
        out.sort((a, b) -> Util.str(Util.map(a), Keys.NAME).compareToIgnoreCase(Util.str(Util.map(b), Keys.NAME)));
        return out;
    }

}
