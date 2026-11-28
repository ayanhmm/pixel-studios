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
 * The owner's own watermarks (a picture, or a line of text such as "@pixel.studios"), made once in Resources → Watermarks
 * and saved in user-data/branding/watermarks/&lt;id&gt;.json (pictures in user-data/branding/watermarks/pictures/, apart from the image catalog).
 *
 * <p>A saved watermark has its own <b>place</b>: {x, y, size, opacity} where it sits by default (x, y = its centre in % of
 * the finished picture; size = a picture's width, or text's height, in %), and may have a different one per video shape in
 * <b>places</b> ({vertical: {…}, landscape: {…}, square: {…}, …}). Text ones also have a font, colour and style.
 *
 * <p>A <b>watermark setting</b> says which watermarks go on a video: {marks: [{mark, x?, y?, size?, opacity?}, …]} (what's
 * left out comes from the watermark's own place for the video's shape), {off: true} = none. The older single form
 * {mark, x, y, size, opacity} still works. The project has one, a video may have its own for all its clips, and a clip may
 * have its own; the most specific one wins. They're stamped at Build, after the crop, in the order listed.
 */
final class Brand {
    private Brand() {}

    static Path dir() { return Layout.dir("watermarks"); }
    static Path path(String id) { return dir().resolve(id + ".json"); }
    static Path picturesDir() { return dir().resolve("pictures"); }
    static Path foldersPath() { return Layout.dir("watermark-folders.json"); }
    static final int MAX_MARKS = 6;

    /** The fonts text watermarks can use: [id, name, CSS family, CSS weight, file]. Only those on this Mac are offered. */
    private static final String SUP = "/System/Library/Fonts/Supplemental/";
    static final List<String[]> FONTS = List.of(
            new String[]{"arial-bold", "Arial Bold", "Arial", "700", SUP + "Arial Bold.ttf"},
            new String[]{"arial", "Arial", "Arial", "400", SUP + "Arial.ttf"},
            new String[]{"arial-black", "Arial Black", "Arial Black", "900", SUP + "Arial Black.ttf"},
            new String[]{"arial-rounded", "Arial Rounded", "Arial Rounded MT Bold", "700", SUP + "Arial Rounded Bold.ttf"},
            new String[]{"impact", "Impact", "Impact", "400", SUP + "Impact.ttf"},
            new String[]{"din-condensed", "DIN Condensed", "DIN Condensed", "700", SUP + "DIN Condensed Bold.ttf"},
            new String[]{"verdana-bold", "Verdana Bold", "Verdana", "700", SUP + "Verdana Bold.ttf"},
            new String[]{"trebuchet-bold", "Trebuchet Bold", "Trebuchet MS", "700", SUP + "Trebuchet MS Bold.ttf"},
            new String[]{"tahoma-bold", "Tahoma Bold", "Tahoma", "700", SUP + "Tahoma Bold.ttf"},
            new String[]{"georgia-bold", "Georgia Bold", "Georgia", "700", SUP + "Georgia Bold.ttf"},
            new String[]{"times-bold", "Times Bold", "Times New Roman", "700", SUP + "Times New Roman Bold.ttf"},
            new String[]{"courier-bold", "Courier Bold", "Courier New", "700", SUP + "Courier New Bold.ttf"},
            new String[]{"comic-bold", "Comic Sans Bold", "Comic Sans MS", "700", SUP + "Comic Sans MS Bold.ttf"},
            new String[]{"brush", "Brush Script", "Brush Script MT", "400", SUP + "Brush Script.ttf"},
            new String[]{"chalkduster", "Chalkduster", "Chalkduster", "400", SUP + "Chalkduster.ttf"});
    static final List<String> STYLES = List.of("shadow", "outline", "box", "plain");
    /** Video shapes a watermark can have its own place for, with their width / height. */
    static final Map<String, Double> SHAPES = new LinkedHashMap<>(Map.of(
            "vertical", 9 / 16.0, "pin", 2 / 3.0, "portrait", 4 / 5.0, "square", 1.0, "classic", 4 / 3.0, "landscape", 16 / 9.0));

