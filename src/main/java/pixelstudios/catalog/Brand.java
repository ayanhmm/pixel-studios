package pixelstudios.catalog;

import pixelstudios.catalog.api.CatalogKeys;
import pixelstudios.util.Keys;
import pixelstudios.store.dao.CatalogDao;
import pixelstudios.store.Records;
import pixelstudios.addons.AddOns;
import pixelstudios.store.Store;
import pixelstudios.util.Util;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * What the studio itself keeps of the owner's own watermarks: the saved ones (user-data/branding/watermarks/&lt;id&gt;.json,
 * pictures in pictures/, apart from the image catalog) and the <b>watermark setting</b> of a project, video or clip:
 * {marks: [{mark, x?, y?, size?, opacity?}, …]}, {off: true} = none, or the older single form {mark, x, y, size, opacity}.
 * The project has one, a video may have its own for all its clips, and a clip may have its own; the most specific one
 * wins. Loading, backups, imports and Recently deleted use this with or without the add-on.
 *
 * <p>Making and editing watermarks and stamping them on at Build are the watermarks add-on's
 * (user-additional-features/watermarks/, {@link AddOns.Watermarks}). Without it a video set to carry some is built
 * without them and says so (the video's {@code final_unmarked}, until it's built with them or set to carry none).
 */
public final class Brand {
    private Brand() {}

    static Path dir() { return CatalogDao.watermarksDir(); }
    public static Path path(String id) { return dir().resolve(id + ".json"); }
    public static Path picturesDir() { return dir().resolve("pictures"); }
    public static Path foldersPath() { return CatalogDao.watermarkFoldersFile(); }
    static final int MAX_MARKS = 6;

    /** Every saved watermark, oldest first. */
    public static List<Object> all() {
        List<Object> out = new ArrayList<>(Store.WATERMARKS.values());
        out.sort((a, b) -> Util.str(Util.map(a), Keys.CREATED).compareTo(Util.str(Util.map(b), Keys.CREATED)));
        return out;
    }

    /** The watermarks a setting lists (empty for none or {off: true}). */
    static List<Map<String, Object>> items(Object setting) {
        if (!(setting instanceof Map)) return List.of();
        Map<String, Object> b = Util.map(setting);
        if (Util.truthy(b, CatalogKeys.OFF)) return List.of();
        if (b.containsKey(CatalogKeys.MARKS)) return Util.maps(b.get(CatalogKeys.MARKS));
        return Util.truthy(b, Keys.MARK) ? List.of(b) : List.of();
    }

    /** Why a place {x, y, size, opacity} can't be used, or null. */
    public static String placeError(Map<String, Object> b) {
        for (String k : List.of("x", "y", "size", "opacity")) {
            Object x = b.get(k);
            if (x != null && !(x instanceof Number)) return k + " must be a number";
        }
        if (b.get(Keys.X) != null && (Util.num(b, Keys.X) < 0 || Util.num(b, Keys.X) > 100)) return "x must be 0 to 100 (%)";
        if (b.get(Keys.Y) != null && (Util.num(b, Keys.Y) < 0 || Util.num(b, Keys.Y) > 100)) return "y must be 0 to 100 (%)";
        if (b.get(Keys.SIZE) != null && (Util.num(b, Keys.SIZE) < 1 || Util.num(b, Keys.SIZE) > 100)) return "size must be 1 to 100 (%)";
        if (b.get(Keys.OPACITY) != null && (Util.num(b, Keys.OPACITY) < 0 || Util.num(b, Keys.OPACITY) > 100)) return "opacity must be 0 to 100";
        return null;
    }

    /** Why a watermark setting can't be used, or null. */
    public static String error(Object o) {
        if (o == null) return null;
        if (!(o instanceof Map)) return "a watermark setting must be an object";
        Map<String, Object> b = Util.map(o);
        if (Util.truthy(b, CatalogKeys.OFF)) return null;
        if (b.containsKey(CatalogKeys.MARKS) && !(b.get(CatalogKeys.MARKS) instanceof List)) return "marks must be a list";
        List<Object> raw = b.containsKey(CatalogKeys.MARKS) ? Util.list(b.get(CatalogKeys.MARKS)) : List.of(b);
        if (raw.size() > MAX_MARKS) return "at most " + MAX_MARKS + " watermarks on one video";
        for (Object x : raw) {
            if (!(x instanceof Map)) return "each watermark must be an object";
            Map<String, Object> m = Util.map(x);
            String mark = Util.str(m, Keys.MARK);
            if (!mark.isEmpty() && !Store.WATERMARKS.containsKey(mark)) return "there's no saved watermark '" + mark + "'";
            String bad = placeError(m);
            if (bad != null) return bad;
        }
        return null;
    }

    /** The watermarks that go on a clip: its own setting, else its video's, else its project's (empty = none). */
    public static List<Map<String, Object>> effective(Map<String, Object> project, Map<String, Object> reel, Map<String, Object> clip) {
        // already drawn into the clip's own picture (a scene made with a template's watermark layer): nothing more to put on
        if (clip != null) { String drawn = Util.str(Util.map(clip.get(Keys.RENDERED)), Keys.MARKED_FILE); if (!drawn.isEmpty() && drawn.equals(Util.str(clip, Keys.ORIGINAL))) return new ArrayList<>(); }
        Object b = clip != null && clip.containsKey(Keys.BRAND) ? clip.get(Keys.BRAND)
                : reel != null && reel.containsKey(Keys.BRAND) ? reel.get(Keys.BRAND) : project == null ? null : project.get(Keys.BRAND);
        List<Map<String, Object>> out = new ArrayList<>();
        for (Map<String, Object> m : items(b)) if (Store.WATERMARKS.containsKey(Util.str(m, Keys.MARK))) out.add(m);
        return out;
    }


    // ------------------------------------------------------------ builds made without them (no add-on)
    /** Whether any scene of this video (left-out ones aside) is set to carry a watermark. */
    static boolean wanted(Map<String, Object> reel) {
        Map<String, Object> project = Records.project(reel);
        for (Map<String, Object> c : Util.maps(reel.get(Keys.CLIPS)))
            if (!Util.truthy(Util.map(c.get(Keys.EDIT)), Keys.SKIP) && !effective(project, reel, c).isEmpty()) return true;
        return false;
    }

    /** Its finished video was built without the watermarks it is (still) set to carry. */
    public static boolean unmarked(Map<String, Object> reel) { return Util.truthy(reel, Keys.FINAL) && Util.truthy(reel, Keys.FINAL_UNMARKED) && wanted(reel); }

    /** What is said about such a video. */
    public static String warning() {
        return AddOns.watermarks() == null ? "This build has no watermark: the video is set to carry one. " + AddOns.NO_WATERMARKS
                : "This build has no watermark: it was made while watermarks couldn't connect. Rebuild to add it.";
    }

    /** Whether the finished video is out of date: changed since it was built, or built without its watermarks and they
     *  can be stamped on again. */
    public static boolean stale(Map<String, Object> reel) { return Util.truthy(reel, Keys.FINAL_STALE) || (AddOns.watermarks() != null && unmarked(reel)); }

    /** A saved watermark as the page gets it. */
    public static Map<String, Object> out(Map<String, Object> w) {
        Map<String, Object> o = new LinkedHashMap<>(w);
        o.put(Keys.FILE, Util.truthy(w, Keys.IMAGE) ? "user-data/" + Util.str(w, Keys.IMAGE) : "");
        return o;
    }
}
