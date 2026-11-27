package pixelstudios;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * The owner's own watermarks (a picture, or a line of text such as "@pixel.studios"), saved once in
 * user-data/watermarks/&lt;id&gt;.json (pictures in user-data/images/watermarks/), and where one is stamped on a video.
 *
 * <p>A <b>watermark setting</b> is {mark, x, y, size, opacity}: which saved watermark, where its centre sits (x, y in % of
 * the finished picture), how big it is (a picture: % of the width; text: its height in % of the picture's height), and how
 * see-through (opacity 0-100). {off: true} means "no watermark". The project has one, a video may have its own for all its
 * clips, and a clip may have its own; the most specific one wins. It's stamped at Build, after the crop.
 */
final class Brand {
    private Brand() {}

    static Path dir() { return Config.UD.resolve("watermarks"); }
    static Path path(String id) { return dir().resolve(id + ".json"); }

    /** Every saved watermark, oldest first. */
    static List<Object> all() {
        List<Object> out = new ArrayList<>(Store.WATERMARKS.values());
        out.sort((a, b) -> U.str(U.map(a), "created").compareTo(U.str(U.map(b), "created")));
        return out;
    }

    /** Why a watermark setting can't be used, or null. */
    static String error(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "a watermark setting must be an object";
        Map<String, Object> b = U.map(o);
        if (U.truthy(b, "off")) return null;
        String mark = U.str(b, "mark");
        if (!mark.isEmpty() && !Store.WATERMARKS.containsKey(mark)) return "there's no saved watermark '" + mark + "'";
        for (String k : List.of("x", "y", "size", "opacity")) {
            Object x = b.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
        }
        if (U.num(b, "x") < 0 || U.num(b, "x") > 100 || U.num(b, "y") < 0 || U.num(b, "y") > 100) return "x and y must be 0 to 100 (%)";
        if (b.get("size") != null && (U.num(b, "size") < 1 || U.num(b, "size") > 100)) return "size must be 1 to 100 (%)";
        if (b.get("opacity") != null && (U.num(b, "opacity") < 0 || U.num(b, "opacity") > 100)) return "opacity must be 0 to 100";
        return null;
    }

    /** The setting that applies to a clip: its own, else its video's, else its project's (null = none). */
    static Map<String, Object> effective(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        Object b = clip != null && clip.containsKey("brand") ? clip.get("brand")
                : reel != null && reel.containsKey("brand") ? reel.get("brand") : project == null ? null : project.get("brand");
        if (!(b instanceof Map)) return null;
        Map<String, Object> m = U.map(b);
        if (U.truthy(m, "off") || !Store.WATERMARKS.containsKey(U.str(m, "mark"))) return null;
        return m;
    }

    /** The crop that applies to a clip: its own, else its video's ("the same size for every clip"), else the project's. */
    static Map<String, Object> crop(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        if (clip != null && U.truthy(clip, "crop")) return U.map(clip.get("crop"));
        if (reel != null && U.truthy(reel, "crop")) return U.map(reel.get("crop"));
        return U.map(project == null ? null : project.get("crop"));
    }

    // ------------------------------------------------------------ ffmpeg
    /** A font that every Mac has, for text watermarks. */
    static String font() {
        for (String f : List.of("/System/Library/Fonts/Supplemental/Arial Bold.ttf", "/System/Library/Fonts/Helvetica.ttc", "/Library/Fonts/Arial.ttf"))
            if (Files.isRegularFile(Path.of(f))) return f;
        return "";
    }

    /** Quoted for an ffmpeg filter option: '…' keeps spaces and colons; a ' inside is closed, escaped and reopened. */
    static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    /**
     * What to add to one clip's picture in the build. Pictures need their own input, so `inputs` collects
     * {"-loop", "1", "-i", file} and `next` is that input's number; returns the filter text that turns [in] into [out].
     */
    static String filter(Map<String, Object> b, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException {
        Map<String, Object> mark = Store.WATERMARKS.get(U.str(b, "mark"));
        double x = b.get("x") == null ? 85 : U.num(b, "x"), y = b.get("y") == null ? 90 : U.num(b, "y");
        double size = b.get("size") == null ? 18 : U.num(b, "size"), op = (b.get("opacity") == null ? 80 : U.num(b, "opacity")) / 100.0;
        if (U.str(mark, "kind").equals("text")) {
            Path t = Files.createTempFile("pixelstudios-mark", ".txt");
            Files.writeString(t, U.str(mark, "text"));
            temp.add(t);
            String color = U.str(mark, "color").matches("#[0-9a-fA-F]{6}") ? "0x" + U.str(mark, "color").substring(1) : "white";
            int fs = (int) Math.max(8, Math.round(wh[1] * size / 100.0));
            return String.format(Locale.ROOT, "%sdrawtext=fontfile=%s:textfile=%s:expansion=none:fontsize=%d:fontcolor=%s@%.2f:shadowcolor=black@%.2f:shadowx=2:shadowy=2"
                    + ":x='max(0,min(w-text_w,w*%.4f-text_w/2))':y='max(0,min(h-text_h,h*%.4f-text_h/2))'%s",
                    in, q(font()), q(t.toString()), fs, color, op, op * 0.6, x / 100, y / 100, out);
        }
        Path img = Config.UD.resolve(U.str(mark, "image"));
        if (!Files.isRegularFile(img)) return in + "null" + out;
        inputs.addAll(List.of("-loop", "1", "-i", img.toString()));
        int lw = (int) Math.max(2, Math.round(wh[0] * size / 100.0 / 2) * 2);
        String l = "[wm" + next + "]";
        return String.format(Locale.ROOT, "[%d:v]format=rgba,scale=%d:-2,colorchannelmixer=aa=%.2f%s;%s%soverlay=x='max(0,min(W-w,W*%.4f-w/2))':y='max(0,min(H-h,H*%.4f-h/2))':shortest=1%s",
                next, lw, op, l, in, l, x / 100, y / 100, out);
    }

    // ------------------------------------------------------------ /api/watermarks
    /** GET is in /state (`watermarks`). POST /watermarks {id?, name, kind: picture|text, text?, color?}; POST
     *  /watermarks/&lt;id&gt;/image (raw picture, header X-Filename); DELETE /watermarks/&lt;id&gt;. */
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("watermarks")) return null;
        Map<String, Object> body = q.body();
        if (q.is("POST", "watermarks")) {
            String id = U.str(body, "id");
            Map<String, Object> w = id.isEmpty() ? null : Store.WATERMARKS.get(id);
            String name = U.str(body, "name").strip();
            if (w == null && name.isEmpty()) return Api.Resp.err(400, "A watermark needs a name.");
            if (name.length() > 40) return Api.Resp.err(400, "Names are at most 40 characters.");
            String kind = body.containsKey("kind") ? U.str(body, "kind") : w == null ? "picture" : U.str(w, "kind");
            if (!List.of("picture", "text").contains(kind)) return Api.Resp.err(400, "kind must be 'picture' or 'text'.");
            if (w == null) w = U.obj("id", "wm-" + U.hex(3), "created", U.stamp(), "kind", kind, "name", name, "image", "", "text", "", "color", "#ffffff");
            if (!name.isEmpty()) w.put("name", name);
            w.put("kind", kind);
            if (body.containsKey("text")) {
                String t = U.str(body, "text").strip();
                if (t.length() > 60) return Api.Resp.err(400, "Text watermarks are at most 60 characters.");
                w.put("text", t);
            }
            if (body.containsKey("color")) {
                if (!U.str(body, "color").matches("#[0-9a-fA-F]{6}")) return Api.Resp.err(400, "color must look like #ffffff");
                w.put("color", U.str(body, "color"));
            }
            if (kind.equals("text") && U.str(w, "text").isEmpty()) return Api.Resp.err(400, "Write the watermark's text.");
            Store.WATERMARKS.put(U.str(w, "id"), w);
            Store.writeJson(path(U.str(w, "id")), w);
            return Api.Resp.ok(w);
        }
        if (parts.size() < 2) return null;
        Map<String, Object> w = Store.WATERMARKS.get(parts.get(1));
        if (w == null) return Api.Resp.err(404, "No such watermark.");
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("image")) {
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture (a PNG with a see-through background works best).");
            String saved = Images.save(q.upload(), q.filename(), "watermarks", U.str(w, "name"), 1080);
            Images.delete(U.str(w, "image"));   // a new picture replaces the old one (a new file; nothing is renamed)
            w.put("image", saved);
            w.put("kind", "picture");
            Store.writeJson(path(U.str(w, "id")), w);
            return Api.Resp.ok(w);
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Store.WATERMARKS.remove(U.str(w, "id"));
            Images.delete(U.str(w, "image"));
            Files.deleteIfExists(path(U.str(w, "id")));
            Store.touch(path(U.str(w, "id")));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    static Map<String, Object> out(Map<String, Object> w) {
        Map<String, Object> o = new LinkedHashMap<>(w);
        o.put("file", U.truthy(w, "image") ? "user-data/" + U.str(w, "image") : "");
        return o;
    }
}