    /** The fonts for /state: [{id, name, css, weight}], only those whose file is on this Mac. */
    static List<Object> fontsOut() {
        List<Object> out = new ArrayList<>();
        for (String[] f : FONTS) if (Files.isRegularFile(Path.of(f[4]))) out.add(U.obj("id", f[0], "name", f[1], "css", f[2], "weight", Integer.parseInt(f[3])));
        return out;
    }
    /** The font file for a font id (the first one on this Mac when it's unknown). */
    static String fontFile(String id) {
        for (String[] f : FONTS) if (f[0].equals(id) && Files.isRegularFile(Path.of(f[4]))) return f[4];
        return font();
    }
    /** A font that every Mac has, for text watermarks and thumbnails. */
    static String font() {
        for (String f : List.of(SUP + "Arial Bold.ttf", "/System/Library/Fonts/Helvetica.ttc", "/Library/Fonts/Arial.ttf"))
            if (Files.isRegularFile(Path.of(f))) return f;
        return "";
    }

    /** The shape name closest to a picture's width and height. */
    static String shapeOf(int w, int h) {
        double r = w / (double) Math.max(1, h), best = Double.MAX_VALUE;
        String out = "vertical";
        for (Map.Entry<String, Double> e : SHAPES.entrySet()) {
            double d = Math.abs(Math.log(r / e.getValue()));
            if (d < best) { best = d; out = e.getKey(); }
        }
        return out;
    }

    /** Every saved watermark, oldest first. */
    static List<Object> all() {
        List<Object> out = new ArrayList<>(Store.WATERMARKS.values());
        out.sort((a, b) -> U.str(U.map(a), "created").compareTo(U.str(U.map(b), "created")));
        return out;
    }

    /** The watermarks a setting lists (empty for none or {off: true}). */
    static List<Map<String, Object>> items(Object setting) {
        if (!(setting instanceof Map)) return List.of();
        Map<String, Object> b = U.map(setting);
        if (U.truthy(b, "off")) return List.of();
        if (b.containsKey("marks")) return U.maps(b.get("marks"));
        return U.truthy(b, "mark") ? List.of(b) : List.of();
    }

    /** Why a place {x, y, size, opacity} can't be used, or null. */
    static String placeError(Map<String, Object> b) {
        for (String k : List.of("x", "y", "size", "opacity")) {
            Object x = b.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
        }
        if (b.get("x") != null && (U.num(b, "x") < 0 || U.num(b, "x") > 100)) return "x must be 0 to 100 (%)";
        if (b.get("y") != null && (U.num(b, "y") < 0 || U.num(b, "y") > 100)) return "y must be 0 to 100 (%)";
        if (b.get("size") != null && (U.num(b, "size") < 1 || U.num(b, "size") > 100)) return "size must be 1 to 100 (%)";
        if (b.get("opacity") != null && (U.num(b, "opacity") < 0 || U.num(b, "opacity") > 100)) return "opacity must be 0 to 100";
        return null;
    }

    /** Why a watermark setting can't be used, or null. */
    static String error(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "a watermark setting must be an object";
        Map<String, Object> b = U.map(o);
        if (U.truthy(b, "off")) return null;
        if (b.containsKey("marks") && !(b.get("marks") instanceof List)) return "marks must be a list";
        List<Object> raw = b.containsKey("marks") ? U.list(b.get("marks")) : List.of(b);
        if (raw.size() > MAX_MARKS) return "at most " + MAX_MARKS + " watermarks on one video";
        for (Object x : raw) {
            if (!(x instanceof Map)) return "each watermark must be an object";
            Map<String, Object> m = U.map(x);
            String mark = U.str(m, "mark");
            if (!mark.isEmpty() && !Store.WATERMARKS.containsKey(mark)) return "there's no saved watermark '" + mark + "'";
            String bad = placeError(m);
            if (bad != null) return bad;
        }
        return null;
    }

