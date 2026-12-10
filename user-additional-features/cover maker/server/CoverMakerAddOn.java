package pixelstudios.addons.covermaker;

import pixelstudios.util.Keys;
import pixelstudios.util.Ranges;
import pixelstudios.store.Records;
import pixelstudios.http.Req;
import pixelstudios.http.Resp;
import pixelstudios.addons.AddOns;
import pixelstudios.catalog.Story;
import pixelstudios.catalog.Poses;
import pixelstudios.store.Bin;
import pixelstudios.store.Store;
import pixelstudios.store.StoreChanges;
import pixelstudios.store.StoreFiles;
import pixelstudios.store.StoreLoader;
import pixelstudios.config.Config;
import pixelstudios.util.Json;
import pixelstudios.util.U;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * The cover maker add-on (2026-12-09, Ayan: "cover maker: built from the video's own frames, characters and title, using
 * the template system"). The page draws a cover (a YouTube thumbnail, 1280×720) from a cover template: where the
 * background (a frame of the video or a scene's place), up to three of the video's characters and the title go, and how
 * the title looks. It saves the result as the video's thumbnail through the studio's own route (reels/&lt;id&gt;/thumbnail/upload),
 * so undo brings the old one back.
 *
 * <p>Cover templates are built in (here) or your own: cover-maker/templates/&lt;id&gt;.json in the studio's user-data (on its
 * own, its start.sh: this folder's user-data/). GET /cover-maker/templates; POST /cover-maker/templates {id?, from?, name,
 * layout}; DELETE /cover-maker/templates/&lt;id&gt; (into Recently deleted).
 *
 * <pre>
 *   layout: {bg: "frame" | "place", dim: 0–80 (% darker), title: {x, y, w (% of the cover; x, y its middle), size (% of the
 *            cover's shorter side), color "#rrggbb", outline "#rrggbb" | "", band "#rrggbb" | "" (a strip behind it), caps: bool, align:
 *            left|center|right}, chars: [{x, y (% : its feet), h (% of the cover's shorter side), flip?: bool, rot?: -180–180 (degrees, clockwise, about its middle), pose?: a Poses id}] (0–3),
 *            bgbox?: {x, y, w, h} (% of the cover: where the background is drawn, cut to fit; default the whole cover),
 *            fit?: "whole" | "fill" (a narrower picture, e.g. a vertical scene: whole with its sides blurred, or filling)}
 *   a template's size?: {w, h} (px, 200–4096; default 1280×720, the YouTube thumbnail). Everything else is in % of it.
 * </pre>
 *
 * <p>(2026-12-09, Ayan: sizes, drag and drop, "make sure these settings are also present in import/export/duplicate…") A
 * video keeps its cover design as its own field {@code cover} (see {@link #coverError}): what the cover maker opens with,
 * copied wherever the video goes. The studio asks the add-ons about a field it doesn't know (AddOns.videoFieldError).
 */
public final class CoverMakerAddOn implements AddOns.Server {
    static Path dir() { return Config.UD.resolve("cover-maker").resolve("templates"); }
    static final String COLOR = "#[0-9a-fA-F]{6}";

    private static Map<String, Object> title(double x, double y, double w, double size, String color, String outline, String band, boolean caps, String align) {
        return U.obj(Keys.X, x, Keys.Y, y, Keys.W, w, Keys.SIZE, size, Keys.COLOR, color, CoverMakerKeys.OUTLINE, outline, CoverMakerKeys.BAND, band, Keys.CAPS, caps, CoverMakerKeys.ALIGN, align);
    }
    private static Map<String, Object> ch(double x, double y, double h, boolean flip) {
        Map<String, Object> c = U.obj(Keys.X, x, Keys.Y, y, Keys.H, h);
        if (flip) c.put(Keys.FLIP, true);
        return c;
    }
    private static Map<String, Object> tpl(String id, String name, String description, Map<String, Object> layout) {
        return U.obj(Keys.ID, id, Keys.NAME, name, Keys.DESCRIPTION, description, Keys.BUILTIN, true, Keys.LAYOUT, layout);
    }
    static final List<Map<String, Object>> BUILTIN = List.of(
        tpl("cv-big-title", "Big title", "A frame of the video, darkened a little, with the title big across the lower half.",
            U.obj(Keys.BG, "frame", Keys.DIM, 30, Keys.TITLE, title(50, 70, 90, 15, "#ffffff", "#000000", "", true, "center"), CoverMakerKeys.CHARS, List.of())),
        tpl("cv-hero", "Hero and title", "The first character big on the right, the title on the left.",
            U.obj(Keys.BG, "frame", Keys.DIM, 40, Keys.TITLE, title(31, 50, 56, 13, "#ffe14d", "#000000", "", true, "left"), CoverMakerKeys.CHARS, List.of(ch(76, 100, 92, false)))),
        tpl("cv-face-off", "Face-off", "Two characters facing each other, the title on a band across the top.",
            U.obj(Keys.BG, "place", Keys.DIM, 20, Keys.TITLE, title(50, 14, 100, 11, "#ffffff", "", "#c0262d", true, "center"), CoverMakerKeys.CHARS, List.of(ch(24, 100, 80, false), ch(76, 100, 80, true)))),
        tpl("cv-band", "Bottom band", "A frame of the video, one character on the left, the title on a dark band at the bottom.",
            U.obj(Keys.BG, "frame", Keys.DIM, 0, Keys.TITLE, title(58, 84, 80, 10, "#ffffff", "", "#111111", false, "center"), CoverMakerKeys.CHARS, List.of(ch(18, 100, 75, false)))),
        tpl("cv-trio", "The whole cast", "Up to three characters side by side over the scene's place, the title above them.",
            U.obj(Keys.BG, "place", Keys.DIM, 15, Keys.TITLE, title(50, 18, 92, 12, "#ffffff", "#1a1a1a", "", true, "center"), CoverMakerKeys.CHARS, List.of(ch(20, 100, 66, false), ch(50, 100, 72, false), ch(80, 100, 66, true)))));

    private final Map<String, Map<String, Object>> mine = new LinkedHashMap<>();

    @Override public void start() { load(); }
    private void load() { synchronized (Store.LOCK) { mine.clear(); StoreLoader.loadDir(dir(), "id", mine, "the cover templates"); } }

    List<Object> list() {
        List<Map<String, Object>> own = new ArrayList<>(mine.values());
        own.sort((a, b) -> U.str(b, Keys.CREATED).compareTo(U.str(a, Keys.CREATED)));
        List<Object> out = new ArrayList<>();
        for (Map<String, Object> m : own) { Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false); out.add(o); }
        out.addAll(BUILTIN);
        return out;
    }
    Map<String, Object> get(String id) {
        for (Map<String, Object> b : BUILTIN) if (U.str(b, Keys.ID).equals(id)) return b;
        return mine.get(id);
    }

    static final String ID = "[A-Za-z0-9][A-Za-z0-9_-]{0,63}";
    static String layoutError(Object v) { return layoutError(v, false); }
    static String layoutError(Object v, boolean videoSlots) {
        if (!(v instanceof Map)) return "layout is {bg, dim, title, chars, bgbox?, fit?}";
        Map<String, Object> l = U.map(v);
        for (String k : l.keySet()) if (!List.of("bg", "dim", "title", "chars", "bgbox", "fit").contains(k)) return "layout has bg, dim, title, chars, bgbox and fit";
        if (!List.of("frame", "place").contains(U.str(l, Keys.BG))) return "bg is frame (a frame of the video) or place (a scene's place)";
        if (!Ranges.inRange(l.get(Keys.DIM), 0, 80)) return "dim is 0 to 80 (% darker)";
        if (!(l.get(Keys.TITLE) instanceof Map)) return "title is {x, y, w, size, color, outline, band, caps, align}";
        Map<String, Object> t = U.map(l.get(Keys.TITLE));
        for (String k : t.keySet()) if (!List.of("x", "y", "w", "size", "color", "outline", "band", "caps", "align").contains(k)) return "title has x, y, w, size, color, outline, band, caps and align";
        for (String k : List.of("x", "y")) if (!(t.get(k) instanceof Number) || !Ranges.inRange(t.get(k), 0, 100)) return "the title's " + k + " is 0 to 100 (% of the cover)";
        if (!(t.get(Keys.W) instanceof Number) || !Ranges.inRange(t.get(Keys.W), 10, 100)) return "the title's w is 10 to 100 (% of the cover's width)";
        if (!(t.get(Keys.SIZE) instanceof Number) || !Ranges.inRange(t.get(Keys.SIZE), 3, 30)) return "the title's size is 3 to 30 (% of the cover's shorter side)";
        if (!U.str(t, Keys.COLOR).matches(COLOR)) return "the title's color is #rrggbb";
        for (String k : List.of("outline", "band")) if (t.get(k) != null && !U.str(t, k).isEmpty() && !U.str(t, k).matches(COLOR)) return "the title's " + k + " is #rrggbb or \"\" (none)";
        if (t.get(Keys.CAPS) != null && !(t.get(Keys.CAPS) instanceof Boolean)) return "the title's caps is true or false";
        if (t.get(CoverMakerKeys.ALIGN) != null && !List.of("left", "center", "right").contains(U.str(t, CoverMakerKeys.ALIGN))) return "the title's align is left, center or right";
        if (l.get(Keys.FIT) != null && !List.of("whole", "fill").contains(U.str(l, Keys.FIT))) return "fit is whole (a narrower picture whole, its sides blurred) or fill (cut to fit)";
        if (l.get(CoverMakerKeys.BGBOX) != null) {
            if (!(l.get(CoverMakerKeys.BGBOX) instanceof Map)) return "bgbox is {x, y, w, h} (% of the cover)";
            Map<String, Object> b = U.map(l.get(CoverMakerKeys.BGBOX));
            for (String k : b.keySet()) if (!List.of("x", "y", "w", "h").contains(k)) return "bgbox has x, y, w and h";
            for (String k : List.of("x", "y")) if (!(b.get(k) instanceof Number) || !Ranges.inRange(b.get(k), -100, 100)) return "the background's " + k + " is -100 to 100 (% of the cover: its top left corner)";
            for (String k : List.of("w", "h")) if (!(b.get(k) instanceof Number) || !Ranges.inRange(b.get(k), 10, 300)) return "the background's " + k + " is 10 to 300 (% of the cover)";
        }
        if (!(l.get(CoverMakerKeys.CHARS) instanceof List) || U.list(l.get(CoverMakerKeys.CHARS)).size() > 3) return "chars is a list of 0 to 3 {x, y, h, flip?, rot?, pose?}";
        for (Object o : U.list(l.get(CoverMakerKeys.CHARS))) {
            if (!(o instanceof Map)) return "each of chars is {x, y, h, flip?, rot?, pose?}";
            Map<String, Object> c = U.map(o);
            for (String k : c.keySet()) if (!(videoSlots ? List.of("x", "y", "h", "flip", "rot", "pose", "pic", "variant") : List.of("x", "y", "h", "flip", "rot", "pose")).contains(k))
                return videoSlots ? "a character has x, y, h, flip, rot, pose, pic and variant" : "a character has x, y, h, flip, rot and pose (a template keeps no picture or variant: characters differ per video)";
            if (c.get(Keys.POSE) != null) { if (!(c.get(Keys.POSE) instanceof String) || U.str(c, Keys.POSE).isEmpty()) return "a character's pose is a pose's id (Catalog → Templates → Poses)"; String badP = Poses.pickError(c.get(Keys.POSE), null); if (badP != null) return "a character's pose: " + badP; }
            for (String k : List.of("pic", "variant")) if (c.get(k) != null && !(c.get(k) instanceof String s0 && s0.matches(ID))) return "a character's " + k + " is an id (" + (k.equals("pic") ? "one of the video's pictures" : "one of that picture's variants, or default") + ")";
            for (String k : List.of("x", "y")) if (!(c.get(k) instanceof Number) || !Ranges.inRange(c.get(k), 0, 100)) return "a character's " + k + " is 0 to 100 (% of the cover; y: where its feet are)";
            if (!(c.get(Keys.H) instanceof Number) || !Ranges.inRange(c.get(Keys.H), 10, 150)) return "a character's h is 10 to 150 (% of the cover's shorter side)";
            if (c.get(Keys.FLIP) != null && !(c.get(Keys.FLIP) instanceof Boolean)) return "a character's flip is true or false";
            if (c.get(CoverMakerKeys.ROT) != null && (!(c.get(CoverMakerKeys.ROT) instanceof Number) || !Ranges.inRange(c.get(CoverMakerKeys.ROT), -180, 180))) return "a character's rot is -180 to 180 (degrees it is turned, clockwise, about its middle)";
        }
        return null;
    }

    /** A cover's size {w, h, preset?}: whole pixels 200–4096; preset is the name of the list entry it came from. */
    static String sizeError(Object v) {
        if (!(v instanceof Map)) return "size is {w, h} (pixels)";
        Map<String, Object> z = U.map(v);
        for (String k : z.keySet()) if (!List.of("w", "h", "preset").contains(k)) return "size has w, h and preset";
        for (String k : List.of("w", "h")) if (!(z.get(k) instanceof Number n) || n.doubleValue() != Math.rint(n.doubleValue()) || !Ranges.inRange(n, 200, 4096)) return "the cover's " + (k.equals("w") ? "width" : "height") + " is a whole number of pixels, 200 to 4096";
        if (z.get(Keys.PRESET) != null && !(z.get(Keys.PRESET) instanceof String p0 && p0.matches("[a-z0-9-]{1,40}"))) return "size.preset is the id of a size in the list (e.g. yt-thumb)";
        return null;
    }
    static final List<String> COVER_KEYS = List.of("way", "template", "size", "layout", "title", "frame", "place", "scene", "name");
    /** A video's cover design: {way: "layout" | "scene", template?: a cover template's id (what it started from), size,
     *  layout (as a template's; its chars may also say pic: one of the video's pictures, variant: one of its variants),
     *  title?: the cover's own wording (≤ 120), frame?: s (the frame of the video behind it, 0–3600), place?: one of the
     *  video's place pictures, scene?: {clip: a scene's id, at: s (0–600), fit?: whole | fill}}. Null when fine. */
    public static String coverError(Object v) {
        if (v == null) return null;
        if (!(v instanceof Map)) return "cover is {way, size, layout, …} (the cover maker's design of this video)";
        Map<String, Object> c = U.map(v);
        for (String k : c.keySet()) if (!COVER_KEYS.contains(k)) return "cover: unknown part '" + k + "' (it has " + String.join(", ", COVER_KEYS) + ")";
        if (c.get(Keys.NAME) != null && (!(c.get(Keys.NAME) instanceof String) || U.str(c, Keys.NAME).length() > 40)) return "cover.name is text of at most 40 characters";
        if (!List.of("layout", "scene").contains(U.str(c, CoverMakerKeys.WAY))) return "cover.way is layout (a cover layout) or scene (a still of one of its scenes)";
        if (c.get(Keys.TEMPLATE) != null && !(c.get(Keys.TEMPLATE) instanceof String t0 && t0.matches(ID))) return "cover.template is a cover template's id";
        String bad = sizeError(c.get(Keys.SIZE));
        if (bad != null) return "cover.size: " + bad;
        bad = layoutError(c.get(Keys.LAYOUT), true);
        if (bad != null) return "cover.layout: " + bad;
        if (c.get(Keys.TITLE) != null && (!(c.get(Keys.TITLE) instanceof String) || U.str(c, Keys.TITLE).length() > 120)) return "cover.title is text of at most 120 characters";
        if (c.get(Keys.FRAME) != null && (!(c.get(Keys.FRAME) instanceof Number) || !Ranges.inRange(c.get(Keys.FRAME), 0, 3600))) return "cover.frame is 0 to 3600 (seconds into the finished video)";
        if (c.get(Keys.PLACE) != null && !(c.get(Keys.PLACE) instanceof String p0 && p0.matches(ID))) return "cover.place is one of the video's place pictures (its id)";
        if (c.get(Keys.SCENE) != null) {
            if (!(c.get(Keys.SCENE) instanceof Map)) return "cover.scene is {clip, at, fit?}";
            Map<String, Object> s = U.map(c.get(Keys.SCENE));
            for (String k : s.keySet()) if (!List.of("clip", "at", "fit").contains(k)) return "cover.scene has clip, at and fit";
            if (!(s.get(Keys.CLIP) instanceof String k0 && k0.matches(ID))) return "cover.scene.clip is one of the video's scenes (its id)";
            if (!(s.get(Keys.AT) instanceof Number) || !Ranges.inRange(s.get(Keys.AT), 0, 600)) return "cover.scene.at is 0 to 600 (seconds into that scene)";
            if (s.get(Keys.FIT) != null && !List.of("whole", "fill").contains(U.str(s, Keys.FIT))) return "cover.scene.fit is whole or fill";
        } else if (U.str(c, CoverMakerKeys.WAY).equals("scene")) return "cover.scene says which scene and moment (way scene)";
        return null;
    }
    /** (2026-12-09, Ayan: "multiple covers on the same video") covers: more designs of the video, each a cover with a name (at most 10). */
    public static String coversError(Object v) {
        if (v == null) return null;
        if (!(v instanceof List<?> l) || l.size() > 10) return "covers is a list of at most 10 covers ({name, way, size, layout, …})";
        int k = 0;
        for (Object o : l) { k++; String bad = coverError(o); if (bad != null) return "covers[" + k + "]: " + bad.replaceFirst("^cover\\.?", ""); if (!(o instanceof Map) || U.str(U.map(o), Keys.NAME).isBlank()) return "covers[" + k + "] needs a name"; }
        return null;
    }
    @Override public String videoFieldError(String field, Object v) { return field.equals("cover") ? coverError(v) : field.equals("covers") ? coversError(v) : null; }
    @Override public java.util.Set<String> videoFields() { return java.util.Set.of("cover", "covers"); }
    @Override public List<Path> backupDirs() { return List.of(dir()); }

    /** In a video document: a character's pic and the place as the picture's name, the scene as its number (1, 2…). */
    @Override public Object videoFieldOut(String field, Object v, Map<String, Object> reel) {
        if (field.equals("covers") && v instanceof List<?> l) { List<Object> out = new ArrayList<>(); for (Object o : l) out.add(videoFieldOut("cover", o, reel)); return out; }
        if (!field.equals("cover") || !(v instanceof Map)) return v;
        Map<String, Object> c = Json.copy(U.map(v));
        for (Map<String, Object> ch : U.maps(U.map(c.get(Keys.LAYOUT)).get(CoverMakerKeys.CHARS))) if (ch.get(CoverMakerKeys.PIC) != null) {
            Map<String, Object> it = Story.item(reel, U.str(ch, CoverMakerKeys.PIC));
            if (it != null) ch.put(CoverMakerKeys.PIC, U.str(it, Keys.NAME)); else { ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); }
        }
        if (c.get(Keys.PLACE) != null) { Map<String, Object> it = Story.item(reel, U.str(c, Keys.PLACE)); if (it != null) c.put(Keys.PLACE, U.str(it, Keys.NAME)); else c.remove(Keys.PLACE); }
        Map<String, Object> sc = U.map(c.get(Keys.SCENE));
        if (!sc.isEmpty()) {
            List<Map<String, Object>> clips = U.maps(reel.get(Keys.CLIPS));
            int k = 0; while (k < clips.size() && !U.str(clips.get(k), Keys.ID).equals(U.str(sc, Keys.CLIP))) k++;
            if (k < clips.size()) sc.put(Keys.CLIP, (long) (k + 1)); else sc.remove(Keys.CLIP);
        }
        return c;
    }
    /** Back from a document: names to this video's pictures (its own or its project's), numbers to its scenes (an id that is
     *  one already is kept). What can't be found is left out with a note; a cover that's wrong is left out whole. */
    @Override public Object videoFieldIn(String field, Object v, Map<String, Object> reel, List<String> sceneIds, boolean checking, List<String> problems) {
        if (field.equals("covers")) {
            if (!(v instanceof List<?> l)) { if (v != null) problems.add("covers is a list of covers: left out"); return null; }
            List<Object> out = new ArrayList<>();
            for (Object o : l) { if (out.size() >= 10) { problems.add("covers: only the first 10 are kept"); break; } Object x = videoFieldIn("cover", o, reel, sceneIds, checking, problems); if (x != null && !U.str(U.map(x), Keys.NAME).isBlank()) out.add(x); else if (x != null) problems.add("covers: one has no name: left out"); }
            return out.isEmpty() ? null : out;
        }
        if (!field.equals("cover") || !(v instanceof Map)) { if (field.equals("cover") && v != null) problems.add("cover is {way, size, layout, …}: left out"); return field.equals("cover") && v != null ? null : v; }
        Map<String, Object> c = Json.copy(U.map(v));
        java.util.function.Function<Object, String> pic = (ref) -> {
            String r = String.valueOf(ref).strip();
            if (Story.item(reel, r) != null) return r;
            for (Map<String, Object> owner : List.of(reel, Records.project(reel))) for (Map<String, Object> x : U.maps(owner.get(Keys.IMAGES))) if (U.str(x, Keys.NAME).equalsIgnoreCase(r)) return U.str(x, Keys.ID);
            return null;
        };
        int n = 0;
        for (Map<String, Object> ch : U.maps(U.map(c.get(Keys.LAYOUT)).get(CoverMakerKeys.CHARS))) {
            n++;
            if (ch.get(CoverMakerKeys.PIC) == null) continue;
            if (!(ch.get(CoverMakerKeys.PIC) instanceof String r) || r.isBlank() || r.length() > 80) { problems.add("cover: character " + n + "'s pic is a picture's name: left empty"); ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); continue; }
            String id = pic.apply(r);
            if (id != null) ch.put(CoverMakerKeys.PIC, id);
            else if (checking) ch.put(CoverMakerKeys.PIC, "pending");   // (a picture this document adds isn't made yet)
            else { problems.add("cover: this video has no picture called “" + r + "”: character " + n + " is left empty"); ch.remove(CoverMakerKeys.PIC); ch.remove(Keys.VARIANT); }
        }
        if (c.get(Keys.PLACE) != null) {
            String id = c.get(Keys.PLACE) instanceof String r && !r.isBlank() && r.length() <= 80 ? pic.apply(r) : null;
            if (id != null) c.put(Keys.PLACE, id); else if (checking && c.get(Keys.PLACE) instanceof String) c.put(Keys.PLACE, "pending");
            else { problems.add("cover: no place picture called “" + c.get(Keys.PLACE) + "”: left out (the first scene's place is used)"); c.remove(Keys.PLACE); }
        }
        Map<String, Object> sc = U.map(c.get(Keys.SCENE));
        if (!sc.isEmpty() && sc.get(Keys.CLIP) != null) {
            Object k = sc.get(Keys.CLIP);
            String id = k instanceof Number num && num.doubleValue() == Math.rint(num.doubleValue()) && num.intValue() >= 1 && num.intValue() <= sceneIds.size() ? sceneIds.get(num.intValue() - 1)
                : k instanceof String s0 && U.maps(reel.get(Keys.CLIPS)).stream().anyMatch(x -> U.str(x, Keys.ID).equals(s0)) ? s0 : null;
            if (id != null) sc.put(Keys.CLIP, id);
            else if (checking && k instanceof Number num && num.intValue() >= 1) sc.put(Keys.CLIP, "pending");
            else { problems.add("cover: scene " + k + " isn't one of this video's scenes: the cover is left out"); return null; }
        }
        String bad = coverError(c);
        if (bad != null) { problems.add("Cover: " + bad + ": left out (the video keeps the cover design it had)"); return null; }
        return c;
    }

    @Override public Resp route(Req q) {
        List<String> p = q.parts();
        if (p.size() < 2 || !p.get(0).equals("cover-maker") || !p.get(1).equals("templates")) return null;
        synchronized (Store.LOCK) {
            Map<String, Object> body = q.body();
            if (p.size() == 2 && q.method().equals("GET")) { load(); return Resp.ok(U.obj(Keys.TEMPLATES, list())); }   // (read again: one may be back from Recently deleted)
            if (p.size() == 2 && q.method().equals("POST")) {
                String id = U.str(body, Keys.ID);
                for (String k : body.keySet()) if (!List.of("id", "from", "name", "description", "layout", "size").contains(k)) return Resp.err(400, "A cover template has name, description, size and layout.");
                if (BUILTIN.stream().anyMatch(b -> U.str(b, Keys.ID).equals(id))) return Resp.err(400, "Built-in cover templates can't be changed: duplicate it (send from) to change it.");
                Map<String, Object> own = id.isEmpty() ? null : mine.get(id);
                if (!id.isEmpty() && own == null) return Resp.err(400, "No such cover template.");
                Map<String, Object> from = own == null && U.truthy(body, Keys.FROM) ? get(U.str(body, Keys.FROM)) : null;
                if (own == null && U.truthy(body, Keys.FROM) && from == null) return Resp.err(400, "No cover template to start from: " + U.str(body, Keys.FROM));
                Map<String, Object> m = own != null ? new LinkedHashMap<>(own) : U.obj(Keys.ID, U.newId("cv"), Keys.CREATED, U.stamp());
                String name = body.containsKey(Keys.NAME) ? U.str(body, Keys.NAME).strip() : from != null ? U.str(from, Keys.NAME) + " (mine)" : U.str(m, Keys.NAME);
                if (name.isEmpty() || name.length() > 40) return Resp.err(400, "Give the cover template a name of at most 40 characters.");
                for (Object o : list()) { Map<String, Object> x = U.map(o); if (!U.str(x, Keys.ID).equals(U.str(m, Keys.ID)) && U.str(x, Keys.NAME).equalsIgnoreCase(name)) return Resp.err(400, "There's already a cover template called “" + name + "”."); }
                m.put(Keys.NAME, name);
                String desc = body.containsKey(Keys.DESCRIPTION) ? U.str(body, Keys.DESCRIPTION).strip() : from != null ? U.str(from, Keys.DESCRIPTION) : U.str(m, Keys.DESCRIPTION);
                if (desc.length() > 200) return Resp.err(400, "The description is at most 200 characters.");
                m.put(Keys.DESCRIPTION, desc);
                Object layout = body.containsKey(Keys.LAYOUT) ? body.get(Keys.LAYOUT) : from != null ? from.get(Keys.LAYOUT) : m.get(Keys.LAYOUT);
                String bad = layoutError(layout);
                if (bad != null) return Resp.err(400, bad);
                m.put(Keys.LAYOUT, U.clean(U.map(layout)));
                Object size = body.containsKey(Keys.SIZE) ? body.get(Keys.SIZE) : from != null ? from.get(Keys.SIZE) : m.get(Keys.SIZE);
                if (size != null) { String badZ = sizeError(size); if (badZ != null) return Resp.err(400, badZ); m.put(Keys.SIZE, U.clean(U.map(size))); } else m.remove(Keys.SIZE);
                m.put(Keys.UPDATED, U.stamp());
                mine.put(U.str(m, Keys.ID), m);
                StoreFiles.writeJson(dir().resolve(U.str(m, Keys.ID) + ".json"), m);
                Map<String, Object> o = new LinkedHashMap<>(m); o.put(Keys.BUILTIN, false);
                return Resp.ok(o);
            }
            if (p.size() == 3 && q.method().equals("DELETE")) {
                String id = p.get(2);
                if (BUILTIN.stream().anyMatch(b -> U.str(b, Keys.ID).equals(id))) return Resp.err(400, "Built-in cover templates can't be removed.");
                Map<String, Object> gone = mine.get(id);
                if (gone == null) return Resp.err(404, "No such cover template.");
                mine.remove(id);
                Bin.put("cover-template", U.str(gone, Keys.NAME), List.of(dir().resolve(id + ".json")), U.obj(Keys.ID, id));
                StoreChanges.touch(dir().resolve(id + ".json"));
                return Resp.ok(U.obj(Keys.OK, true));
            }
        }
        return null;
    }
}