    /** The watermarks that go on a clip: its own setting, else its video's, else its project's (empty = none). */
    static List<Map<String, Object>> effective(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        Object b = clip != null && clip.containsKey("brand") ? clip.get("brand")
                : reel != null && reel.containsKey("brand") ? reel.get("brand") : project == null ? null : project.get("brand");
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> m : items(b)) if (Store.WATERMARKS.containsKey(U.str(m, "mark"))) out.add(m);
        return out;
    }

    /** Where one watermark sits on a picture of this size: the setting's own values, else the watermark's place for the
     *  shape, else its general place, else the defaults (bottom right, 18 %, 80 % opaque). */
    static double[] placeFor(Map<String, Object> item, Map<String, Object> mark, int[] wh) {
        Map<String, Object> shaped = U.map(U.map(mark.get("places")).get(shapeOf(wh[0], wh[1]))), general = U.map(mark.get("place"));
        double[] def = {85, 90, 18, 80};
        String[] keys = {"x", "y", "size", "opacity"};
        double[] out = new double[4];
        for (int i = 0; i < 4; i++) {
            String k = keys[i];
            out[i] = item.get(k) instanceof Number ? U.num(item, k) : shaped.get(k) instanceof Number ? U.num(shaped, k)
                    : general.get(k) instanceof Number ? U.num(general, k) : def[i];
        }
        return out;
    }

    /** The crop that applies to a clip: its own, else its video's ("the same size for every clip"), else the project's. */
    static Map<String, Object> crop(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        if (clip != null && U.truthy(clip, "crop")) return U.map(clip.get("crop"));
        if (reel != null && U.truthy(reel, "crop")) return U.map(reel.get("crop"));
        return U.map(project == null ? null : project.get("crop"));
    }

    // ------------------------------------------------------------ ffmpeg
    /** Quoted for an ffmpeg filter option: '…' keeps spaces and colons; a ' inside is closed, escaped and reopened. */
    static String q(String s) { return "'" + s.replace("'", "'\\''") + "'"; }

    /**
     * What to add to one clip's picture in the build: every watermark in turn. Pictures need their own input, so `inputs`
     * collects {"-loop", "1", "-i", file} for each and `next` is the first one's input number; returns the filter text
     * that turns [in] into [out].
     */
    static String filter(List<Map<String, Object>> items, int[] wh, String in, String out, List<String> inputs, int next, List<Path> temp) throws IOException {
        StringBuilder f = new StringBuilder();
        String cur = in;
        int n = 0, pics = 0;
        for (Map<String, Object> item : items) {
            Map<String, Object> mark = Store.WATERMARKS.get(U.str(item, "mark"));
            if (mark == null) continue;
            String to = ++n == items.size() ? out : in.replace("]", "_" + n + "]");
            double[] pl = placeFor(item, mark, wh);
            double x = pl[0], y = pl[1], size = pl[2], op = pl[3] / 100.0;
            if (f.length() > 0) f.append(';');
            if (U.str(mark, "kind").equals("text")) {
                Path t = Files.createTempFile("pixelstudios-mark", ".txt");
                Files.writeString(t, U.str(mark, "text"));
                temp.add(t);
                String color = U.str(mark, "color").matches("#[0-9a-fA-F]{6}") ? "0x" + U.str(mark, "color").substring(1) : "white";
                int fs = (int) Math.max(8, Math.round(wh[1] * size / 100.0));
                String style = switch (U.str(mark, "style")) {
                    case "outline" -> String.format(Locale.ROOT, ":borderw=%d:bordercolor=black@%.2f", Math.max(1, fs / 16), op);
                    case "box" -> String.format(Locale.ROOT, ":box=1:boxcolor=black@%.2f:boxborderw=%d", op * 0.5, Math.max(2, fs / 4));
                    case "plain" -> "";
                    default -> String.format(Locale.ROOT, ":shadowcolor=black@%.2f:shadowx=2:shadowy=2", op * 0.6);
                };
                f.append(String.format(Locale.ROOT, "%sdrawtext=fontfile=%s:textfile=%s:expansion=none:fontsize=%d:fontcolor=%s@%.2f%s"
                        + ":x='max(0,min(w-text_w,w*%.4f-text_w/2))':y='max(0,min(h-text_h,h*%.4f-text_h/2))'%s",
                        cur, q(fontFile(U.str(mark, "font"))), q(t.toString()), fs, color, op, style, x / 100, y / 100, to));
            } else {
                Path img = Config.UD.resolve(U.str(mark, "image"));
                if (!Files.isRegularFile(img)) { f.append(cur).append("null").append(to); cur = to; continue; }
                inputs.addAll(List.of("-loop", "1", "-i", img.toString()));
                int input = next + pics++;
                int lw = (int) Math.max(2, Math.round(wh[0] * size / 100.0 / 2) * 2);
                String l = "[wm" + input + "]";
                f.append(String.format(Locale.ROOT, "[%d:v]format=rgba,scale=%d:-2,colorchannelmixer=aa=%.2f%s;%s%soverlay=x='max(0,min(W-w,W*%.4f-w/2))':y='max(0,min(H-h,H*%.4f-h/2))':shortest=1%s",
                        input, lw, op, l, cur, l, x / 100, y / 100, to));
            }
            cur = to;
        }
        if (f.length() == 0) return in + "null" + out;
        if (!cur.equals(out)) f.append(';').append(cur).append("null").append(out);
        return f.toString();
    }

    // ------------------------------------------------------------ folders
    static List<String> folders() {
        List<String> out = new ArrayList<>();
        for (Object o : Store.WM_FOLDERS) if (!String.valueOf(o).isBlank() && !out.contains(String.valueOf(o))) out.add(String.valueOf(o));
        for (Object w : all()) { String f = U.str(U.map(w), "folder"); if (!f.isEmpty() && !out.contains(f)) out.add(f); }
        return out;
    }
    private static void saveFolders(List<String> list) {
        Store.WM_FOLDERS.clear();
        Store.WM_FOLDERS.addAll(list);
        Store.writeJson(foldersPath(), U.obj("folders", new ArrayList<Object>(list)));
    }

    // ------------------------------------------------------------ /api/watermarks
    /** GET is in /state (`watermarks`, `watermark_folders`, `watermark_fonts`).
     *  POST /watermarks {id?, name, kind: picture|text, text?, color?, font?, style?, folder?, place?, places?};
     *  POST /watermarks/&lt;id&gt;/image (raw picture, header X-Filename); DELETE /watermarks/&lt;id&gt;;
     *  POST /watermarks/folders {name, from?} adds a folder (or renames `from`); DELETE /watermarks/folders/&lt;name&gt;. */
    static Api.Resp route(Api.Req q) throws IOException {
        List<String> parts = q.parts();
        if (parts.isEmpty() || !parts.get(0).equals("watermarks")) return null;
        Map<String, Object> body = q.body();
        if (parts.size() >= 2 && parts.get(1).equals("folders")) return folderRoute(q, parts, body);
        if (q.is("POST", "watermarks")) {
            String id = U.str(body, "id");
            Map<String, Object> w = id.isEmpty() ? null : Store.WATERMARKS.get(id);
            if (!id.isEmpty() && w == null) return Api.Resp.err(404, "No such watermark.");
            String name = U.str(body, "name").strip();
            if (w == null && name.isEmpty()) return Api.Resp.err(400, "A watermark needs a name.");
            if (name.length() > 40) return Api.Resp.err(400, "Names are at most 40 characters.");
            String kind = body.containsKey("kind") ? U.str(body, "kind") : w == null ? "picture" : U.str(w, "kind");
            if (!List.of("picture", "text").contains(kind)) return Api.Resp.err(400, "kind must be 'picture' or 'text'.");
            Map<String, Object> next = w == null
                    ? U.obj("id", "wm-" + U.hex(3), "created", U.stamp(), "kind", kind, "name", name, "image", "", "text", "", "color", "#ffffff", "font", "arial-bold", "style", "shadow", "folder", "")
                    : new LinkedHashMap<>(w);
            if (!name.isEmpty()) next.put("name", name);
            next.put("kind", kind);
            if (body.containsKey("text")) {
                String t = U.str(body, "text").strip();
                if (t.length() > 60) return Api.Resp.err(400, "Text watermarks are at most 60 characters.");
                next.put("text", t);
            }
            if (body.containsKey("color")) {
                if (!U.str(body, "color").matches("#[0-9a-fA-F]{6}")) return Api.Resp.err(400, "color must look like #ffffff");
                next.put("color", U.str(body, "color"));
            }
            if (body.containsKey("font")) {
                if (FONTS.stream().noneMatch(f -> f[0].equals(U.str(body, "font")))) return Api.Resp.err(400, "Unknown font '" + U.str(body, "font") + "'.");
                next.put("font", U.str(body, "font"));
            }
            if (body.containsKey("style")) {
                if (!STYLES.contains(U.str(body, "style"))) return Api.Resp.err(400, "style must be one of " + STYLES + ".");
                next.put("style", U.str(body, "style"));
            }
            if (body.containsKey("folder")) {
                String f = U.str(body, "folder").strip();
                if (f.length() > 40) return Api.Resp.err(400, "Folder names are at most 40 characters.");
                next.put("folder", f);
            }
            if (body.containsKey("place")) {
                if (!(body.get("place") instanceof Map)) return Api.Resp.err(400, "place must be {x, y, size, opacity}.");
                String bad = placeError(U.map(body.get("place")));
                if (bad != null) return Api.Resp.err(400, "Place: " + bad);
                next.put("place", body.get("place"));
            }
            if (body.containsKey("places")) {
                if (body.get("places") != null && !(body.get("places") instanceof Map)) return Api.Resp.err(400, "places must be {shape: {x, y, size, opacity}}.");
                for (Map.Entry<String, Object> e : U.map(body.get("places")).entrySet()) {
                    if (!SHAPES.containsKey(e.getKey())) return Api.Resp.err(400, "Unknown shape '" + e.getKey() + "' (use " + SHAPES.keySet() + ").");
                    if (!(e.getValue() instanceof Map)) return Api.Resp.err(400, "Each place must be {x, y, size, opacity}.");
                    String bad = placeError(U.map(e.getValue()));
                    if (bad != null) return Api.Resp.err(400, "Place for " + e.getKey() + ": " + bad);
                }
                next.put("places", body.get("places") == null ? U.obj() : body.get("places"));
            }
            if (kind.equals("text") && U.str(next, "text").isEmpty()) return Api.Resp.err(400, "Write the watermark's text.");
            Store.WATERMARKS.put(U.str(next, "id"), next);
            Store.writeJson(path(U.str(next, "id")), next);
            return Api.Resp.ok(out(next));
        }
        if (parts.size() < 2) return null;
        Map<String, Object> w = Store.WATERMARKS.get(parts.get(1));
        if (w == null) return Api.Resp.err(404, "No such watermark.");
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("image")) {
            if (q.upload() == null || !Images.EXT.contains(Main.ext(Path.of(q.filename())))) return Api.Resp.err(400, "Choose a picture (a PNG with a see-through background works best).");
            String saved = Images.saveTo(picturesDir(), q.upload(), q.filename(), U.str(w, "name"), 1080);
            Images.delete(U.str(w, "image"));   // a new picture replaces the old one (a new file; nothing is renamed)
            w.put("image", saved);
            w.put("kind", "picture");
            Store.writeJson(path(U.str(w, "id")), w);
            return Api.Resp.ok(out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("await")) {   // made on an image site: the next picture from it
            String site = U.str(body, "site");
            if (!"images".equals(Config.siteKind(Config.allSites().get(site)))) return Api.Resp.err(400, "Pick an image site from Connections.");
            w.put("waiting", U.obj("site", site, "since", System.currentTimeMillis() / 1000.0, "see_through", U.truthy(body, "see_through")));
            w.put("kind", "picture");
            Store.writeJson(path(U.str(w, "id")), w);
            return Api.Resp.ok(out(w));
        }
        if (q.method().equals("POST") && parts.size() == 3 && parts.get(2).equals("cancel")) {
            w.remove("waiting");
            Store.writeJson(path(U.str(w, "id")), w);
            return Api.Resp.ok(out(w));
        }
        if (q.method().equals("DELETE") && parts.size() == 2) {
            Store.WATERMARKS.remove(U.str(w, "id"));   // into Recently deleted
            Bin.put("watermark", U.str(w, "name"), java.util.Arrays.asList(path(U.str(w, "id")), Bin.picture(U.str(w, "image"))), U.obj("id", U.str(w, "id")));
            Store.touch(path(U.str(w, "id")));
            return Api.Resp.ok(U.obj("ok", true));
        }
        return null;
    }

    private static Api.Resp folderRoute(Api.Req q, List<String> parts, Map<String, Object> body) {
        List<String> list = folders();
        if (q.method().equals("POST") && parts.size() == 2) {
            String name = U.str(body, "name").strip(), from = U.str(body, "from").strip();
            if (name.isEmpty()) return Api.Resp.err(400, "A folder needs a name.");
            if (name.length() > 40) return Api.Resp.err(400, "Folder names are at most 40 characters.");
            if (!from.isEmpty()) {   // rename: the folder keeps its place, its watermarks move with it
                int i = list.indexOf(from);
                if (i < 0) return Api.Resp.err(404, "No such folder.");
                if (!name.equals(from) && list.contains(name)) return Api.Resp.err(400, "There's already a folder called that.");
                list.set(i, name);
                for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, "folder").equals(from)) { w.put("folder", name); Store.writeJson(path(U.str(w, "id")), w); }
            } else if (list.contains(name)) return Api.Resp.err(400, "There's already a folder called that.");
            else list.add(name);
            saveFolders(list);
            return Api.Resp.ok(U.obj("folders", new ArrayList<Object>(list)));
        }
        if (q.method().equals("DELETE") && parts.size() == 3) {   // its watermarks stay, outside any folder
            String name = parts.get(2);
            list.remove(name);
            for (Map<String, Object> w : Store.WATERMARKS.values()) if (U.str(w, "folder").equals(name)) { w.put("folder", ""); Store.writeJson(path(U.str(w, "id")), w); }
            saveFolders(list);
            return Api.Resp.ok(U.obj("folders", new ArrayList<Object>(list)));
        }
        return null;
    }

    /** A picture picked up from downloads for a watermark that was waiting for one. With see_through, white becomes
     *  see-through (most image sites can't make a transparent background). */
    static void attachPicture(Map<String, Object> w, Path src) throws IOException {
        Path use = src;
        Path tmp = null;
        if (U.truthy(U.map(w.get("waiting")), "see_through")) {
            tmp = Files.createTempFile("pixelstudios-wm", ".png");
            U.Run r = U.run(List.of("ffmpeg", "-y", "-v", "error", "-i", src.toString(), "-vf", "format=rgba,colorkey=0xFFFFFF:0.12:0.08", "-frames:v", "1", tmp.toString()), null);
            if (r.code() == 0 && Files.size(tmp) > 0) use = tmp;
        }
        try {
            String saved = Images.saveTo(picturesDir(), use, use == tmp ? "mark.png" : src.getFileName().toString(), U.str(w, "name"), 1080);
            Images.delete(U.str(w, "image"));
            w.put("image", saved);
            w.put("kind", "picture");
            w.remove("waiting");
            Store.writeJson(path(U.str(w, "id")), w);
        } finally {
            if (tmp != null) Files.deleteIfExists(tmp);
        }
    }

    static Map<String, Object> out(Map<String, Object> w) {
        Map<String, Object> o = new LinkedHashMap<>(w);
        o.put("file", U.truthy(w, "image") ? "user-data/" + U.str(w, "image") : "");
        return o;
    }
}
